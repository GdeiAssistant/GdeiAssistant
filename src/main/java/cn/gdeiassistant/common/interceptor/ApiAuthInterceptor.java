package cn.gdeiassistant.common.interceptor;

import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.constant.SettingConstantUtils;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.common.spi.RoleAuthorizationProvider;
import cn.gdeiassistant.common.spi.UserSanctionProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.UrlPathHelper;
import tools.jackson.databind.json.JsonMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 无状态 API 鉴权：仅根据 request 中的 sessionId attribute（由 JWT Filter 注入）判断是否已认证。
 * 不依赖 HttpSession，适用于 Vue3 + REST API 架构。
 */
public class ApiAuthInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ApiAuthInterceptor.class);
    private static final List<String> COMMUNITY_WRITE_PREFIXES = List.of(
            "/api/secret", "/api/express", "/api/marketplace", "/api/lostandfound",
            "/api/topic", "/api/photograph", "/api/delivery", "/api/dating", "/api/social/conversations"
    );
    private final List<String> exceptionList;
    private RoleAuthorizationProvider roleAuthorizationProvider;
    private UserSanctionProvider userSanctionProvider;
    private String actuatorSecret;

    public ApiAuthInterceptor(List<String> exceptionList) {
        this.exceptionList = exceptionList;
    }

    public void setRoleAuthorizationProvider(RoleAuthorizationProvider roleAuthorizationProvider) {
        this.roleAuthorizationProvider = roleAuthorizationProvider;
    }

    public void setUserSanctionProvider(UserSanctionProvider userSanctionProvider) {
        this.userSanctionProvider = userSanctionProvider;
    }

    public void setActuatorSecret(String actuatorSecret) {
        this.actuatorSecret = actuatorSecret;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        // 仅跳过框架处理的预检和自动 OPTIONS，显式映射的控制器仍需鉴权。
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())
                && (!(handler instanceof HandlerMethod) || pattern == null)) {
            return true;
        }

        String path = UrlPathHelper.defaultInstance.getLookupPathForRequest(request);
        if (path == null || path.isEmpty()) {
            path = "/";
        }

        if (path.startsWith("/actuator")) {
            return handleActuatorAccess(request, response, path);
        }

        // 同时核对 MVC 匹配的路由，避免 URL 解码将段内的 %2F 当作路由分隔符。
        String route = pattern instanceof String matched ? matched : path;
        if (SettingConstantUtils.isPublicRoute(request.getMethod(), route)
                && route.equals(path)
                && request.getRequestURI().equals(request.getContextPath() + path)) {
            return true;
        }
        for (String entry : exceptionList) {
            if (SettingConstantUtils.matchesPath(path, entry) && SettingConstantUtils.matchesPath(route, entry)) {
                return true;
            }
        }

        // 仅对 /api 请求做鉴权：无 sessionId 则 401
        if (path.startsWith("/api") || SettingConstantUtils.matchesPath(route, "/api")) {
            String sessionId = (String) request.getAttribute("sessionId");
            if (sessionId == null || sessionId.isEmpty()) {
                if (Boolean.TRUE.equals(request.getAttribute("sessionUnavailable"))) {
                    response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                    response.setContentType("application/json");
                    response.setCharacterEncoding("UTF-8");
                    JsonMapper.shared().writeValue(response.getWriter(),
                            JsonResult.serviceUnavailable(request.getHeader("Accept-Language")));
                    return false;
                }
                String safePath = path.replace('\r', '_').replace('\n', '_').replace('\t', '_');
                log.error("401拦截原因: 请求中无 sessionId（可能 Authorization 头为空或格式不对、JWT 解析或验签失败、Redis 中无对应 Session） path={}", safePath);
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                response.getWriter().print("{\"success\":false,\"code\":401,\"message\":\"Unauthorized\",\"errorCode\":\"AUTH_REQUIRED\"}");
                response.getWriter().flush();
                response.getWriter().close();
                return false;
            }
            if (isCommunityWriteRequest(request.getMethod(), path) && userSanctionProvider != null) {
                Object userAttr = request.getAttribute("user");
                if (userAttr instanceof User user && userSanctionProvider.isUserMuted(user.getUsername())) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.setCharacterEncoding("UTF-8");
                    JsonResult result = new JsonResult(403, false,
                            Messages.forLanguage("auth.muted", request.getHeader("Accept-Language")));
                    result.setErrorCode("USER_MUTED");
                    JsonMapper.shared().writeValue(response.getWriter(), result);
                    return false;
                }
            }
        }

        return true;
    }

    private boolean isCommunityWriteRequest(String method, String path) {
        if (method == null || "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method) || "DELETE".equalsIgnoreCase(method)) {
            return false;
        }
        // 允许被禁言用户完成已接单跑腿履约、查询失物招领及标记私信已读（非发布/互动写入）
        if ((path.startsWith("/api/delivery/trade/") && path.endsWith("/finishtrade"))
                || path.startsWith("/api/lostandfound/lostitem/type/")
                || (path.startsWith("/api/social/conversations/") && path.endsWith("/read"))) {
            return false;
        }
        for (String prefix : COMMUNITY_WRITE_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private boolean handleActuatorAccess(HttpServletRequest request, HttpServletResponse response, String path) throws Exception {
        if (path.equals("/actuator/health") || path.startsWith("/actuator/health/")) {
            return true;
        }
        String headerSecret = request.getHeader("X-Cron-Secret");
        if (actuatorSecret != null && !actuatorSecret.isEmpty() && headerSecret != null
                && MessageDigest.isEqual(
                        headerSecret.getBytes(StandardCharsets.UTF_8),
                        actuatorSecret.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        Object userAttr = request.getAttribute("user");
        if (userAttr instanceof User user && roleAuthorizationProvider != null
                && roleAuthorizationProvider.hasAnyRole(user.getUsername(), "SUPER_ADMIN", "OPERATOR")) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().print("{\"success\":false,\"code\":403,\"message\":\"Forbidden\",\"errorCode\":\"USER_GROUP_NO_ACCESS\"}");
        response.getWriter().flush();
        return false;
    }
}
