package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.core.admin.mapper.AdminReportMapper;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class AdminReportService {

    private static final Set<String> ALLOWED_MODULES = Set.of(
            "secret", "express", "marketplace", "lostandfound",
            "topic", "photograph", "delivery", "dating", "social"
    );

    private final AdminReportMapper adminReportMapper;

    public AdminReportService(AdminReportMapper adminReportMapper) {
        this.adminReportMapper = adminReportMapper;
    }

    public ContentReportEntity submitReport(String reporterUsername, String module,
                                            String targetId, String reason, String detail) {
        String normalizedModule = module != null ? module.trim().toLowerCase() : "";
        if (!ALLOWED_MODULES.contains(normalizedModule)) {
            throw new IllegalArgumentException("不支持的举报模块");
        }
        if (targetId == null || targetId.isBlank() || reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("举报目标与原因不能为空");
        }
        ContentReportEntity entity = new ContentReportEntity();
        entity.setModule(normalizedModule);
        entity.setTargetId(targetId.trim());
        entity.setReporterUsername(reporterUsername);
        entity.setReason(reason.trim());
        entity.setDetail(detail != null ? detail.trim() : null);
        adminReportMapper.insertReport(entity);
        return entity;
    }

    public List<ContentReportEntity> queryReports(Integer status, int start, int size) {
        return adminReportMapper.selectReportPage(status, start, size);
    }

    public int countPendingReports() {
        return adminReportMapper.countByStatus(0);
    }

    public void handleReport(long id, int status, String handlerUsername, String actionTaken) {
        if (status != 1 && status != 2) {
            throw new IllegalArgumentException("处理状态仅支持 1(已处置) 或 2(已驳回)");
        }
        int updated = adminReportMapper.updateReportStatus(id, status, handlerUsername, actionTaken);
        if (updated == 0) {
            throw new IllegalArgumentException("举报记录不存在");
        }
    }
}
