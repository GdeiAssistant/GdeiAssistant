package cn.gdeiassistant.common.filter;

import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.RoleAuthorizationProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 在 Servlet Filter 层保护 /actuator/**（Spring Boot Actuator 使用独立 HandlerMapping，不走普通 MVC Interceptor）。
 * 仅放行 /actuator/health 及其探针子路径，其余端点需要有效的 X-Cron-Secret 或管理员角色。
 */
@Component
@Order(10)
public class ActuatorAccessFilter extends OncePerRequestFilter {

    private final ObjectProvider<RoleAuthorizationProvider> roleAuthorizationProvider;
    private final String cronSecret;

    public ActuatorAccessFilter(
            ObjectProvider<RoleAuthorizationProvider> roleAuthorizationProvider,
            @Value("${app.cron.secret:}") String cronSecret) {
        this.roleAuthorizationProvider = roleAuthorizationProvider;
        this.cronSecret = cronSecret;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        String path = (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath))
                ? uri.substring(contextPath.length()) : uri;

        if (!path.startsWith("/actuator")) {
            filterChain.doFilter(request, response);
            return;
        }

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())
                || path.equals("/actuator/health")
                || path.startsWith("/actuator/health/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String headerSecret = request.getHeader("X-Cron-Secret");
        if (cronSecret != null && !cronSecret.isEmpty() && headerSecret != null
                && MessageDigest.isEqual(
                        headerSecret.getBytes(StandardCharsets.UTF_8),
                        cronSecret.getBytes(StandardCharsets.UTF_8))) {
            filterChain.doFilter(request, response);
            return;
        }

        RoleAuthorizationProvider provider = roleAuthorizationProvider != null
                ? roleAuthorizationProvider.getIfAvailable()
                : null;
        Object userAttr = request.getAttribute("user");
        if (userAttr instanceof User user && provider != null
                && provider.hasAnyRole(user.getUsername(), "SUPER_ADMIN", "OPERATOR")) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().print("{\"success\":false,\"code\":403,\"message\":\"Forbidden\",\"errorCode\":\"USER_GROUP_NO_ACCESS\"}");
        response.getWriter().flush();
    }
}
