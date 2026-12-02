package cn.gdeiassistant.common.interceptor;

import cn.gdeiassistant.common.annotation.RequireRole;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.RoleAuthorizationProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/**
 * 基于 @RequireRole 注解及 /api/admin/** 路径前缀的角色权限拦截器。
 */
public class AdminAuthInterceptor implements HandlerInterceptor {

    private final RoleAuthorizationProvider roleAuthorizationProvider;

    public AdminAuthInterceptor(RoleAuthorizationProvider roleAuthorizationProvider) {
        this.roleAuthorizationProvider = roleAuthorizationProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        String path = (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath))
                ? uri.substring(contextPath.length()) : uri;

        RequireRole requireRole = null;
        if (handler instanceof HandlerMethod handlerMethod) {
            requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
            if (requireRole == null) {
                requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
            }
        }

        boolean isAdminPath = path.startsWith("/api/admin");
        if (requireRole == null && !isAdminPath) {
            return true;
        }

        Object userAttr = request.getAttribute("user");
        if (!(userAttr instanceof User user) || user.getUsername() == null || user.getUsername().isBlank()) {
            writeJson(response, HttpServletResponse.SC_UNAUTHORIZED,
                    "{\"success\":false,\"code\":401,\"message\":\"Unauthorized\",\"errorCode\":\"AUTH_REQUIRED\"}");
            return false;
        }

        String[] requiredRoles = requireRole != null
                ? requireRole.value()
                : new String[]{"SUPER_ADMIN", "ADMIN", "OPERATOR", "MODERATOR"};

        if (roleAuthorizationProvider == null || !roleAuthorizationProvider.hasAnyRole(user.getUsername(), requiredRoles)) {
            writeJson(response, HttpServletResponse.SC_FORBIDDEN,
                    "{\"success\":false,\"code\":403,\"message\":\"Forbidden\",\"errorCode\":\"USER_GROUP_NO_ACCESS\"}");
            return false;
        }

        return true;
    }

    private void writeJson(HttpServletResponse response, int status, String body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().print(body);
        response.getWriter().flush();
    }
}
