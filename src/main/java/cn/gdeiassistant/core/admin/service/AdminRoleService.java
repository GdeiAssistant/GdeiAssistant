package cn.gdeiassistant.core.admin.service;

import cn.gdeiassistant.common.spi.RoleAuthorizationProvider;
import cn.gdeiassistant.core.admin.mapper.AdminRoleMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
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
    public static final String BOOTSTRAP_MARKER_USER = "__SYSTEM_BOOTSTRAP__";
    public static final String BOOTSTRAP_MARKER_ROLE = "BOOTSTRAP_DONE";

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
     * 仅在应用启动完成且数据库从未完成引导初始化时一次性物化引导超管，并写入持久化完成标记。
     * 避免在 GET 鉴权查询路径上执行写操作，且撤销或注销所有超管并重启后不会重新恢复权限。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void bootstrapSuperAdminsOnStartup() {
        if (bootstrapSuperAdmins.isEmpty() || bootstrapCompleted.get()) {
            return;
        }
        synchronized (bootstrapCompleted) {
            if (bootstrapCompleted.get()) {
                return;
            }
            if (adminRoleMapper.countRoleGrant(BOOTSTRAP_MARKER_USER, BOOTSTRAP_MARKER_ROLE) == 0) {
                if (adminRoleMapper.countSuperAdmins() == 0) {
                    for (String username : bootstrapSuperAdmins) {
                        adminRoleMapper.insertUserRole(username, ROLE_SUPER_ADMIN, "BOOTSTRAP");
                    }
                }
                adminRoleMapper.insertUserRole(BOOTSTRAP_MARKER_USER, BOOTSTRAP_MARKER_ROLE, "SYSTEM");
            }
            bootstrapCompleted.set(true);
        }
    }

    public List<String> getUserRoles(String username) {
        if (username == null || username.isBlank() || BOOTSTRAP_MARKER_USER.equals(username)) {
            return Collections.emptyList();
        }
        Set<String> roles = new HashSet<>();
        List<String> dbRoles = adminRoleMapper.selectRoleCodesByUsername(username);
        if (dbRoles != null) {
            for (String role : dbRoles) {
                if (role != null && !role.isBlank()) {
                    String normalized = role.trim().toUpperCase(Locale.ROOT);
                    if (!BOOTSTRAP_MARKER_ROLE.equals(normalized)) {
                        roles.add(normalized);
                    }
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
