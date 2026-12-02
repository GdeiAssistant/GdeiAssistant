package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.common.spi.RoleAuthorizationProvider;
import cn.gdeiassistant.core.admin.mapper.AdminRoleMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Service
public class AdminRoleService implements RoleAuthorizationProvider {

    public static final String ROLE_SUPER_ADMIN = "SUPER_ADMIN";

    private final AdminRoleMapper adminRoleMapper;
    private final Set<String> bootstrapSuperAdmins;
    private final AtomicBoolean bootstrapCompleted = new AtomicBoolean(false);

    public AdminRoleService(
            AdminRoleMapper adminRoleMapper,
            @Value("${gdeiassistant.admin.bootstrap-usernames:}") String bootstrapUsernames) {
        this.adminRoleMapper = adminRoleMapper;
        if (bootstrapUsernames == null || bootstrapUsernames.isBlank()) {
            this.bootstrapSuperAdmins = Collections.emptySet();
        } else {
            this.bootstrapSuperAdmins = Arrays.stream(bootstrapUsernames.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toUnmodifiableSet());
        }
    }

    /**
     * 仅在数据库尚无任何 SUPER_ADMIN 记录时一次性物化引导超管到 user_role 表。
     * 物化后所有鉴权只认数据库记录，确保撤销角色或注销账号后权限可真正收回。
     */
    private void ensureBootstrapMaterialized() {
        if (bootstrapSuperAdmins.isEmpty() || bootstrapCompleted.get()) {
            return;
        }
        synchronized (bootstrapCompleted) {
            if (bootstrapCompleted.get()) {
                return;
            }
            if (adminRoleMapper.countSuperAdmins() == 0) {
                for (String username : bootstrapSuperAdmins) {
                    adminRoleMapper.insertUserRole(username, ROLE_SUPER_ADMIN, "BOOTSTRAP");
                }
            }
            bootstrapCompleted.set(true);
        }
    }

    public List<String> getUserRoles(String username) {
        if (username == null || username.isBlank()) {
            return Collections.emptyList();
        }
        ensureBootstrapMaterialized();
        Set<String> roles = new HashSet<>();
        List<String> dbRoles = adminRoleMapper.selectRoleCodesByUsername(username);
        if (dbRoles != null) {
            for (String role : dbRoles) {
                if (role != null && !role.isBlank()) {
                    roles.add(role.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        return List.copyOf(roles);
    }

    @Override
    public boolean hasAnyRole(String username, String... roles) {
        List<String> ownedRoles = getUserRoles(username);
        if (ownedRoles.isEmpty()) {
            return false;
        }
        if (ownedRoles.contains(ROLE_SUPER_ADMIN)) {
            return true;
        }
        if (roles == null || roles.length == 0) {
            return false;
        }
        for (String required : roles) {
            if (required != null && ownedRoles.contains(required.trim().toUpperCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    public void grantRole(String username, String roleCode, String operatorUsername) {
        adminRoleMapper.insertUserRole(username, roleCode.trim().toUpperCase(Locale.ROOT), operatorUsername);
    }

    public void revokeRole(String username, String roleCode) {
        adminRoleMapper.deleteUserRole(username, roleCode.trim().toUpperCase(Locale.ROOT));
    }
}
