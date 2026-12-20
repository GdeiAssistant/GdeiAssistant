package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.config.application.ApplicationWebMvcConfig;
import cn.gdeiassistant.common.filter.ActuatorAccessFilter;
import cn.gdeiassistant.common.filter.JwtSessionIdFilter;
import cn.gdeiassistant.common.pojo.config.JWTConfig;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.ratelimit.SlidingWindowRateLimiter;
import cn.gdeiassistant.common.spi.RoleAuthorizationProvider;
import cn.gdeiassistant.common.tools.springutils.ModuleUtils;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.core.cron.controller.CronController;
import cn.gdeiassistant.core.gradequery.service.GradeCronService;
import cn.gdeiassistant.core.module.controller.ModuleController;
import cn.gdeiassistant.core.social.websocket.SocialRealtimeHandler;
import cn.gdeiassistant.core.social.websocket.SocialWebSocketConfig;
import cn.gdeiassistant.core.userlogin.controller.AuthController;
import cn.gdeiassistant.core.userlogin.controller.SchoolController;
import cn.gdeiassistant.core.userlogin.service.LoginThrottle;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.UserLoginService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ApiAuthRoutesMvcTest {

    private final AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext();
    private final String cronSecret = UUID.randomUUID().toString();
    private MockMvc mvc;
    private String bearer;

    @BeforeAll
    void setup() throws Exception {
        var config = new JWTConfig(null);
        config.setSecret(UUID.randomUUID().toString());
        var jwt = new JwtUtil(config);
        var sessions = mock(UserCertificateService.class);
        when(sessions.getUserLoginCertificate("session")).thenReturn(new User("synthetic"));
        when(sessions.isAccountActive("synthetic")).thenReturn(true);
        bearer = "Bearer " + jwt.createToken("session", "synthetic", "demo");

        var service = mock(UserLoginService.class);
        var login = mock(UserLoginService.ResolvedLogin.class);
        when(service.resolveClientLogin(null, "synthetic")).thenReturn(login);
        when(login.principal()).thenReturn("synthetic");
        when(login.effectiveSchool()).thenReturn("demo");

        context.setServletContext(new MockServletContext());
        context.register(ApplicationWebMvcConfig.class, SocialWebSocketConfig.class, ProbeController.class);
        context.addBeanFactoryPostProcessor(beans -> {
            beans.registerSingleton("limiter", mock(SlidingWindowRateLimiter.class));
            beans.registerSingleton("realtime", mock(SocialRealtimeHandler.class));
            beans.registerSingleton("auth", new AuthController(null, service, sessions, jwt,
                    null, null, mock(LoginThrottle.class)));
            beans.registerSingleton("schools", new SchoolController(mock(SchoolCatalog.class)));
            beans.registerSingleton("modules", new ModuleController(new ModuleUtils()));
            beans.registerSingleton("cron", new CronController((GradeCronService) null, null, null, cronSecret));
        });
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(new JwtSessionIdFilter(jwt, sessions),
                        new ActuatorAccessFilter(context.getBeanProvider(RoleAuthorizationProvider.class), cronSecret))
                .build();
    }

    @AfterAll
    void close() {
        context.close();
    }

    @Test
    void publicControllersAnswerWithoutSession() throws Exception {
        mvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("""
                                {"username":"synthetic","password":"synthetic"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.token").isNotEmpty());
        mvc.perform(post("/api/auth/logout")).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        mvc.perform(get("/api/schools")).andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        mvc.perform(get("/api/module/state/detail")).andExpect(status().isOk()).andExpect(jsonPath("$.data.core").isMap());
    }

    @Test
    void handshakeReachesWebSocketHandlerWithoutSession() throws Exception {
        // A plain GET reaches handshake validation but cannot upgrade a MockMvc connection.
        var result = mvc.perform(get("/api/social/realtime")).andExpect(status().isBadRequest()).andReturn();
        assertInstanceOf(WebSocketHttpRequestHandler.class, result.getHandler());
    }

    @Test
    void cronAndActuatorKeepTheirOwnAccessChecks() throws Exception {
        for (String path : List.of("/cron/grade", "/cron/schedule", "/cron/news")) {
            mvc.perform(post(path)).andExpect(status().isForbidden());
            mvc.perform(post(path).header("X-Cron-Secret", cronSecret)).andExpect(status().isOk());
        }
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/metrics")).andExpect(status().isForbidden());
    }

    @Test
    void mappedLookAlikesRequireSession() throws Exception {
        assertAuthRequired(post("/api/auth/loginX"));
        assertAuthRequired(post("/api/auth/logoutX"));
        assertAuthRequired(get("/api/modulex"));
        assertAuthRequired(get("/api/social/realtimex"));
        assertAuthRequired(get(URI.create("/api/module%2Fother/detail")));
        assertAuthRequired(get(URI.create("/api/%73chools")));
        mvc.perform(get("/api/modulex").header("Authorization", bearer)).andExpect(status().isOk());
    }

    @Test
    void frameworkOptionsRemainPublicButExplicitHandlersRequireSession() throws Exception {
        mvc.perform(options("/api/auth/validate")).andExpect(status().isOk());
        mvc.perform(options("/api/auth/validate")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk());
        assertAuthRequired(options("/api/probe"));
    }

    @Test
    void sessionAndRoleChecksStillApply() throws Exception {
        assertAuthRequired(get("/api/auth/validate"));
        mvc.perform(get("/api/auth/validate").header("Authorization", bearer)).andExpect(status().isOk());
        for (String path : List.of("/api/module/state", "/api/module/core/state")) {
            assertAuthRequired(get(path));
            mvc.perform(get(path).header("Authorization", bearer)).andExpect(status().isForbidden());
        }
    }

    private void assertAuthRequired(RequestBuilder request) throws Exception {
        mvc.perform(request).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.errorCode").value("AUTH_REQUIRED"));
    }

    // Mapped stand-ins ensure a missing route cannot mask a missing authentication check.
    @RestController
    static class ProbeController {
        @PostMapping({"/api/auth/loginX", "/api/auth/logoutX"})
        String postProbe() { return "ok"; }

        @GetMapping({"/api/modulex", "/api/social/realtimex", "/api/{name}/detail", "/actuator/health", "/actuator/metrics"})
        String getProbe() { return "ok"; }

        @RequestMapping(path = "/api/probe", method = RequestMethod.OPTIONS)
        String optionsProbe() { return "ok"; }
    }
}
