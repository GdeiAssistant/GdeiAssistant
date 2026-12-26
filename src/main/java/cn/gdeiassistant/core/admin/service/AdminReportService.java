package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.core.admin.mapper.AdminReportMapper;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class AdminReportService {

    private static final Set<String> ALLOWED_MODULES = Set.of(
            "secret", "express", "marketplace", "lostandfound",
            "topic", "photograph", "delivery", "dating", "social"
    );

    /** 举报原因代码，中文名称在管理后台的 labels.js。 */
    private static final Set<String> ALLOWED_REASONS = Set.of(
            "spam", "abuse", "sexual", "fraud", "privacy", "other"
    );

    private final AdminReportMapper adminReportMapper;
    private final AdminReportContentService adminReportContentService;

    public AdminReportService(AdminReportMapper adminReportMapper,
                              AdminReportContentService adminReportContentService) {
        this.adminReportMapper = adminReportMapper;
        this.adminReportContentService = adminReportContentService;
    }

    /**
     * 记录一条举报。同一人对同一内容的举报在处理前只保留一条，重复提交直接视为成功。
     */
    public void submitReport(String reporterUsername, String module,
                             String targetId, String reason, String detail) throws DataNotExistException {
        String normalizedModule = normalize(module);
        String normalizedReason = normalize(reason);
        if (!ALLOWED_MODULES.contains(normalizedModule) || !ALLOWED_REASONS.contains(normalizedReason)) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        String storedTargetId = adminReportContentService.resolveVisibleTarget(normalizedModule, targetId);
        if (storedTargetId == null) {
            throw new DataNotExistException(Messages.get("report.targetNotFound"));
        }
        if (adminReportMapper.countPendingByReporter(normalizedModule, storedTargetId, reporterUsername) > 0) {
            return;
        }
        ContentReportEntity entity = new ContentReportEntity();
        entity.setModule(normalizedModule);
        entity.setTargetId(storedTargetId);
        entity.setReporterUsername(reporterUsername);
        entity.setReason(normalizedReason);
        entity.setDetail(detail != null && !detail.isBlank() ? detail.trim() : null);
        adminReportMapper.insertReport(entity);
    }

    private static String normalize(String value) {
        return value != null ? value.trim().toLowerCase(Locale.ROOT) : "";
    }

    public List<ContentReportEntity> queryReports(Integer status, int start, int size) {
        List<ContentReportEntity> reports = adminReportMapper.selectReportPage(status, start, size);
        adminReportContentService.enrich(reports);
        return reports;
    }

    public int countPendingReports() {
        return adminReportMapper.countByStatus(0);
    }

    public void handleReport(long id, int status, String handlerUsername, String actionTaken) {
        if (status != 1 && status != 2) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        int updated = adminReportMapper.updateReportStatus(id, status, handlerUsername, actionTaken);
        if (updated == 0) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
    }
}
