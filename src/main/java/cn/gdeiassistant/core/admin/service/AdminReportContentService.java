package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.core.admin.mapper.AdminReportContentMapper;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 为举报列表补充被举报内容的只读摘要。
 *
 * <p>按模块把目标 ID 分组后每类目标只做一次批量查询。只使用审核判断所需的公开字段，
 * 摘要截断到约 120 个字符；目标被删除、下架或找不到时返回 {@code targetExists=false}，
 * 而不是让整个列表接口报错。</p>
 */
@Service
public class AdminReportContentService {

    /** 摘要最大字符数（含省略号）。 */
    public static final int MAX_SUMMARY_LENGTH = 120;

    private static final String ELLIPSIS = "…";

    private final AdminReportContentMapper adminReportContentMapper;

    public AdminReportContentService(AdminReportContentMapper adminReportContentMapper) {
        this.adminReportContentMapper = adminReportContentMapper;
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
            List<ContentReportEntity> moduleReports = entry.getValue();
            switch (entry.getKey()) {
                case "secret" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectSecretSummaries,
                        row -> new TargetSummary(compose(row, "text"), isSecretVisible(row)));
                case "express" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectExpressSummaries,
                        row -> new TargetSummary(compose(row, "text"), true));
                case "marketplace" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectMarketplaceSummaries,
                        row -> new TargetSummary(compose(row, "title", "text"), isMarketplaceVisible(row)));
                case "lostandfound" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectLostAndFoundSummaries,
                        row -> new TargetSummary(compose(row, "title", "text"), isLostAndFoundVisible(row)));
                case "topic" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectTopicSummaries,
                        row -> new TargetSummary(compose(row, "title", "text"), true));
                case "photograph" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectPhotographSummaries,
                        row -> new TargetSummary(compose(row, "title", "text"), true));
                case "delivery" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectDeliverySummaries,
                        row -> new TargetSummary(compose(row, "title"), isDeliveryVisible(row)));
                case "dating" -> enrichNumeric(moduleReports,
                        adminReportContentMapper::selectDatingSummaries,
                        row -> new TargetSummary(compose(row, "title", "text"), isDatingVisible(row)));
                case "social" -> enrichSocial(moduleReports);
                default -> moduleReports.forEach(AdminReportContentService::clear);
            }
        }
    }

    private void enrichNumeric(List<ContentReportEntity> reports,
                               Function<List<Integer>, List<Map<String, Object>>> batchLoader,
                               Function<Map<String, Object>, TargetSummary> summaryFactory) {
        Map<Integer, List<ContentReportEntity>> reportsByTarget = new LinkedHashMap<>();
        for (ContentReportEntity report : reports) {
            Integer targetId = parseNumericId(report.getTargetId());
            if (targetId == null) {
                apply(report, null);
                continue;
            }
            reportsByTarget.computeIfAbsent(targetId, key -> new ArrayList<>()).add(report);
        }
        if (reportsByTarget.isEmpty()) {
            return;
        }
        List<Map<String, Object>> rows = batchLoader.apply(new ArrayList<>(reportsByTarget.keySet()));
        Map<Integer, TargetSummary> summaries = new HashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (row == null) {
                    continue;
                }
                Integer targetId = numericValue(row.get("id"));
                if (targetId != null) {
                    summaries.put(targetId, summaryFactory.apply(row));
                }
            }
        }
        for (Map.Entry<Integer, List<ContentReportEntity>> entry : reportsByTarget.entrySet()) {
            TargetSummary summary = summaries.get(entry.getKey());
            for (ContentReportEntity report : entry.getValue()) {
                apply(report, summary);
            }
        }
    }

    private void enrichSocial(List<ContentReportEntity> reports) {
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
        List<Map<String, Object>> rows = adminReportContentMapper
                .selectSocialSummaries(new ArrayList<>(reportsByTarget.keySet()));
        Map<String, TargetSummary> summaries = new HashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (row == null) {
                    continue;
                }
                String targetId = trimToNull(stringValue(row.get("id")));
                if (targetId != null) {
                    summaries.put(targetId, new TargetSummary(compose(row, "title"), true));
                }
            }
        }
        for (Map.Entry<String, List<ContentReportEntity>> entry : reportsByTarget.entrySet()) {
            TargetSummary summary = summaries.get(entry.getKey());
            for (ContentReportEntity report : entry.getValue()) {
                apply(report, summary);
            }
        }
    }

    private void apply(ContentReportEntity report, TargetSummary summary) {
        boolean exists = summary != null && summary.exists();
        // 已删除/下架的目标不再回传正文，列表只需展示"内容已删除"。
        report.setTargetSummary(exists ? summary.text() : null);
        report.setTargetExists(exists);
    }

    private static void clear(ContentReportEntity report) {
        report.setTargetSummary(null);
        report.setTargetExists(null);
    }

    private static boolean isSecretVisible(Map<String, Object> row) {
        // secret_content.state: 0 已发布，1 定时删除，2 系统删除
        return intValue(row.get("state")) == 0;
    }

    private static boolean isMarketplaceVisible(Map<String, Object> row) {
        // ershou.state: 0 下架，1 待出售，2 已出售，3 系统删除
        int state = intValue(row.get("state"));
        return state == 1 || state == 2;
    }

    private static boolean isLostAndFoundVisible(Map<String, Object> row) {
        // lostandfound.state: 0 寻主/寻物中，1 确认寻回，2 系统删除
        return intValue(row.get("state")) != 2;
    }

    private static boolean isDeliveryVisible(Map<String, Object> row) {
        // delivery_order.state: 0/1 进行中，2 用户自主删除，3 系统删除
        int state = intValue(row.get("state"));
        return state == 0 || state == 1;
    }

    private static boolean isDatingVisible(Map<String, Object> row) {
        // dating_profile.state: 0 隐藏/下架，1 可见
        return intValue(row.get("state")) == 1;
    }

    private static String compose(Map<String, Object> row, String... columns) {
        StringBuilder summary = new StringBuilder();
        for (String column : columns) {
            String value = trimToNull(stringValue(row.get(column)));
            if (value == null) {
                continue;
            }
            if (summary.length() > 0) {
                summary.append(' ');
            }
            summary.append(value);
        }
        return truncate(summary.toString());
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

    private static Integer parseNumericId(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            int id = Integer.parseInt(value);
            return id >= 0 ? id : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer numericValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        // MySQL Connector/J 默认把 tinyint(1) 映射为 Boolean。
        if (value instanceof Boolean flag) {
            return flag ? 1 : 0;
        }
        if (value instanceof String text) {
            return parseNumericId(text);
        }
        return null;
    }

    private static int intValue(Object value) {
        Integer result = numericValue(value);
        return result != null ? result : -1;
    }

    private static String stringValue(Object value) {
        return value != null ? String.valueOf(value) : null;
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

    private record TargetSummary(String text, boolean exists) {
    }
}
