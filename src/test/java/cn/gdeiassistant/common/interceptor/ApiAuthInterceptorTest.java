package cn.gdeiassistant.common.interceptor;

import cn.gdeiassistant.common.constant.SettingConstantUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiAuthInterceptorTest {

    private final ApiAuthInterceptor interceptor = new ApiAuthInterceptor(List.of("/api/auth", "/about"));

    @ParameterizedTest
    @CsvSource({
            "/api/module, true",
            "/api/module/, true",
            "/api/module/state/detail, true",
            "/api/modulex, false",
            "/api/module-other/state, false",
            "/api/Module, false",
            "/api/%6Dodule/state, true",
            "/api/module%78/state, false",
            "/api//module//state, true",
            "/api//modulex/state, false",
            "/api/auth/loginX, false",
            "/api/schools, true",
            "/api/school-submissions, true",
            "/api/school-submissions/x, false",
            "/api/school-submissions/, false",
            "/api/%73chool-submissions, false",
            "/api/schools/, false",
            "/api//schools, false",
            "/api/%73chools, false"
    })
    void matchesOnlyWholeSegmentsAfterSpringLookup(String uri, boolean allowed) throws Exception {
        var auth = new ApiAuthInterceptor(List.of(SettingConstantUtils.LOGIN_INTERCEPTOR_EXCEPTION_LIST));
        var request = new MockHttpServletRequest("GET", uri);
        var response = new MockHttpServletResponse();
        assertEquals(allowed, auth.preHandle(request, response, this));
        assertEquals(allowed ? 200 : 401, response.getStatus());
    }

    @Test
    void shouldAllowOptionsRequestsWithoutAuthentication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/secret/profile");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertTrue(allowed);
        assertEquals(200, response.getStatus());
    }

    @Test
    void shouldAllowWhitelistedPathsWithoutSession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertTrue(allowed);
    }

    @Test
    void shouldRejectProtectedApiRequestsWithoutSession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/secret/profile");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertFalse(allowed);
        assertEquals(401, response.getStatus());
        assertEquals("{\"success\":false,\"code\":401,\"message\":\"Unauthorized\",\"errorCode\":\"AUTH_REQUIRED\"}", response.getContentAsString());
    }

    @Test
    void shouldAllowProtectedApiRequestsWhenSessionIdExists() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/secret/profile");
        request.setAttribute("sessionId", "session-1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertTrue(allowed);
        assertEquals(200, response.getStatus());
    }
}
