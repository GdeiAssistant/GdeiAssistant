package cn.gdeiassistant.common.spi.campus;

import java.util.regex.Pattern;

/** GDEI and demo share the legacy unprefixed namespace. */
public record SchoolPrincipal(String namespace, String rawUsername) {

    private static final Pattern SCHOOL_ID = Pattern.compile("[a-z][a-z0-9]{1,7}");
    private static final Pattern SCOPED_USERNAME = Pattern.compile("[A-Za-z0-9_.@-]+");

    public SchoolPrincipal {
        if (rawUsername == null || rawUsername.isBlank() || rawUsername.length() > 20 || rawUsername.contains(":")) {
            throw new IllegalArgumentException("Invalid raw username");
        }
        if (namespace != null && (!validSchoolId(namespace) || unprefixed(namespace)
                || !SCOPED_USERNAME.matcher(rawUsername).matches()
                || namespace.length() + 1 + rawUsername.length() > 24)) {
            throw new IllegalArgumentException("Invalid school principal");
        }
    }

    public static boolean validSchoolId(String id) {
        return id != null && SCHOOL_ID.matcher(id).matches();
    }

    private static boolean unprefixed(String school) {
        return SchoolId.GDEI.equals(school) || SchoolId.DEMO.equals(school);
    }

    /** Only client input for namespaced schools is stripped. Stored identities are parsed as-is. */
    public static SchoolPrincipal compose(String school, String username) {
        if (school == null || username == null) throw new IllegalArgumentException("Missing school or username");
        return unprefixed(school) ? new SchoolPrincipal(null, username)
                : new SchoolPrincipal(school, username.strip());
    }

    public static SchoolPrincipal parse(String principal) {
        int separator = principal.indexOf(':');
        return separator < 0 ? new SchoolPrincipal(null, principal)
                : new SchoolPrincipal(principal.substring(0, separator), principal.substring(separator + 1));
    }

    public String value() {
        return namespace == null ? rawUsername : namespace + ":" + rawUsername;
    }
}
