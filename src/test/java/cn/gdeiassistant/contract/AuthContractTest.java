package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.ratelimit.FakeRateLimitRedis;
import cn.gdeiassistant.common.ratelimit.SlidingWindowRateLimiter;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.controller.AuthController;
import cn.gdeiassistant.core.userlogin.service.LoginThrottle;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.LoginFixture;
import cn.gdeiassistant.core.userlogin.service.UserLoginService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contract tests for auth endpoints.
 * Verifies token issuance shape and error response format — used by
 * WeChat Mini Program and other clients to validate session lifecycle.
 */
class AuthContractTest {

    private final FakeRateLimitRedis redis = new FakeRateLimitRedis();
    private MockMvc mockMvc;
    private UserLoginService userLoginService;
    private UserCertificateService userCertificateService;
    private JwtUtil jwtUtil;
    private CampusCredentialService campusCredentialService;
    private UserDataService userDataService;

    @BeforeEach
    void setUp() throws Exception {
        userCertificateService = mock(UserCertificateService.class);
        jwtUtil = mock(JwtUtil.class);
        campusCredentialService = mock(CampusCredentialService.class);
        userDataService = mock(UserDataService.class);

        userLoginService = spy(LoginFixture.service(userCertificateService, userDataService));
        doNothing().when(userLoginService).userLogin(anyString(), any(), anyString(), anyBoolean());
        mockMvc = endpoint(userLoginService, 5, 900);
    }

    private MockMvc endpoint(UserLoginService service, int limit, int seconds) {
        var throttle = new LoginThrottle(new SlidingWindowRateLimiter(redis.template), limit, seconds);
        var controller = new AuthController(null, service, userCertificateService, jwtUtil,
                campusCredentialService, userDataService, throttle);
        return MockMvcBuilders.standaloneSetup(controller).build();
    }

    private MockHttpServletRequestBuilder login(String username, String password) {
        return post("/api/auth/login").header("Accept-Language", "en-US")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"%s"}
                        """.formatted(username, password));
    }

    @Test
    void failuresAcrossInstancesBlockNormalizedAccountBeforeCasUntilExpiry() throws Exception {
        var first = endpoint(LoginFixture.service(userCertificateService, userDataService), 5, 900);
        var second = endpoint(LoginFixture.service(userCertificateService, userDataService), 5, 900);
        doThrow(new PasswordIncorrectException()).when(userCertificateService)
                .syncUpdateSessionCertificate(anyString(), anyString(), anyString());

        for (int i = 0; i < 5; i++) {
            (i % 2 == 0 ? first : second).perform(login(i % 2 == 0 ? " Student " : "student", "wrong"))
                    .andExpect(status().isUnauthorized());
        }
        assertEquals(Set.of("rate:login:" + StringEncryptUtils.sha256HexString("student")), redis.keys());
        second.perform(login("STUDENT", "correct"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "900"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(429))
                .andExpect(jsonPath("$.errorCode").value("LOGIN_THROTTLED"))
                .andExpect(jsonPath("$.message").value("Too many failed sign-in attempts. Please try again later."));
        redis.advanceMillis(899999);
        first.perform(login("student", "wrong")).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "1"));
        verify(userCertificateService, times(5)).syncUpdateSessionCertificate(anyString(), anyString(), anyString());
        verifyNoInteractions(jwtUtil, campusCredentialService, userDataService);

        second.perform(login("other", "wrong")).andExpect(status().isUnauthorized());
        redis.advanceMillis(1);
        first.perform(login("student", "wrong")).andExpect(status().isUnauthorized());
        verify(userCertificateService, times(7)).syncUpdateSessionCertificate(anyString(), anyString(), anyString());
    }

    @Test
    void successfulLoginResetsPreviousFailuresAcrossInstances() throws Exception {
        var first = endpoint(userLoginService, 2, 30);
        var second = endpoint(userLoginService, 2, 30);
        doThrow(new PasswordIncorrectException()).when(userLoginService)
                .userLogin(anyString(), any(), eq("wrong"), anyBoolean());
        first.perform(login("student", "wrong")).andExpect(status().isUnauthorized());
        second.perform(login("student", "correct")).andExpect(status().isOk());
        first.perform(login("student", "wrong")).andExpect(status().isUnauthorized());
        second.perform(login("student", "wrong")).andExpect(status().isUnauthorized());
        first.perform(login("student", "correct")).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "30"));
    }

    @Test
    void upstreamErrorsNeitherCountNorClearPasswordFailures() throws Exception {
        var endpoint = endpoint(userLoginService, 2, 30);
        doThrow(new PasswordIncorrectException(), new NetWorkTimeoutException(), new ServerErrorException(),
                new PasswordIncorrectException()).when(userLoginService)
                .userLogin(anyString(), any(), anyString(), anyBoolean());
        endpoint.perform(login("student", "wrong")).andExpect(status().isUnauthorized());
        endpoint.perform(login("student", "wrong")).andExpect(status().isInternalServerError());
        endpoint.perform(login("student", "wrong")).andExpect(status().isInternalServerError());
        endpoint.perform(login("student", "wrong")).andExpect(status().isUnauthorized());
        endpoint.perform(login("student", "wrong")).andExpect(status().isTooManyRequests());
        verify(userLoginService, times(4)).userLogin(anyString(), any(), anyString(), anyBoolean());
    }

    @Test
    void redisFailureStillLimitsPasswordRejectionsLocally() throws Exception {
        redis.unavailable = true;
        var endpoint = endpoint(userLoginService, 1, 30);
        doThrow(new PasswordIncorrectException()).when(userLoginService)
                .userLogin(anyString(), any(), anyString(), anyBoolean());
        endpoint.perform(login("student", "wrong")).andExpect(status().isUnauthorized());
        endpoint.perform(login("STUDENT", "wrong")).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("LOGIN_THROTTLED"));
        verify(userLoginService).userLogin(anyString(), any(), anyString(), anyBoolean());
    }

    @Test
    void demoPasswordFailuresUseTheSameThrottle() throws Exception {
        var service = LoginFixture.service(userCertificateService, userDataService,
                new DemoAccount(new MockEnvironment(), true, "demo-student", "demo-pass"));
        var endpoint = endpoint(service, 1, 30);
        endpoint.perform(login("demo-student", "wrong")).andExpect(status().isUnauthorized());
        endpoint.perform(login("demo-student", "demo-pass")).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("LOGIN_THROTTLED"))
                .andExpect(jsonPath("$.message").value("Too many failed sign-in attempts. Please try again later."));
        verifyNoInteractions(userCertificateService, userDataService, jwtUtil);
    }

    @Test
    void loginSuccessReturnsTokenInData() throws Exception {
        when(jwtUtil.createToken(anyString(), anyString(), anyString())).thenReturn("jwt-token-example");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"password\":\"testpass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").value("jwt-token-example"));
    }

    @Test
    void loginWithWrongPasswordReturnsUnauthorized() throws Exception {
        doThrow(new PasswordIncorrectException("账号或密码错误"))
                .when(userLoginService).userLogin(anyString(), any(), anyString(), anyBoolean());

        mockMvc.perform(post("/api/auth/login")
                        .header("Accept-Language", "en-US")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").exists())
                .andExpect(jsonPath("$.message").value("Incorrect username or password"));
    }

    @Test
    void loginWithConsentReturnsPersistenceFlagWhenConsentRecordingFails() throws Exception {
        when(jwtUtil.createToken(anyString(), anyString(), anyString())).thenReturn("jwt-token-example");
        doThrow(new RuntimeException("db down"))
                .when(campusCredentialService).recordConsentByUsername(anyString(), any());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"password\":\"testpass\",\"campusCredentialConsent\":true,\"consentScene\":\"LOGIN\",\"policyDate\":\"2026-04-25\",\"effectiveDate\":\"2026-05-11\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").value("jwt-token-example"))
                .andExpect(jsonPath("$.data.campusCredentialConsentPersisted").value("false"));
    }

    @Test
    void cleanupPendingReturnsConflictWithoutIssuingTokenOrPersistingConsent() throws Exception {
        doThrow(new cn.gdeiassistant.common.exception.AccountCleanupPendingException())
                .when(userLoginService).userLogin(anyString(), any(), anyString(), anyBoolean());
        mockMvc.perform(post("/api/auth/login").header("Accept-Language", "en-US")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\",\"password\":\"testpass\",\"campusCredentialConsent\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value(40901))
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.message").value("Account deletion cleanup is still in progress. Please sign in again later."));
        verifyNoInteractions(jwtUtil, campusCredentialService, userDataService);
    }

    @Test
    void loginMissingUsernameReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"testpass\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginMissingPasswordReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testuser\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void logoutReturnsSuccess() throws Exception {
        // Logout is always successful regardless of session state.
        // Testing with no session attribute (null path) since static HTTP client
        // cleanup is a side-effect not testable in standalone MockMvc.
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void validateReturnsSuccessShape() throws Exception {
        // In production, ApiAuthInterceptor returns 401 before this method is
        // reached when the JWT is invalid. Standalone MockMvc does not register
        // interceptors, so this test validates the controller response shape only.
        mockMvc.perform(get("/api/auth/validate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"));
    }
}
