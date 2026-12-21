package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.pojo.dto.SchoolDTO;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.BeansException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ZfsoftAuthProviderTest {
    private static final String ADAPTER = "campus.adapters.zfsoft.";
    private static final String TOKEN = "x".repeat(32);
    private static final String WEST = "campus.schools.west.zfsoft.";
    private final MockEnvironment env = new MockEnvironment();
    private final DemoAccount demo = new DemoAccount(env, true, "visitor", "synthetic");
    private final UserCertificateService sessions = mock(UserCertificateService.class);
    private final UserDataService data = mock(UserDataService.class);
    private final CampusAdapterClient fake = mock(CampusAdapterClient.class);

    private final AdapterSessionCache cache = mock(AdapterSessionCache.class);
    private final StringEncryptUtils encryption = mock(StringEncryptUtils.class);

    private AnnotationConfigApplicationContext start() {
        var context = new AnnotationConfigApplicationContext();
        context.setEnvironment(env);
        var factory = context.getBeanFactory();
        factory.registerSingleton("cache", cache);
        factory.registerSingleton("encryption", encryption);
        factory.registerSingleton("demo", demo);
        factory.registerSingleton("sessions", sessions);
        factory.registerSingleton("data", data);
        context.register(SchoolCatalog.class, DemoAuthProvider.class, GdeiCasAuthProvider.class, AdapterConfiguration.class);
        context.refresh();
        return context;
    }

    private void configure(boolean adapter) {
        when(encryption.isActive()).thenReturn(true);
        if (adapter) {
            env.setProperty(ADAPTER + "base-url", "https://adapter.invalid");
            env.setProperty(ADAPTER + "token", TOKEN);
        }
        env.setProperty("campus.schools.gdei.auth", "gdei-cas");
        env.setProperty("campus.schools.gdei.enabled", "true");
        env.setProperty("campus.schools.gdei.capabilities[0]", "card");
        for (String id : List.of("west", "east", "closed")) {
            String prefix = "campus.schools." + id + ".";
            env.setProperty(prefix + "auth", "zfsoft");
            env.setProperty(prefix + "enabled", Boolean.toString(!id.equals("closed")));
            env.setProperty(prefix + "zfsoft.host", id + ".invalid");
            env.setProperty(prefix + "capabilities[0]", "academic");
        }
        env.setProperty("campus.schools.east.zfsoft.ssl", "false");
        env.setProperty(WEST + "captcha-type", "captcha");
        env.setProperty(WEST + "login-url-path", "/login");
    }

    @Test
    void noAdapterLeavesLegacyProvidersAndCapabilitiesAlone() {
        try (var context = start()) {
            assertThat(context.getBeansOfType(CampusAdapterClient.class)).isEmpty();
            assertThat(context.getBeansOfType(AdapterAuthProvider.class)).isEmpty();
            var schools = context.getBean(SchoolCatalog.class).enabledSchools();
            assertThat(schools).extracting(SchoolDTO::id).containsExactly("gdei", "demo");
            assertThat(schools).allMatch(s -> s.capabilities().equals(List.of("academic", "card")));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"base-url", "token", "host", "port", "ssl", "timeout-ms", "short", "missing", "disabled"})
    void failsAtStartup(String invalid) {
        configure(!invalid.equals("missing"));
        switch (invalid) {
            case "short" -> env.setProperty(ADAPTER + "token", "x".repeat(31));
            case "missing" -> { }
            case "disabled" -> env.setProperty("campus.schools.closed.zfsoft.host", " ");
            case "host" -> env.setProperty(WEST + invalid, " ");
            case "port" -> env.setProperty(WEST + invalid, "65536");
            case "ssl" -> env.setProperty(WEST + invalid, "unknown");
            case "timeout-ms" -> env.setProperty(ADAPTER + invalid, "0");
            default -> env.setProperty(ADAPTER + invalid, " ");
        }
        assertThrows(BeansException.class, this::start);
        verifyNoInteractions(sessions, data);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/", "relative", "//host", "/a/", "/a//b", "/./a", "/a/..", "/a/../b",
            "/a%2fb", "/a?x", "/a#x", "/a b", "/中文", "/a/b/c/d/e", "/a\\b", "/a\n"})
    void rejectsInvalidPathPrefixAtStartup(String prefix) {
        configure(true);
        env.setProperty(WEST + "path-prefix", prefix);
        assertThat(assertThrows(BeansException.class, this::start).getMostSpecificCause())
                .hasMessageContaining("Invalid ZFSoft school path prefix");
    }

    @Test
    void catalogAdvertisesOnlyExplicitAcademicAccess() {
        configure(true);
        env.setProperty("campus.schools.west.capabilities[1]", "card");
        env.setProperty("campus.schools.east.capabilities[0]", "card");
        try (var context = start()) {
            var catalog = context.getBean(SchoolCatalog.class);
            assertThat(catalog.enabledSchools()).filteredOn(s -> s.id().equals("west"))
                    .singleElement().extracting(SchoolDTO::capabilities).isEqualTo(List.of("academic"));
            assertThat(catalog.enabledSchools()).filteredOn(s -> s.id().equals("east"))
                    .singleElement().extracting(SchoolDTO::capabilities).isEqualTo(List.of());
        }
    }

    @Test
    void refusesEnabledSchoolsWithoutEncryption() {
        configure(true);
        when(encryption.isActive()).thenReturn(false);
        assertThat(assertThrows(BeansException.class, this::start).getMostSpecificCause())
                .hasMessageContaining("active field encryption");
    }

    private UserLoginService service() {
        configure(true);
        try (var context = start()) {
            var properties = context.getBean(CampusProperties.class);
            assertThat(properties.toString()).doesNotContain(TOKEN);
            assertThat(properties.adapters().zfsoft().timeoutMs()).isEqualTo(20000);
            assertThat(context.getBeansOfType(CampusAdapterClient.class)).hasSize(1);
            var catalog = context.getBean(SchoolCatalog.class);
            assertThat(catalog.enabledSchools()).extracting(SchoolDTO::id)
                    .containsExactlyInAnyOrder("gdei", "west", "east");
            assertThat(catalog.enabledSchools()).allMatch(s -> s.isDefault()
                    ? s.capabilities().equals(List.of("card")) : s.capabilities().equals(List.of("academic")));
            var provider = new AdapterAuthProvider(properties, fake, data, sessions, cache, encryption);
            return new UserLoginService(new SchoolCatalog(properties, demo,
                    List.of(provider, new GdeiCasAuthProvider(sessions, data))), demo);
        }
    }

    @Test
    void schoolControlsConnectionAndSessionOwnerEvenForIdenticalRawNames() throws Exception {
        env.setProperty(WEST + "path-prefix", "/A-1/b.c/~d_/jwglxt");
        var service = service();
        when(fake.login(any(), eq("Student01"), eq("synthetic"))).thenReturn(new CampusAdapterClient.Session("Student01", "opaque", 2024));
        var order = inOrder(fake, data, sessions);
        for (String id : List.of("west", "east")) {
            String session = id + "-session";
            var login = service.resolveClientLogin(id, " Student01 ");
            service.userLogin(session, login, "synthetic", false);
            var school = id.equals("west")
                    ? new CampusAdapterClient.School("west", "west.invalid", 443, true, "captcha", "/login", "/A-1/b.c/~d_/jwglxt")
                    : new CampusAdapterClient.School("east", "east.invalid", 80, false, null, null, null);
            verify(cache).save(eq(session), eq(id + ":Student01"), matches("zfsoft:[0-9a-f]{64}"), eq("opaque"), eq(2024));
            order.verify(fake).login(school, "Student01", "synthetic");
            order.verify(data).syncUserData(new User(id + ":Student01", "synthetic"), false);
            order.verify(sessions).saveUserLoginCertificate(session, id + ":Student01", "synthetic");
        }
        verifyNoMoreInteractions(fake, data, sessions);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"student01", "Student02", " Student01 ", "west:Student01"})
    void nonCanonicalLoginCannotWriteAnything(String canonical) throws Exception {
        var service = service();
        when(fake.login(any(), any(), any())).thenReturn(new CampusAdapterClient.Session(canonical, "opaque", null));
        var login = service.resolveClientLogin("west", "Student01");
        assertThrows(PasswordIncorrectException.class, () -> service.userLogin("s", login, "synthetic", true));
        verify(fake).login(any(), eq("Student01"), eq("synthetic"));
        verifyNoInteractions(data, sessions, cache);
    }

    @Test
    void batchPasswordWithoutVerifiedSessionCannotLogin() {
        var service = service();
        assertThrows(SchoolCatalog.SchoolNotAvailableException.class,
                () -> service.loginWithStoredPrincipal("job", "west:Student01", "synthetic"));
        verifyNoInteractions(fake, data, sessions, cache);
    }

    @Test
    void disabledUnknownAndInjectedSchoolsNeverReachTransport() {
        var service = service();
        for (String id : List.of("closed", "unknown", "other.invalid")) {
            assertThrows(SchoolCatalog.SchoolNotAvailableException.class,
                    () -> service.resolveClientLogin(id, "Student01"));
        }
        assertThrows(PasswordIncorrectException.class, () -> service.resolveClientLogin("west", "east:Student01"));
        verifyNoInteractions(fake, data, sessions);
    }
}
