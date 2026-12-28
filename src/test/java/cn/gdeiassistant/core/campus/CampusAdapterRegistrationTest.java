package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.service.*;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.BeansException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CampusAdapterRegistrationTest {
    private static final String ADAPTER = "campus.adapters.qiangzhi.";
    private static final String SCHOOL = "campus.schools.north.qiangzhi.";
    private final MockEnvironment env = new MockEnvironment()
            .withProperty("campus.schools.gdei.auth", "gdei-cas")
            .withProperty("campus.schools.gdei.enabled", "true");
    private final UserCertificateService certificates = mock(UserCertificateService.class);
    private final StringEncryptUtils encryption = mock(StringEncryptUtils.class);

    private void configure(String id, String kind) {
        String prefix = "campus.schools." + id + ".";
        env.setProperty(prefix + "auth", kind);
        env.setProperty(prefix + "enabled", "true");
        env.setProperty(prefix + "experimental", "true");
        env.setProperty(prefix + "capabilities[0]", "academic");
        env.setProperty(prefix + "capabilities[1]", "card");
        env.setProperty(prefix + kind + ".host", id + ".invalid");
        env.setProperty("campus.adapters." + kind + ".base-url", "https://" + kind + ".invalid");
        env.setProperty("campus.adapters." + kind + ".token", kind.repeat(6));
        when(encryption.isActive()).thenReturn(true);
    }

    private AnnotationConfigApplicationContext start() {
        var context = new AnnotationConfigApplicationContext();
        context.setEnvironment(env);
        var factory = context.getBeanFactory();
        factory.registerSingleton("demo", new DemoAccount(env, false, "", ""));
        factory.registerSingleton("encryption", encryption);
        factory.registerSingleton("certificates", certificates);
        factory.registerSingleton("data", mock(UserDataService.class));
        factory.registerSingleton("redisTemplate", mock(RedisTemplate.class));
        context.register(SchoolCatalog.class, UserLoginService.class, GdeiCasAuthProvider.class,
                AdapterConfiguration.class, AdapterSessionCache.class, AdapterAcademicProvider.Schools.class,
                AcademicProviderRegistry.class, DefaultSchoolResolver.class);
        context.refresh();
        return context;
    }

    @Test
    void noBaseUrlCreatesNoAdapterBeans() {
        try (var context = start()) {
            assertThat(context.getBeansOfType(AdapterAuthProvider.class)).isEmpty();
            assertThat(context.getBeansOfType(CampusAdapterClient.class)).isEmpty();
            assertThat(context.getBeansOfType(AdapterSessionCache.class)).isEmpty();
            assertThat(context.getBeansOfType(AcademicProviderRegistry.Source.class)).isEmpty();
        }
    }

    @Test
    void qiangzhiAloneBindsDefaultsAndFiltersCapabilities() throws Exception {
        configure("north", "qiangzhi");
        configure("only", "qiangzhi");
        configure("closed", "qiangzhi");
        env.setProperty("campus.schools.closed.enabled", "false");
        env.setProperty("campus.schools.only.capabilities[0]", "card");
        env.setProperty("campus.schools.only.qiangzhi.ssl", "false");
        try (var context = start()) {
            var properties = context.getBean(CampusProperties.class);
            assertThat(properties.toString()).doesNotContain("qiangzhi".repeat(6));
            assertEquals(20000, properties.adapters().qiangzhi().timeoutMs());
            var north = properties.schools().get("north").qiangzhi();
            assertEquals("encoded", north.loginVariant());
            assertEquals(443, north.port());
            assertEquals(80, properties.schools().get("only").qiangzhi().port());
            assertEquals("qiangzhi", context.getBean(AdapterAuthProvider.class).authType());
            assertThat(context.getBeansOfType(CampusAdapterClient.class)).containsOnlyKeys("qiangzhiAdapterClient");
            var catalog = context.getBean(SchoolCatalog.class);
            assertThat(catalog.enabledSchools()).filteredOn(s -> s.id().equals("north")).singleElement().satisfies(s -> {
                assertTrue(s.experimental());
                assertEquals(List.of("academic"), s.capabilities());
            });
            assertThat(catalog.enabledSchools()).filteredOn(s -> s.id().equals("only")).singleElement()
                    .satisfies(s -> assertThat(s.capabilities()).isEmpty());
            var registry = context.getBean(AcademicProviderRegistry.class);
            assertEquals("north", registry.forUser("north:Student01").schoolId());
            assertThrows(IllegalStateException.class, () -> registry.forSchool("only"));
            assertThrows(IllegalStateException.class, () -> registry.forSchool("closed"));
            var service = context.getBean(UserLoginService.class);
            assertThrows(SchoolCatalog.SchoolNotAvailableException.class,
                    () -> service.resolveClientLogin("closed", "Student01"));
            assertEquals("only:Student01", service.resolveClientLogin("only", "Student01").principal());
            assertThrows(SchoolCatalog.SchoolNotAvailableException.class,
                    () -> service.loginWithStoredPrincipal("job", "north:Student01", "synthetic"));
        }
    }

    @Test
    void supwisdomAloneBindsItsOwnSchoolAndRefusesVariants() {
        configure("south", "supwisdom");
        env.setProperty("campus.schools.south.supwisdom.path-prefix", "/integration");
        try (var context = start()) {
            assertThat(context.getBeansOfType(CampusAdapterClient.class)).containsOnlyKeys("supwisdomAdapterClient");
            assertEquals("supwisdom", context.getBean(AdapterAuthProvider.class).authType());
            assertEquals("/integration", context.getBean(CampusProperties.class).schools().get("south").supwisdom().pathPrefix());
            assertEquals("south", context.getBean(AcademicProviderRegistry.class).forUser("south:Student01").schoolId());
        }
        env.setProperty("campus.schools.south.supwisdom.login-variant", "sess");
        assertThrows(BeansException.class, this::start);
    }

    @Test
    void bothKindsUseTheirOwnTransportAndOnlyTheirOwnSchools() throws Exception {
        configure("north", "qiangzhi");
        configure("west", "zfsoft");
        env.setProperty(ADAPTER + "timeout-ms", "1234");
        env.setProperty(SCHOOL + "login-variant", "sess");
        env.setProperty(SCHOOL + "path-prefix", "/edu");
        env.setProperty(SCHOOL + "port", "8443");
        env.setProperty(SCHOOL + "login-url-path", "/login");
        env.setProperty(SCHOOL + "captcha-type", "captcha");
        env.setProperty("campus.schools.west.zfsoft.path-prefix", "/jwglxt");
        try (var context = start()) {
            var properties = context.getBean(CampusProperties.class);
            assertEquals(new CampusProperties.AdapterSchool("north.invalid", 8443, true, "captcha", "/login", "/edu", "sess"),
                    properties.schools().get("north").qiangzhi());
            String original = """
                    {"host":"west.invalid","port":443,"ssl":true,"captchaType":null,"loginUrlPath":null,"pathPrefix":"/jwglxt"}""";
            assertEquals("zfsoft:" + StringEncryptUtils.sha256HexString(original), properties.bindingFor("west"));
            var registry = context.getBean(AcademicProviderRegistry.class);
            assertThat(context.getBeansOfType(AdapterAuthProvider.class)).hasSize(2);
            assertThat(context.getBeansOfType(CampusAdapterClient.class)).hasSize(2);
            assertThat(context.getBeansOfType(AdapterSessionCache.class)).hasSize(1);
            for (String id : List.of("north", "west")) {
                String kind = id.equals("north") ? "qiangzhi" : "zfsoft";
                var provider = (AdapterAcademicProvider) registry.forUser(id + ":Student01");
                assertEquals(kind, provider.auth().authType());
                assertTrue(provider.auth().supports(id));
                var client = context.getBean(kind + "AdapterClient", CampusAdapterClient.class);
                assertSame(client, ReflectionTestUtils.getField(provider.auth(), "client"));
                assertEquals("https://" + kind + ".invalid/v1", String.valueOf(ReflectionTestUtils.getField(client, "endpoint")));
                var http = (OkHttpClient) ReflectionTestUtils.getField(client, "calls");
                assertEquals(id.equals("north") ? 1234 : 20000, http.callTimeoutMillis());
            }
            var west = (AdapterAcademicProvider) registry.forSchool("west");
            when(certificates.getUserLoginCertificate("s")).thenReturn(new User("north:Student01"));
            assertThrows(FeatureNotEnabledException.class, () -> west.fetchStudentSchedule("s"));
            assertThrows(FeatureNotEnabledException.class,
                    () -> west.auth().read("s", "north", (client, school, session) -> fail("wrong adapter")));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"host", "disabled", "port", "ssl", "prefix", "base-url", "token", "timeout-ms",
            "variant", "blank", "zfsoft-variant", "missing", "encryption"})
    void invalidConfigurationFailsStartup(String invalid) {
        if (!invalid.equals("missing")) configure("north", "qiangzhi");
        switch (invalid) {
            case "disabled" -> {
                env.setProperty("campus.schools.north.enabled", "false");
                env.setProperty(SCHOOL + "host", " ");
            }
            case "host" -> env.setProperty(SCHOOL + "host", " ");
            case "port" -> env.setProperty(SCHOOL + "port", "65536");
            case "ssl" -> env.setProperty(SCHOOL + "ssl", "unknown");
            case "prefix" -> env.setProperty(SCHOOL + "path-prefix", "/a/../b");
            case "base-url" -> env.setProperty(ADAPTER + "base-url", " ");
            case "token" -> env.setProperty(ADAPTER + "token", "x".repeat(31));
            case "timeout-ms" -> env.setProperty(ADAPTER + "timeout-ms", "0");
            case "variant" -> env.setProperty(SCHOOL + "login-variant", "SESS");
            case "blank" -> env.setProperty(SCHOOL + "login-variant", "");
            case "zfsoft-variant" -> {
                configure("west", "zfsoft");
                env.setProperty("campus.schools.west.zfsoft.login-variant", "sess");
            }
            case "missing" -> {
                configure("west", "zfsoft");
                env.setProperty("campus.schools.north.auth", "qiangzhi");
                env.setProperty(SCHOOL + "host", "north.invalid");
            }
            case "encryption" -> when(encryption.isActive()).thenReturn(false);
        }
        var error = assertThrows(BeansException.class, this::start);
        if (invalid.equals("missing")) {
            assertThat(error.getMostSpecificCause()).hasMessageContaining("Missing QiangZhi adapter");
        }
        if (invalid.equals("encryption")) {
            assertThat(error.getMostSpecificCause()).hasMessageContaining("QiangZhi requires active field encryption");
        }
        if (invalid.contains("variant") || invalid.equals("blank")) {
            assertThat(error.getMostSpecificCause()).hasMessageContaining("school login variant");
        }
    }
}
