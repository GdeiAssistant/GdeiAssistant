package cn.gdeiassistant.common.interceptor;

import cn.gdeiassistant.common.filter.ActuatorAccessFilter;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.RoleAuthorizationProvider;
import cn.gdeiassistant.common.spi.UserSanctionProvider;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminAndActuatorGuardTest {

    @Test
    void adminAuthInterceptorBlocksUnauthorizedAndAllowsMatchingRole() throws Exception {
        RoleAuthorizationProvider provider = (username, roles) -> "admin_user".equals(username);
        AdminAuthInterceptor interceptor = new AdminAuthInterceptor(provider);

        MockHttpServletRequest unauthReq = new MockHttpServletRequest("GET", "/api/admin/dashboard");
        MockHttpServletResponse unauthRes = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(unauthReq, unauthRes, new Object()));
        assertEquals(401, unauthRes.getStatus());

        MockHttpServletRequest forbiddenReq = new MockHttpServletRequest("GET", "/api/admin/dashboard");
        forbiddenReq.setAttribute("user", new User("normal_user"));
        MockHttpServletResponse forbiddenRes = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(forbiddenReq, forbiddenRes, new Object()));
        assertEquals(403, forbiddenRes.getStatus());

        // 百分号编码路径变体也不能绕过 /api/admin 角色拦截
        MockHttpServletRequest encodedAdminReq = new MockHttpServletRequest("GET", "/api/%61dmin/dashboard");
        encodedAdminReq.setAttribute("user", new User("normal_user"));
        MockHttpServletResponse encodedAdminRes = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(encodedAdminReq, encodedAdminRes, new Object()));
        assertEquals(403, encodedAdminRes.getStatus());

        MockHttpServletRequest okReq = new MockHttpServletRequest("GET", "/api/admin/dashboard");
        okReq.setAttribute("user", new User("admin_user"));
        MockHttpServletResponse okRes = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(okReq, okRes, new Object()));
    }

    @Test
    void apiAuthInterceptorBlocksMutedUsersOnCommunityWrites() throws Exception {
        ApiAuthInterceptor interceptor = new ApiAuthInterceptor(List.of("/api/auth"));
        UserSanctionProvider sanctionProvider = username -> "muted_user".equals(username);
        interceptor.setUserSanctionProvider(sanctionProvider);

        MockHttpServletRequest postReq = new MockHttpServletRequest("POST", "/api/secret/1/comment");
        postReq.setAttribute("sessionId", "s1");
        postReq.setAttribute("user", new User("muted_user"));
        MockHttpServletResponse postRes = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(postReq, postRes, new Object()));
        assertEquals(403, postRes.getStatus());

        // 百分号编码绕过也必须被拦截
        MockHttpServletRequest encodedPostReq = new MockHttpServletRequest("POST", "/api/%65xpress/1/comment");
        encodedPostReq.setAttribute("sessionId", "s1");
        encodedPostReq.setAttribute("user", new User("muted_user"));
        MockHttpServletResponse encodedPostRes = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(encodedPostReq, encodedPostRes, new Object()));
        assertEquals(403, encodedPostRes.getStatus());

        MockHttpServletRequest getReq = new MockHttpServletRequest("GET", "/api/secret/1");
        getReq.setAttribute("sessionId", "s1");
        getReq.setAttribute("user", new User("muted_user"));
        MockHttpServletResponse getRes = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(getReq, getRes, new Object()));

        // 被禁言用户仍可完成已有跑腿交易或删除自己的订单
        MockHttpServletRequest finishTradeReq = new MockHttpServletRequest("POST", "/api/delivery/trade/42/finishtrade");
        finishTradeReq.setAttribute("sessionId", "s1");
        finishTradeReq.setAttribute("user", new User("muted_user"));
        assertTrue(interceptor.preHandle(finishTradeReq, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest deleteOrderReq = new MockHttpServletRequest("DELETE", "/api/delivery/order/42");
        deleteOrderReq.setAttribute("sessionId", "s1");
        deleteOrderReq.setAttribute("user", new User("muted_user"));
        assertTrue(interceptor.preHandle(deleteOrderReq, new MockHttpServletResponse(), new Object()));

        // 被禁言用户仍可检索失物招领及标记会话已读
        MockHttpServletRequest searchLostReq = new MockHttpServletRequest("POST", "/api/lostandfound/lostitem/type/0/start/0");
        searchLostReq.setAttribute("sessionId", "s1");
        searchLostReq.setAttribute("user", new User("muted_user"));
        assertTrue(interceptor.preHandle(searchLostReq, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest markReadReq = new MockHttpServletRequest("PUT", "/api/social/conversations/10/read");
        markReadReq.setAttribute("sessionId", "s1");
        markReadReq.setAttribute("user", new User("muted_user"));
        assertTrue(interceptor.preHandle(markReadReq, new MockHttpServletResponse(), new Object()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void actuatorAccessFilterAllowsHealthAndSecretAndBlocksAnonymousMetrics() throws Exception {
        ObjectProvider<RoleAuthorizationProvider> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn((username, roles) -> "ops_admin".equals(username));
        ActuatorAccessFilter filter = new ActuatorAccessFilter(provider, "secret-123");

        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest healthReq = new MockHttpServletRequest("GET", "/actuator/health/liveness");
        filter.doFilter(healthReq, new MockHttpServletResponse(), chain);
        verify(chain, times(1)).doFilter(eq(healthReq), any());

        MockHttpServletRequest anonMetrics = new MockHttpServletRequest("GET", "/actuator/prometheus");
        MockHttpServletResponse anonRes = new MockHttpServletResponse();
        filter.doFilter(anonMetrics, anonRes, chain);
        assertEquals(403, anonRes.getStatus());

        // 百分号编码路径变体不能绕过 Actuator 访问保护
        MockHttpServletRequest encodedMetrics = new MockHttpServletRequest("GET", "/%61ctuator/metrics");
        MockHttpServletResponse encodedRes = new MockHttpServletResponse();
        filter.doFilter(encodedMetrics, encodedRes, chain);
        assertEquals(403, encodedRes.getStatus());

        MockHttpServletRequest secretMetrics = new MockHttpServletRequest("GET", "/actuator/metrics");
        secretMetrics.addHeader("X-Cron-Secret", "secret-123");
        filter.doFilter(secretMetrics, new MockHttpServletResponse(), chain);
        verify(chain, times(1)).doFilter(eq(secretMetrics), any());

        MockHttpServletRequest adminMetrics = new MockHttpServletRequest("GET", "/actuator/info");
        adminMetrics.setAttribute("user", new User("ops_admin"));
        filter.doFilter(adminMetrics, new MockHttpServletResponse(), chain);
        verify(chain, times(1)).doFilter(eq(adminMetrics), any());
    }
}
