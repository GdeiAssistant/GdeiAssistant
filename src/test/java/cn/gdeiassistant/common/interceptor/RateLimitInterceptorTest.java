package cn.gdeiassistant.common.interceptor;

import cn.gdeiassistant.common.annotation.RateLimit;
import cn.gdeiassistant.common.ratelimit.FakeRateLimitRedis;
import cn.gdeiassistant.common.ratelimit.SlidingWindowRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class RateLimitInterceptorTest {

    private final FakeRateLimitRedis redis = new FakeRateLimitRedis();
    private RateLimitInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new RateLimitInterceptor(new SlidingWindowRateLimiter(redis.template));
    }

    private HandlerMethod mockHandlerWithRateLimit(int maxRequests, int windowSeconds) {
        HandlerMethod handlerMethod = mock(HandlerMethod.class);
        RateLimit rateLimit = mock(RateLimit.class);
        when(rateLimit.maxRequests()).thenReturn(maxRequests);
        when(rateLimit.windowSeconds()).thenReturn(windowSeconds);
        when(handlerMethod.getMethodAnnotation(RateLimit.class)).thenReturn(rateLimit);
        return handlerMethod;
    }

    private HandlerMethod mockHandlerWithoutRateLimit() {
        HandlerMethod handlerMethod = mock(HandlerMethod.class);
        when(handlerMethod.getMethodAnnotation(RateLimit.class)).thenReturn(null);
        return handlerMethod;
    }

    @Test
    void sharesSlidingWindowAcrossInstancesAndReturnsRemainingSeconds() throws Exception {
        var other = new RateLimitInterceptor(new SlidingWindowRateLimiter(redis.template));
        HandlerMethod handler = mockHandlerWithRateLimit(2, 60);
        var request = new MockHttpServletRequest("POST", "/api/auth/login");
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), handler));
        redis.advanceMillis(10000);
        assertTrue(other.preHandle(request, new MockHttpServletResponse(), handler));
        redis.advanceMillis(49501);
        var blocked = new MockHttpServletResponse();
        assertFalse(other.preHandle(request, blocked, handler));
        assertEquals(429, blocked.getStatus());
        assertEquals("1", blocked.getHeader("Retry-After"));
        assertEquals("{\"success\":false,\"code\":429,\"message\":\"请求过于频繁，请稍后再试\"}", blocked.getContentAsString());

        redis.advanceMillis(499);
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), handler));
        assertFalse(other.preHandle(request, new MockHttpServletResponse(), handler));
    }

    @Test
    void redisFailureUsesLocalWindowUntilRedisRecovers() throws Exception {
        redis.unavailable = true;
        HandlerMethod handler = mockHandlerWithRateLimit(1, 60);
        var request = new MockHttpServletRequest("POST", "/api/auth/login");
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), handler));
        var blocked = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, blocked, handler));
        assertEquals(429, blocked.getStatus());
        assertTrue(Integer.parseInt(blocked.getHeader("Retry-After")) > 0);
        redis.unavailable = false;
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), handler));
        assertEquals(1, redis.keys().size());
    }

    @Test
    void shouldAllowRequestsWithinLimit() throws Exception {
        HandlerMethod handler = mockHandlerWithRateLimit(3, 60);

        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
            MockHttpServletResponse response = new MockHttpServletResponse();
            boolean allowed = interceptor.preHandle(request, response, handler);
            assertTrue(allowed, "Request " + (i + 1) + " should be allowed");
            assertEquals(200, response.getStatus());
        }
    }

    @Test
    void shouldReturn429WhenLimitExceeded() throws Exception {
        HandlerMethod handler = mockHandlerWithRateLimit(3, 60);

        // 先发 3 个请求用完配额
        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
            MockHttpServletResponse response = new MockHttpServletResponse();
            interceptor.preHandle(request, response, handler);
        }

        // 第 4 个请求应被拒绝
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean allowed = interceptor.preHandle(request, response, handler);

        assertFalse(allowed);
        assertEquals(429, response.getStatus());
        assertTrue(response.getContentAsString().contains("请求过于频繁"));
    }

    @Test
    void shouldNotLimitEndpointsWithoutAnnotation() throws Exception {
        HandlerMethod handler = mockHandlerWithoutRateLimit();

        for (int i = 0; i < 100; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/profile");
            MockHttpServletResponse response = new MockHttpServletResponse();
            boolean allowed = interceptor.preHandle(request, response, handler);
            assertTrue(allowed);
        }
    }

    @Test
    void shouldNotLimitNonHandlerMethodHandler() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/test");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 传入一个普通 Object（非 HandlerMethod）
        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertTrue(allowed);
    }

    @Test
    void shouldTrackDifferentIPsSeparately() throws Exception {
        HandlerMethod handler = mockHandlerWithRateLimit(2, 60);

        // IP-A 发 2 个请求
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
            request.setRemoteAddr("192.168.1.1");
            MockHttpServletResponse response = new MockHttpServletResponse();
            interceptor.preHandle(request, response, handler);
        }

        // IP-A 第 3 个应被拒
        MockHttpServletRequest blockedRequest = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedRequest.setRemoteAddr("192.168.1.1");
        MockHttpServletResponse blockedResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(blockedRequest, blockedResponse, handler));
        assertEquals(429, blockedResponse.getStatus());

        // IP-B 应仍然允许
        MockHttpServletRequest otherIpRequest = new MockHttpServletRequest("POST", "/api/auth/login");
        otherIpRequest.setRemoteAddr("192.168.1.2");
        MockHttpServletResponse otherIpResponse = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(otherIpRequest, otherIpResponse, handler));
    }

    @Test
    void shouldRespectXForwardedForHeader() throws Exception {
        HandlerMethod handler = mockHandlerWithRateLimit(1, 60);

        MockHttpServletRequest request1 = new MockHttpServletRequest("POST", "/api/auth/login");
        request1.addHeader("X-Forwarded-For", "10.0.0.1, 10.0.0.2");
        MockHttpServletResponse response1 = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(request1, response1, handler));

        // 同一个 X-Forwarded-For 的第 2 个请求应被拒
        MockHttpServletRequest request2 = new MockHttpServletRequest("POST", "/api/auth/login");
        request2.addHeader("X-Forwarded-For", "10.0.0.1, 10.0.0.3");
        MockHttpServletResponse response2 = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request2, response2, handler));
        assertEquals(429, response2.getStatus());
    }

    @Test
    void shouldIgnoreXForwardedForHeaderFromUntrustedPublicRemoteAddr() throws Exception {
        HandlerMethod handler = mockHandlerWithRateLimit(1, 60);

        MockHttpServletRequest request1 = new MockHttpServletRequest("POST", "/api/auth/login");
        request1.setRemoteAddr("203.0.113.10");
        request1.addHeader("X-Forwarded-For", "1.1.1.1");
        assertTrue(interceptor.preHandle(request1, new MockHttpServletResponse(), handler));

        // 即使伪造了不同的 X-Forwarded-For，非受信任公网直连仍按 remoteAddr 限流
        MockHttpServletRequest request2 = new MockHttpServletRequest("POST", "/api/auth/login");
        request2.setRemoteAddr("203.0.113.10");
        request2.addHeader("X-Forwarded-For", "2.2.2.2");
        MockHttpServletResponse response2 = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request2, response2, handler));
        assertEquals(429, response2.getStatus());
    }

    @Test
    void shouldTrackDifferentPathsSeparately() throws Exception {
        HandlerMethod handler = mockHandlerWithRateLimit(1, 60);

        // /api/auth/login 第 1 个
        MockHttpServletRequest loginReq = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse loginResp = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(loginReq, loginResp, handler));

        // /api/auth/login 第 2 个应被拒
        MockHttpServletRequest loginReq2 = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse loginResp2 = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(loginReq2, loginResp2, handler));

        // /api/upload/presignedUrl 应仍然允许（不同路径）
        MockHttpServletRequest uploadReq = new MockHttpServletRequest("GET", "/api/upload/presignedUrl");
        MockHttpServletResponse uploadResp = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(uploadReq, uploadResp, handler));
    }

    @Test
    void shouldNotLogFullAuthenticatedRateLimitKey(CapturedOutput output) throws Exception {
        HandlerMethod handler = mockHandlerWithRateLimit(1, 60);
        String syntheticSessionId = "synthetic-session-rate-limit-test";

        MockHttpServletRequest firstRequest = new MockHttpServletRequest("POST", "/api/card/charge");
        firstRequest.setAttribute("sessionId", syntheticSessionId);
        assertTrue(interceptor.preHandle(firstRequest, new MockHttpServletResponse(), handler));

        MockHttpServletRequest blockedRequest = new MockHttpServletRequest("POST", "/api/card/charge");
        blockedRequest.setAttribute("sessionId", syntheticSessionId);
        MockHttpServletResponse blockedResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(blockedRequest, blockedResponse, handler));

        assertEquals(429, blockedResponse.getStatus());
        assertTrue(output.getAll().contains("请求限流"));
        assertFalse(output.getAll().contains(syntheticSessionId));
        assertFalse(output.getAll().contains("session:"));
    }

    @Test
    void shouldPreserveCurrentBucketWhenExceedingCleanupThreshold() throws Exception {
        redis.unavailable = true;
        HandlerMethod handler = mockHandlerWithRateLimit(1, 60);

        for (int i = 0; i < 1005; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setAttribute("sessionId", "active-session-" + i);
            assertTrue(interceptor.preHandle(req, new MockHttpServletResponse(), handler));
        }

        MockHttpServletRequest first = new MockHttpServletRequest("POST", "/api/auth/login");
        first.setAttribute("sessionId", "target-session-1006");
        assertTrue(interceptor.preHandle(first, new MockHttpServletResponse(), handler));

        MockHttpServletRequest second = new MockHttpServletRequest("POST", "/api/auth/login");
        second.setAttribute("sessionId", "target-session-1006");
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(second, blocked, handler));
        assertEquals(429, blocked.getStatus());
    }
}
