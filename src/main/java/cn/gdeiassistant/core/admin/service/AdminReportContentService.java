package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.common.spi.ReportTargetResolver;
import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 为举报列表补充被举报内容的只读摘要。
 *
 * <p>摘要由各模块实现的 {@link ReportTargetSummaryProvider} 提供：服务按举报的 {@code module}
 * 选择对应 provider，同一模块的目标 ID 合并后交给 provider 一次批量查询。只展示 provider 返回的
 * 公开标题、正文或昵称，摘要截断到约 120 个字符；目标被删除、下架、隐藏或找不到时返回
 * {@code targetExists=false}，而不是让整个列表接口报错。</p>
 */
@Service
public class AdminReportContentService {

    /** 摘要最大字符数（含省略号）。 */
    public static final int MAX_SUMMARY_LENGTH = 120;

    private static final String ELLIPSIS = "…";

    private final Map<String, ReportTargetSummaryProvider> providers;
    private final List<ReportTargetResolver> resolvers;

    public AdminReportContentService(List<ReportTargetSummaryProvider> providers,
                                     List<ReportTargetResolver> resolvers) {
        Map<String, ReportTargetSummaryProvider> byModule = new LinkedHashMap<>();
        if (providers != null) {
            for (ReportTargetSummaryProvider provider : providers) {
                if (provider == null) {
                    continue;
                }
                String module = normalizeModule(provider.module());
                if (byModule.putIfAbsent(module, provider) != null) {
                    throw new IllegalStateException("Duplicate report summary provider for module: " + module);
                }
            }
        }
        this.providers = Map.copyOf(byModule);
        this.resolvers = List.copyOf(resolvers);
    }

    /**
     * 把客户端提交的目标 ID 换成入库 ID。目标不存在、已删除或不可见时返回 {@code null}。
     */
    public String resolveVisibleTarget(String module, String reportedId) {
        ReportTargetSummaryProvider provider = providers.get(normalizeModule(module));
        String requested = trimToNull(reportedId);
        if (provider == null || requested == null) {
            return null;
        }
        String targetId = storedTargetId(normalizeModule(module), requested);
        if (targetId == null) {
            return null;
        }
        ReportTargetSummary summary = provider.loadSummaries(List.of(targetId)).get(targetId);
        return summary != null && summary.visible() ? targetId : null;
    }

    private String storedTargetId(String module, String reportedId) {
        for (ReportTargetResolver resolver : resolvers) {
            if (resolver.module().equals(module)) {
                return resolver.storedTargetId(reportedId);
            }
        }
        return reportedId;
    }

    /**
     * 就地补充 {@code targetSummary} 与 {@code targetExists}。
     * 未知模块不臆断目标状态，两个字段保持 {@code null}。
     */
    public void enrich(List<ContentReportEntity> reports) {
        if (reports == null || reports.isEmpty()) {
            return;
        }
        Map<String, List<ContentReportEntity>> byModule = new LinkedHashMap<>();
        for (ContentReportEntity report : reports) {
            if (report == null) {
                continue;
            }
            String module = normalizeModule(report.getModule());
            byModule.computeIfAbsent(module, key -> new ArrayList<>()).add(report);
        }
        for (Map.Entry<String, List<ContentReportEntity>> entry : byModule.entrySet()) {
            ReportTargetSummaryProvider provider = providers.get(entry.getKey());
            if (provider == null) {
                entry.getValue().forEach(AdminReportContentService::clear);
                continue;
            }
            enrichModule(entry.getValue(), provider);
        }
    }

    private void enrichModule(List<ContentReportEntity> reports, ReportTargetSummaryProvider provider) {
        Map<String, List<ContentReportEntity>> reportsByTarget = new LinkedHashMap<>();
        for (ContentReportEntity report : reports) {
            String targetId = trimToNull(report.getTargetId());
            if (targetId == null) {
                apply(report, null);
                continue;
            }
            reportsByTarget.computeIfAbsent(targetId, key -> new ArrayList<>()).add(report);
        }
        if (reportsByTarget.isEmpty()) {
            return;
        }
        Map<String, ReportTargetSummary> summaries = provider.loadSummaries(reportsByTarget.keySet());
        for (Map.Entry<String, List<ContentReportEntity>> entry : reportsByTarget.entrySet()) {
            ReportTargetSummary summary = summaries != null ? summaries.get(entry.getKey()) : null;
            for (ContentReportEntity report : entry.getValue()) {
                apply(report, summary);
            }
        }
    }

    private void apply(ContentReportEntity report, ReportTargetSummary summary) {
        boolean exists = summary != null && summary.visible();
        // 已删除/下架的目标不再回传正文，列表只需展示"内容已删除"。
        report.setTargetSummary(exists ? compose(summary) : null);
        report.setTargetExists(exists);
    }

    private static void clear(ContentReportEntity report) {
        report.setTargetSummary(null);
        report.setTargetExists(null);
    }

    private static String compose(ReportTargetSummary summary) {
        StringBuilder text = new StringBuilder();
        append(text, summary.title());
        append(text, summary.text());
        return truncate(text.toString());
    }

    private static void append(StringBuilder target, String value) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            return;
        }
        if (target.length() > 0) {
            target.append(' ');
        }
        target.append(normalized);
    }

    /**
     * 单行化并按码点截断，避免把代理对（emoji）截成半个字符。
     * 超长时保留 119 个码点加省略号，总长为 {@link #MAX_SUMMARY_LENGTH}。
     */
    static String truncate(String value) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            return null;
        }
        normalized = normalized.replaceAll("\\s+", " ");
        if (normalized.codePointCount(0, normalized.length()) <= MAX_SUMMARY_LENGTH) {
            return normalized;
        }
        int end = normalized.offsetByCodePoints(0, MAX_SUMMARY_LENGTH - 1);
        return normalized.substring(0, end) + ELLIPSIS;
    }

    private static String normalizeModule(String module) {
        return module == null ? "" : module.trim().toLowerCase();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
