package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.spi.UserSanctionProvider;
import cn.gdeiassistant.core.admin.mapper.AdminSanctionMapper;
import cn.gdeiassistant.core.admin.pojo.entity.UserSanctionEntity;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class AdminSanctionService implements UserSanctionProvider {

    private final AdminSanctionMapper adminSanctionMapper;
    private final UserCertificateService userCertificateService;

    public AdminSanctionService(
            AdminSanctionMapper adminSanctionMapper,
            UserCertificateService userCertificateService) {
        this.adminSanctionMapper = adminSanctionMapper;
        this.userCertificateService = userCertificateService;
    }

    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public UserSanctionEntity sanctionUser(String username, String sanctionType,
                                           String reason, String operatorUsername) {
        String normalizedUser = username != null ? username.trim() : "";
        String normalizedType = sanctionType != null ? sanctionType.trim().toUpperCase(Locale.ROOT) : "";
        if (normalizedUser.isEmpty() || (!"BAN".equals(normalizedType) && !"MUTE".equals(normalizedType))) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        // 仅 BAN 改变账号状态为 BANNED；MUTE 保持账号 ACTIVE 以保留登录与只读查询
        if ("BAN".equals(normalizedType)) {
            int updated = userCertificateService.updateAccountStatus(normalizedUser, "BANNED");
            if (updated == 0) {
                throw new IllegalArgumentException(Messages.get("request.invalid"));
            }
        } else if (!userCertificateService.isAccountActive(normalizedUser)) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        adminSanctionMapper.liftActiveSanctions(normalizedUser);
        UserSanctionEntity entity = new UserSanctionEntity();
        entity.setUsername(normalizedUser);
        entity.setSanctionType(normalizedType);
        entity.setReason(reason != null ? reason.trim() : "违反社区规范");
        entity.setOperatorUsername(operatorUsername);
        adminSanctionMapper.insertSanction(entity);
        return entity;
    }

    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void liftSanction(String username) {
        String normalizedUser = username != null ? username.trim() : "";
        if (normalizedUser.isEmpty()) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        adminSanctionMapper.liftActiveSanctions(normalizedUser);
        userCertificateService.updateAccountStatus(normalizedUser, "ACTIVE");
    }

    public List<UserSanctionEntity> querySanctions(String username, Boolean activeOnly, int start, int size) {
        return adminSanctionMapper.selectSanctions(username, activeOnly, start, size);
    }

    @Override
    public boolean isUserMuted(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        return adminSanctionMapper.countActiveMute(username.trim()) > 0;
    }
}
