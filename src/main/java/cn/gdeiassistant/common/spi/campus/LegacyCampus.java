package cn.gdeiassistant.common.spi.campus;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.SessionCertificateProvider;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.function.Predicate;

/** Only GDEI and demo have unscoped principals, even after a school is removed. */
public final class LegacyCampus {
    private static final String CHECKED = LegacyCampus.class.getName();

    private LegacyCampus() { }

    private static SchoolPrincipal parse(String principal) {
        try {
            return principal == null ? null : SchoolPrincipal.parse(principal);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    // A batch also needs a valid stored identity to log in.
    public static boolean allowsLogin(String principal) {
        checkedRequest();
        SchoolPrincipal stored = parse(principal);
        return stored != null && stored.namespace() == null;
    }

    /** Check the filtered identity without fetching a certificate before input validation. */
    public static void checkRequest() {
        checkedRequest();
    }

    private static boolean checkedRequest() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) return false;
        var request = attrs.getRequest();
        if (Boolean.TRUE.equals(request.getAttribute(CHECKED))) return true;
        if (!(request.getAttribute("user") instanceof User user) || user.getUsername() == null) return false;
        rejectScoped(user.getUsername());
        request.setAttribute(CHECKED, Boolean.TRUE);
        return true;
    }

    private static void rejectScoped(String principal) {
        SchoolPrincipal identity = parse(principal);
        if (identity != null && identity.namespace() != null) throw new FeatureNotEnabledException();
    }

    public static void checkPrincipal(String principal) {
        if (!checkedRequest()) rejectScoped(principal);
    }

    public static void checkSession(SessionCertificateProvider certificates, String sessionId) {
        if (checkedRequest() || sessionId == null || sessionId.isBlank()) return;
        User user = certificates.getUserLoginCertificate(sessionId);
        if (user != null) rejectScoped(user.getUsername());
    }

    /** Academic access must never mark a scoped request as trusted for legacy upstreams. */
    public static User academicUser(SessionCertificateProvider certificates, String sessionId, Predicate<String> enabled) {
        String filtered = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                && attrs.getRequest().getAttribute("user") instanceof User user) {
            filtered = user.getUsername();
        }
        User login = certificates.getUserLoginCertificate(sessionId);
        String principal = login == null ? null : login.getUsername();
        if ((filtered != null && filtered.contains(":")) || (principal != null && principal.contains(":"))) {
            SchoolPrincipal identity = parse(principal);
            if (identity == null || identity.namespace() == null || !enabled.test(identity.namespace())
                    || filtered != null && !filtered.equals(principal)) throw new FeatureNotEnabledException();
        }
        return login;
    }

    /** Preserve the business lookup, including a null result after concurrent logout. */
    public static User sessionUser(SessionCertificateProvider certificates, String sessionId) {
        boolean checked = checkedRequest();
        User user = certificates.getUserLoginCertificate(sessionId);
        if (!checked && user != null) rejectScoped(user.getUsername());
        return user;
    }
}
