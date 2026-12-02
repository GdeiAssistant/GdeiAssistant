package cn.gdeiassistant.core.logdata.service;

import cn.gdeiassistant.core.logdata.mapper.LogDataMapper;
import cn.gdeiassistant.core.logdata.pojo.entity.AdminAuditLogEntity;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdminAuditLogService {

    private final LogDataMapper logDataMapper;

    public AdminAuditLogService(LogDataMapper logDataMapper) {
        this.logDataMapper = logDataMapper;
    }

    public void record(String operatorUsername, String action, String targetModule,
                       String targetId, String reason, String ipAddress) {
        AdminAuditLogEntity entity = new AdminAuditLogEntity();
        entity.setOperatorUsername(operatorUsername);
        entity.setAction(action);
        entity.setTargetModule(targetModule);
        entity.setTargetId(targetId);
        entity.setReason(reason);
        entity.setIpAddress(ipAddress);
        logDataMapper.insertAdminAuditLog(entity);
    }

    public List<AdminAuditLogEntity> queryPage(int start, int size) {
        return logDataMapper.selectAdminAuditLogPage(start, size);
    }
}
