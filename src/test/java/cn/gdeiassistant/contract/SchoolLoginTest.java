package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.config.application.ApplicationWebMvcConfig;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exceptionhandler.GlobalRestExceptionHandler;
import cn.gdeiassistant.common.filter.JwtSessionIdFilter;
import cn.gdeiassistant.common.interceptor.ApiAuthInterceptor;
import cn.gdeiassistant.common.interceptor.RateLimitInterceptor;
import cn.gdeiassistant.common.pojo.config.JWTConfig;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.ratelimit.FakeRateLimitRedis;
import cn.gdeiassistant.common.ratelimit.SlidingWindowRateLimiter;
import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.core.campus.DefaultSchoolResolver;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.controller.AuthController;
import cn.gdeiassistant.core.userlogin.controller.SchoolController;
import cn.gdeiassistant.core.userlogin.service.DemoAuthProvider;
import cn.gdeiassistant.core.userlogin.service.GdeiCasAuthProvider;
import cn.gdeiassistant.core.userlogin.service.LoginThrottle;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog.SchoolNotAvailableException;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.UserLoginService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SchoolLoginTest {

    private final UserCertificateService certificates = mock(UserCertificateService.class);
    private final UserDataService data = mock(UserDataService.class);
    private final CampusCredentialService consent = mock(CampusCredentialService.class);
    private final AuthProvider west = mock(AuthProvider.class);
    private final FakeRateLimitRedis redis = new FakeRateLimitRedis();
    private final ObjectMapper mapper = new ObjectMapper();
    private final MockEnvironment environment = new MockEnvironment();
    private final DemoAccount demo = new DemoAccount(environment, true, "Guest", "synthetic", "Admin", "synthetic");
    private final GdeiCasAuthProvider cas = spy(new GdeiCasAuthProvider(certificates, data));
    private final DemoAuthProvider demoProvider = spy(new DemoAuthProvider(demo, certificates, data));
    private final ApiAuthInterceptor interceptor = new ApplicationWebMvcConfig("", null, null, null, "")
            .apiAuthInterceptor();
    private UserLoginService service;
    private JwtUtil jwt;
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        when(west.authType()).thenReturn("synthetic");
        when(west.supports("west")).thenReturn(true);
        when(west.authenticate(anyString(), anyString(), anyString(), anyString(), anyBoolean()))
                .thenAnswer(call -> {
                    if ("wrong".equals(call.getArgument(3))) throw new PasswordIncorrectException();
                    return call.getArgument(2);
                });
        var config = new JWTConfig(null);
        config.setSecret(UUID.randomUUID().toString());
        jwt = new JwtUtil(config);
        school("gdei", "gdei-cas", true);
        school("demo", "demo", true);
        school("west", "synthetic", true);
        environment.setProperty("campus.schools.west.experimental", "true");
        school("east", "synthetic", false);
        install();
    }

    private void school(String id, String auth, boolean enabled) {
        String prefix = "campus.schools." + id + ".";
        environment.setProperty(prefix + "name", id);
        environment.setProperty(prefix + "auth", auth);
        environment.setProperty(prefix + "enabled", String.valueOf(enabled));
    }

    private void install() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.setEnvironment(environment);
            context.getBeanFactory().registerSingleton("demoAccount", demo);
            context.getBeanFactory().registerSingleton("casProvider", cas);
            context.getBeanFactory().registerSingleton("demoProvider", demoProvider);
            context.getBeanFactory().registerSingleton("westProvider", west);
            context.register(SchoolCatalog.class, UserLoginService.class, SchoolController.class);
            context.refresh();
            service = context.getBean(UserLoginService.class);
            var throttle = new LoginThrottle(new SlidingWindowRateLimiter(redis.template), 1, 30);
            var auth = new AuthController(null, service, certificates, jwt, consent, data, throttle);
            mvc = MockMvcBuilders.standaloneSetup(auth, context.getBean(SchoolController.class))
                    .setControllerAdvice(new GlobalRestExceptionHandler())
                    .addInterceptors(interceptor).build();
        }
    }

    private ResultActions login(String school, String raw, String password) throws Exception {
        var body = new HashMap<String, Object>();
        if (raw != null) body.put("username", raw);
        if (password != null) body.put("password", password);
        body.put("campusCredentialConsent", true);
        if (school != null) body.put("schoolId", school);
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .header("Accept-Language", "en").content(mapper.writeValueAsBytes(body)));
    }

    private String success(String school, String raw, String expectedSchool, String principal) throws Exception {
        var response = login(school, raw, "synthetic").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.campusCredentialConsentPersisted").value("true"))
                .andReturn().getResponse();
        String token = mapper.readTree(response.getContentAsByteArray()).at("/data/token").asText();
        var claims = jwt.verifyAndParse(token);
        assertEquals(principal, claims.get("username").asString());
        assertEquals(expectedSchool, claims.get("school").asString());
        return claims.get("sessionId").asString();
    }

    @Test
    void onlyExactGetIsPublicAndOnlyEnabledPublicFieldsAreReturned() throws Exception {
        var result = mvc.perform(get("/api/schools")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3)).andReturn();
        var schools = mapper.readTree(result.getResponse().getContentAsByteArray()).get("data");
        var expected = new HashSet<>(Set.of("gdei", "demo", "west"));
        for (var school : schools) {
            String id = school.get("id").asText();
            assertTrue(expected.remove(id));
            assertEquals(mapper.readTree("""
                    {"id":"%s","name":"%s","capabilities":[],"isDefault":%s,"experimental":%s}
                    """.formatted(id, id, id.equals("gdei"), id.equals("west"))), school);
        }
        assertTrue(expected.isEmpty());
        for (String path : List.of("/api/schools/", "/api/schools/x", "/api/schoolsOther",
                "/api/schools;extra", "/api/schools")) {
            String method = path.equals("/api/schools") ? "POST" : "GET";
            var response = new MockHttpServletResponse();
            assertFalse(interceptor.preHandle(new MockHttpServletRequest(method, path), response, this));
            assertEquals(401, response.getStatus());
        }
    }

    @Test
    void implicitDefaultAndBothDemoAccountsUseEffectiveSchool() throws Exception {
        for (String request : new String[]{null, "gdei", "demo"}) {
            success(request, "Guest", "demo", "Guest");
            success(request, "Admin", "demo", "Admin");
        }
        verify(certificates, never()).syncUpdateSessionCertificate(anyString(), anyString(), anyString());
        success(null, "guest", "gdei", "guest");
        success("gdei", " Guest ", "gdei", " Guest ");
        success(null, "学生 /A", "gdei", "学生 /A");
        success("gdei", "12345678901234567890", "gdei", "12345678901234567890");
        login("demo", " Guest ", "synthetic").andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "gdei")
    void legacyLoginPreservesWhitespaceFromCasThroughJwt(String school) throws Exception {
        String raw = " Student ";
        String session = success(school, raw, "gdei", raw);
        verify(certificates).syncUpdateSessionCertificate(session, raw, "synthetic");
        verify(certificates).saveUserLoginCertificate(session, raw, "synthetic");
        verify(consent).recordConsentByUsername(eq(raw), any());
        verify(data).syncUserData(new User(raw, "synthetic"), false);
        verify(data).syncUserData(new User(raw, "synthetic"), true);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"gdei", "demo"})
    void legacyValidationUsesTheOriginalLoginGroupAndGlobalHandler(String school) throws Exception {
        validationFailure(login(school, "123456789012345678901", "synthetic"), "username", "Size");
        validationFailure(login(school, " 12345678901234567890 ", "synthetic"), "username", "Size");
        validationFailure(login(school, null, "synthetic"), "username", "NotBlank");
        validationFailure(login(school, "Guest", null), "password", "NotBlank");
        noAuthentication();
    }

    private void validationFailure(ResultActions request, String field, String constraint) throws Exception {
        var result = request.andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(40001))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.message").value("Invalid request parameters")).andReturn();
        var failure = assertInstanceOf(MethodArgumentNotValidException.class, result.getResolvedException());
        assertEquals(constraint, failure.getFieldError(field).getCode());
    }

    @Test
    void legacyOverlengthWithoutAdviceReturnsBadRequest() throws Exception {
        var auth = new AuthController(null, service, certificates, jwt, consent, data, mock(LoginThrottle.class));
        mvc = MockMvcBuilders.standaloneSetup(auth).build();
        login(null, "123456789012345678901", "synthetic").andExpect(status().isBadRequest())
                .andExpect(content().string(""));
        noAuthentication();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"gdei", "demo"})
    void legacySeparatorReturnsWrongPasswordResponseBeforeAnyProvider(String school) throws Exception {
        login(school, "west:Student", "synthetic").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40017))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.message").value("Incorrect username or password"));
        noAuthentication();
    }

    @Test
    void foreignPrincipalFlowsThroughConsentPersistenceThrottleAndToken() throws Exception {
        String session = success("west", " Student ", "west", "west:Student");
        verify(west).authenticate(session, "west:Student", "Student", "synthetic", false);
        verify(consent).recordConsentByUsername(eq("west:Student"), any());
        verify(data).syncUserData(new User("west:Student", "synthetic"), true);
        verifyNoInteractions(certificates);
        assertTrue(redis.keys().isEmpty());
    }

    @Test
    void disabledUnknownOrInvalidSchoolHasStableClientError() throws Exception {
        for (String id : List.of("east", "missing", "WEST", "", " gdei ")) {
            login(id, "Student", "synthetic").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("SCHOOL_NOT_AVAILABLE"))
                    .andExpect(jsonPath("$.message").value("The selected school is unavailable."));
        }
        noAuthentication();
    }

    @Test
    void malformedAndUnknownRequestsStillConsumeTheIpLimit() throws Exception {
        var throttle = mock(LoginThrottle.class);
        var auth = new AuthController(null, service, certificates, jwt, consent, data, throttle);
        mvc = MockMvcBuilders.standaloneSetup(auth).addInterceptors(
                new RateLimitInterceptor(new SlidingWindowRateLimiter(new FakeRateLimitRedis().template)),
                interceptor).build();
        for (int i = 0; i < 5; i++) {
            if (i % 2 == 0) login("missing", "name", "synthetic").andExpect(status().isBadRequest());
            else login(null, "west:name", "synthetic").andExpect(status().isUnauthorized());
        }
        login(null, "name", "synthetic").andExpect(status().isTooManyRequests());
        verifyNoInteractions(throttle);
        noAuthentication();
    }

    @Test
    void disabledEffectiveSchoolCannotBeSelectedImplicitly() throws Exception {
        school("demo", "demo", false);
        install();
        for (String id : new String[]{null, "gdei", "demo"}) {
            login(id, "Admin", "synthetic").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("SCHOOL_NOT_AVAILABLE"));
        }
        noAuthentication();
    }

    @Test
    void invalidNamesAndReservedAccountsStopBeforeThrottle() throws Exception {
        for (String raw : List.of("Guest", " Guest ", "Admin", "west:name", "x：y", "x y", "12345678901234567890")) {
            login("west", raw, "synthetic").andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Incorrect username or password"));
        }
        login("demo", "guest", "synthetic").andExpect(status().isUnauthorized());
        noAuthentication();
    }

    private void noAuthentication() throws Exception {
        assertTrue(redis.keys().isEmpty());
        verifyNoInteractions(certificates, data, consent);
        for (AuthProvider provider : List.of(cas, demoProvider, west)) {
            verify(provider, never()).authenticate(any(), any(), any(), any(), anyBoolean());
        }
    }

    @Test
    void wrongCanonicalCaseCannotIssueTokenOrPersistConsent() throws Exception {
        when(west.authenticate(anyString(), anyString(), eq("Student"), anyString(), anyBoolean()))
                .thenReturn("student");
        login("west", "Student", "synthetic").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.data").isEmpty());
        verifyNoInteractions(consent, data, certificates);
    }

    @Test
    void failuresAreSharedAcrossCaseAndSchoolAliasesButIsolatedAcrossNamespaces() throws Exception {
        login("west", "Student", "wrong").andExpect(status().isUnauthorized());
        success(null, "Student", "gdei", "Student");
        login("west", " student ", "synthetic").andExpect(status().isTooManyRequests());
        login("gdei", "Admin", "wrong").andExpect(status().isUnauthorized());
        login(null, "Admin", "synthetic").andExpect(status().isTooManyRequests());
        login("demo", "Admin", "synthetic").andExpect(status().isTooManyRequests());
    }

    @Test
    void cronUsesExistingPrincipalAndRechecksAvailability() throws Exception {
        service.loginWithStoredPrincipal("job", "west:Student", "synthetic");
        verify(west).authenticate("job", "west:Student", "Student", "synthetic", true);
        service.loginWithStoredPrincipal("job2", " Guest ", "synthetic");
        verify(certificates).syncUpdateSessionCertificate("job2", " Guest ", "synthetic");
        verify(certificates).saveUserLoginCertificate("job2", " Guest ", "synthetic");
        service.loginWithStoredPrincipal("job3", "Admin", "synthetic");
        verify(certificates).saveUserLoginCertificate("job3", "Admin", "synthetic");
        assertThrows(SchoolNotAvailableException.class,
                () -> service.loginWithStoredPrincipal("job4", "east:Student", "synthetic"));
        assertThrows(IllegalArgumentException.class,
                () -> service.loginWithStoredPrincipal("job5", "gdei:Student", "synthetic"));
    }

    @Test
    void sessionSchoolIsIndependentOfTheDisplayClaim() throws Exception {
        var request = new MockHttpServletRequest();
        var user = new User("west:Student");
        request.addHeader("Authorization", "Bearer " + jwt.createToken("session", user.getUsername(), "gdei"));
        when(certificates.getUserLoginCertificate("session")).thenReturn(user);
        when(certificates.isAccountActive(user.getUsername())).thenReturn(true);
        new JwtSessionIdFilter(jwt, certificates).doFilter(request, new MockHttpServletResponse(),
                (req, res) -> {
                    User sessionUser = (User) req.getAttribute("user");
                    assertSame(user, sessionUser);
                    assertEquals("west", new DefaultSchoolResolver(certificates, "gdei").resolve(sessionUser.getUsername()));
                });
    }

    @Test
    void resolverPrioritizesNamespaceThenExactDemoName() {
        when(certificates.isDemoAccount(anyString())).thenAnswer(call -> demo.matches(call.getArgument(0)));
        var resolver = new DefaultSchoolResolver(certificates, "gdei");
        assertEquals("west", resolver.resolve("west:Guest"));
        assertEquals("demo", resolver.resolve("Guest"));
        assertEquals("demo", resolver.resolve("Admin"));
        assertEquals("gdei", resolver.resolve("guest"));
        assertEquals("gdei", resolver.resolve("Student"));
    }
}
