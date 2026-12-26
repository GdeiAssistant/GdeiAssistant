package cn.gdeiassistant.common.interceptor;

import cn.gdeiassistant.common.annotation.RateLimit;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.ratelimit.SlidingWindowRateLimiter;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 基于会话或 IP 的滑动窗口限流拦截器。
 * 当方法标注 @RateLimit 时生效，超过阈值返回 429 Too Many Requests。
 */
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(RateLimitInterceptor.class);

    private final SlidingWindowRateLimiter limiter;

    public RateLimitInterceptor(SlidingWindowRateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        RateLimit rateLimit = handlerMethod.getMethodAnnotation(RateLimit.class);
        if (rateLimit == null) {
            return true;
        }

        String route = request.getRequestURI();
        boolean byIp = false;
        if (handlerMethod.getBean() instanceof RateLimit.IpScope scope) {
            if (!scope.rateLimitEnabled()) return true;
            byIp = true;
            route = handlerMethod.getMethod().toGenericString();
        }
        String key = "rate:request:" + StringEncryptUtils.sha256HexString(getRateLimitKey(request, byIp) + ":" + route);
        long retry = limiter.tryAcquire(key, rateLimit.maxRequests(), rateLimit.windowSeconds());
        if (retry > 0) {
            log.warn("请求限流: maxRequests={}, windowSeconds={}", rateLimit.maxRequests(), rateLimit.windowSeconds());
            response.setHeader("Retry-After", Long.toString(retry));
            String message = Messages.forLanguage("request.tooFrequent", request.getHeader("Accept-Language"));
            response.setStatus(429);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().print("{\"success\":false,\"code\":429,\"message\":\"" + jsonEscape(message) + "\"}");
            response.getWriter().flush();
            return false;
        }

        return true;
    }

    private static String jsonEscape(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }

    private String getRateLimitKey(HttpServletRequest request, boolean byIp) {
        // For authenticated requests, use sessionId to prevent IP spoofing
        Object sessionId = request.getAttribute("sessionId");
        if (!byIp && sessionId != null && !sessionId.toString().isEmpty()) {
            return "session:" + sessionId;
        }
        // Only trust X-Forwarded-For when the immediate peer is a loopback or private proxy
        String remoteAddr = request.getRemoteAddr();
        if (isTrustedProxy(remoteAddr)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isEmpty()) {
                String clientIp = forwarded.split(",")[0].trim();
                if (!clientIp.isEmpty()) {
                    return "ip:" + clientIp;
                }
            }
        }
        return "ip:" + remoteAddr;
    }

    private static boolean isTrustedProxy(String addr) {
        if (addr == null || addr.isEmpty()) {
            return false;
        }
        if ("127.0.0.1".equals(addr) || addr.startsWith("127.")
                || "::1".equals(addr) || "0:0:0:0:0:0:0:1".equals(addr)) {
            return true;
        }
        if (addr.startsWith("10.") || addr.startsWith("192.168.")) {
            return true;
        }
        if (addr.startsWith("172.")) {
            int secondDot = addr.indexOf('.', 4);
            if (secondDot > 4) {
                try {
                    int secondOctet = Integer.parseInt(addr.substring(4, secondDot));
                    return secondOctet >= 16 && secondOctet <= 31;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return false;
    }
}
