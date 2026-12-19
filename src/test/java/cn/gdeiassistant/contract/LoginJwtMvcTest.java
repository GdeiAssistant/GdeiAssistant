package cn.gdeiassistant.contract;

import cn.gdeiassistant.common.web.SessionIdArgumentResolver;
import cn.gdeiassistant.common.constant.ObservabilityConstants;
import cn.gdeiassistant.common.constant.SettingConstantUtils;
import cn.gdeiassistant.common.filter.JwtSessionIdFilter;
import cn.gdeiassistant.common.interceptor.ApiAuthInterceptor;
import cn.gdeiassistant.common.pojo.config.JWTConfig;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.tools.springutils.RedisDaoUtils;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.core.campuscredential.controller.CampusCredentialController;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.core.charge.pojo.entity.ChargeOrderEntity;
import cn.gdeiassistant.core.charge.pojo.vo.ChargeVO;
import cn.gdeiassistant.core.charge.service.ChargeIdempotencyService;
import cn.gdeiassistant.core.charge.service.ChargeOrderService;
import cn.gdeiassistant.core.charge.service.ChargeService;
import cn.gdeiassistant.core.chargerequest.controller.ChargeOrderController;
import cn.gdeiassistant.core.chargerequest.controller.ChargeRequestController;
import cn.gdeiassistant.core.ipaddress.service.IPAddressService;
import cn.gdeiassistant.core.objectstorage.controller.ObjectStorageController;
import cn.gdeiassistant.core.objectstorage.service.UploadService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoginJwtMvcTest {
    private static final String SESSION = "synthetic-session";
    private static final String USER = "synthetic-user";
    private static final String DEVICE = "synthetic-device";

    @EnableAspectJAutoProxy
    static class ProxyConfig {}

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final UserCertificateService sessions = mock(UserCertificateService.class);
    private final CampusCredentialService credentials = mock(CampusCredentialService.class);
    private final ChargeService charges = mock(ChargeService.class);
    private final ChargeIdempotencyService idempotency = mock(ChargeIdempotencyService.class);
    private final ChargeOrderService orders = mock(ChargeOrderService.class);
    private final UploadService uploads = mock(UploadService.class);
    private MockMvc mvc;
    private String bearer;

    @BeforeEach
    void setUp() {
        var config = new JWTConfig(null);
        config.setSecret(UUID.randomUUID().toString());
        var jwt = new JwtUtil(config);
        bearer = "Bearer " + jwt.createToken(SESSION, USER, "gdei");
        when(sessions.getUserLoginCertificate(SESSION)).thenReturn(new User(USER));
        when(sessions.isAccountActive(USER)).thenReturn(true);

        context.register(ProxyConfig.class, ObservabilityConstants.class, SimpleMeterRegistry.class);
        // Discover the actual controller advice, including the token stack on revisions that have it.
        context.scan("cn.gdeiassistant.common.aspect", "cn.gdeiassistant.core.token.service",
                "cn.gdeiassistant.common.redis.logintoken");
        context.getBeanFactory().registerSingleton("jwtConfig", config);
        context.getBeanFactory().registerSingleton("jwtUtil", jwt);
        context.getBeanFactory().registerSingleton("redis", mock(RedisDaoUtils.class));
        context.getBeanFactory().registerSingleton("mapper", new ObjectMapper());
        context.getBeanFactory().registerSingleton("addresses", mock(IPAddressService.class));
        context.getBeanFactory().registerSingleton("sessions", sessions);
        context.registerBean(ChargeRequestController.class,
                () -> new ChargeRequestController(charges, idempotency, orders, sessions));
        context.registerBean(ChargeOrderController.class, () -> new ChargeOrderController(orders, sessions));
        context.registerBean(ObjectStorageController.class, () -> new ObjectStorageController(uploads));
        context.registerBean(CampusCredentialController.class, () -> new CampusCredentialController(credentials));
        context.refresh();

        mvc = MockMvcBuilders.standaloneSetup(context.getBean(ChargeRequestController.class),
                        context.getBean(ChargeOrderController.class), context.getBean(ObjectStorageController.class),
                        context.getBean(CampusCredentialController.class))
                .setCustomArgumentResolvers(new SessionIdArgumentResolver())
                .addFilters(new JwtSessionIdFilter(jwt, sessions))
                .addInterceptors(new ApiAuthInterceptor(List.of(SettingConstantUtils.LOGIN_INTERCEPTOR_EXCEPTION_LIST)))
                .build();
    }

    @AfterEach
    void close() {
        context.close();
    }

    private static MockHttpServletRequestBuilder charge() {
        return post("/api/card/charge").header("X-Device-ID", DEVICE).header("Idempotency-Key", "synthetic-key")
                .param("amount", "50").param("password", "synthetic-password");
    }

    private static MockHttpServletRequestBuilder upload() {
        return get("/api/upload/presignedUrl").param("fileName", "sample.png").param("contentType", "image/png");
    }

    static Stream<MockHttpServletRequestBuilder> endpoints() {
        return Stream.of(charge(), get("/api/card/charge/orders/one"), get("/api/card/charge/orders"), upload());
    }

    @ParameterizedTest
    @MethodSource("endpoints")
    void rejectsMissingAndInvalidJwt(MockHttpServletRequestBuilder request) throws Exception {
        assertUnauthorized(request);
        assertUnauthorized(request.header("Authorization", "Bearer invalid"));
        verifyNoInteractions(sessions);
    }

    @ParameterizedTest
    @MethodSource("endpoints")
    void rejectsMissingSessionAndInactiveAccount(MockHttpServletRequestBuilder request) throws Exception {
        when(sessions.getUserLoginCertificate(SESSION)).thenReturn(null, new User(USER));
        when(sessions.isAccountActive(USER)).thenReturn(false);
        request.header("Authorization", bearer);
        assertUnauthorized(request);
        assertUnauthorized(request);
        verify(sessions).isAccountActive(USER);
    }

    private void assertUnauthorized(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("AUTH_REQUIRED"));
        verifyNoInteractions(charges, orders, idempotency, uploads);
    }

    private void assertSuccess(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request.header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(sessions).isAccountActive(USER);
    }

    @Test
    void loginJwtReachesCharge() throws Exception {
        var order = new ChargeOrderEntity();
        order.setOrderId("one");
        when(orders.createOrder(USER, 50, "synthetic-key", null, null, DEVICE)).thenReturn(order);
        when(charges.chargeRequest(SESSION, 50)).thenReturn(new ChargeVO());

        assertSuccess(charge());
        var flow = inOrder(sessions, idempotency, charges);
        flow.verify(sessions).verifyCurrentPassword(USER, "synthetic-password");
        flow.verify(idempotency).begin(USER, ChargeIdempotencyService.ENDPOINT_CARD_CHARGE, "synthetic-key", 50, DEVICE);
        flow.verify(charges).chargeRequest(SESSION, 50);
    }

    @Test
    void loginJwtReachesOrderDetail() throws Exception {
        assertSuccess(get("/api/card/charge/orders/one"));
        verify(orders).queryOrder("one", USER);
    }

    @Test
    void loginJwtReachesOrderList() throws Exception {
        assertSuccess(get("/api/card/charge/orders"));
        verify(orders).queryRecentOrders(USER, null, null, null);
    }

    @Test
    void revokeConsentUsesFilteredSessionDespiteQueryParameter() throws Exception {
        assertSuccess(post("/api/campus-credential/revoke").queryParam("sessionId", "query-session"));
        verify(credentials).revokeConsent(SESSION);
        verifyNoMoreInteractions(credentials);
    }

    @Test
    void loginJwtReachesUpload() throws Exception {
        assertSuccess(upload());
        verify(uploads).createPresignedUpload(SESSION, "sample.png", "image/png");
    }
}
