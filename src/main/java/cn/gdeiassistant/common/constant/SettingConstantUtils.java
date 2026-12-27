package cn.gdeiassistant.common.constant;

public class SettingConstantUtils {

    public static boolean isPublicRoute(String method, String path) {
        if ("/api/school-submissions".equals(path)) return "GET".equals(method) || "POST".equals(method);
        return "GET".equals(method) && "/api/schools".equals(path);
    }

    public static boolean matchesPath(String path, String entry) {
        return path.equals(entry) || path.startsWith(entry + "/");
    }

    /** 登录拦截器放行的路径及其子路径 */
    public static final String[] LOGIN_INTERCEPTOR_EXCEPTION_LIST = {
            "/api/auth/login",
            "/api/auth/logout",
            "/api/module",
            "/api/social/realtime"
    };
}
