package cn.gdeiassistant.core.demo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

@Component
public class DemoAccount {

    private final boolean studentEnabled;
    private final String username;
    private final byte[] password;

    private final boolean adminEnabled;
    private final String adminUsername;
    private final byte[] adminPassword;

    public DemoAccount(Environment environment,
                       boolean enabled,
                       String username,
                       String password) {
        this(environment, enabled, username, password, "", "");
    }

    @Autowired
    public DemoAccount(Environment environment,
                       @Value("${app.demo.account-enabled:false}") boolean enabled,
                       @Value("${app.demo.username:}") String username,
                       @Value("${app.demo.password:}") String password,
                       @Value("${app.demo.admin-username:}") String adminUsername,
                       @Value("${app.demo.admin-password:}") String adminPassword) {
        boolean nonProd = enabled
                && Arrays.stream(environment.getActiveProfiles()).noneMatch("production"::equalsIgnoreCase);
        String safeUser = username == null ? "" : username.trim();
        String safePwd = password == null ? "" : password;
        String safeAdminUser = adminUsername == null ? "" : adminUsername.trim();
        String safeAdminPwd = adminPassword == null ? "" : adminPassword;

        this.studentEnabled = nonProd && !safeUser.isBlank() && !safePwd.isBlank();
        this.username = safeUser;
        this.password = safePwd.getBytes(StandardCharsets.UTF_8);

        // 演示管理员账号必须与普通演示账号不同名，且同样严禁在 production profile 启用
        this.adminEnabled = nonProd && !safeAdminUser.isBlank() && !safeAdminPwd.isBlank()
                && !safeAdminUser.equals(safeUser);
        this.adminUsername = safeAdminUser;
        this.adminPassword = safeAdminPwd.getBytes(StandardCharsets.UTF_8);
    }

    public boolean isEnabled() {
        return studentEnabled || adminEnabled;
    }

    public boolean matches(String candidateUsername) {
        if (candidateUsername == null) {
            return false;
        }
        return (studentEnabled && this.username.equals(candidateUsername))
                || (adminEnabled && this.adminUsername.equals(candidateUsername));
    }

    public boolean passwordMatches(String candidate) {
        return studentEnabled && candidate != null
                && MessageDigest.isEqual(password, candidate.getBytes(StandardCharsets.UTF_8));
    }

    public boolean passwordMatches(String candidateUsername, String candidatePassword) {
        if (candidateUsername == null || candidatePassword == null) {
            return false;
        }
        byte[] candidateBytes = candidatePassword.getBytes(StandardCharsets.UTF_8);
        if (studentEnabled && this.username.equals(candidateUsername)) {
            return MessageDigest.isEqual(password, candidateBytes);
        }
        if (adminEnabled && this.adminUsername.equals(candidateUsername)) {
            return MessageDigest.isEqual(adminPassword, candidateBytes);
        }
        return false;
    }
}
