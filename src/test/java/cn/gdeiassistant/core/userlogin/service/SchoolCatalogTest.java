package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userlogin.pojo.dto.SchoolDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.BeansException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SchoolCatalogTest {

    private final MockEnvironment environment = new MockEnvironment();
    private final AuthProvider cas = new GdeiCasAuthProvider(null, null);
    private final DemoAccount demo = new DemoAccount(environment, true, "visitor", "synthetic");

    private SchoolCatalog start(AuthProvider... providers) {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.setEnvironment(environment);
            context.getBeanFactory().registerSingleton("demoAccount", demo);
            for (int i = 0; i < providers.length; i++) {
                context.getBeanFactory().registerSingleton("provider" + i, providers[i]);
            }
            context.register(SchoolCatalog.class);
            context.refresh();
            return context.getBean(SchoolCatalog.class);
        }
    }

    private void school(String id, String auth, boolean enabled) {
        String prefix = "campus.schools." + id + ".";
        environment.setProperty(prefix + "name", id);
        environment.setProperty(prefix + "auth", auth);
        environment.setProperty(prefix + "enabled", Boolean.toString(enabled));
    }

    private void fails(String cause, AuthProvider... providers) {
        assertThatThrownBy(() -> start(providers)).isInstanceOf(BeansException.class)
                .hasRootCauseInstanceOf(IllegalStateException.class).hasStackTraceContaining(cause);
    }

    @Test
    void absentPropertiesUseBothBuiltinsWhenDemoEnabled() {
        var catalog = start(cas, new DemoAuthProvider(demo, null, null));
        assertThat(catalog.enabledSchools()).extracting(SchoolDTO::id).containsExactly("gdei", "demo");
    }

    @Test
    void disabledDemoAccountHidesBuiltinAndExplicitDemoEntries() {
        var disabled = new DemoAccount(environment, false, "", "");
        var providers = java.util.List.of(cas, new DemoAuthProvider(disabled, null, null));
        var catalog = new SchoolCatalog(new CampusProperties("gdei", null), disabled, providers);
        assertThat(catalog.enabledSchools()).extracting(SchoolDTO::id).containsExactly("gdei");
        var configured = new CampusProperties("gdei", java.util.Map.of(
                "gdei", new CampusProperties.School("GDEI", "gdei-cas", true, null),
                "demo", new CampusProperties.School("Demo", "demo", true, null)));
        assertThat(new SchoolCatalog(configured, disabled, providers).enabledSchools())
                .extracting(SchoolDTO::id).containsExactly("gdei");
    }

    @Test
    void configuredEntriesReplaceBuiltinsAndBindCapabilities() {
        school("gdei", "gdei-cas", true);
        school("west", "gdei-cas", false);
        environment.setProperty("campus.schools.gdei.capabilities[0]", "card");
        assertThat(start(cas).enabledSchools()).singleElement().satisfies(s -> {
            assertThat(s.isDefault()).isTrue();
            assertThat(s.capabilities()).containsExactly("card");
        });
    }

    @Test
    void experimentalDefaultsToFalseAndBindsOnlyBooleanValues() {
        school("gdei", "gdei-cas", true);
        assertThat(start(cas).enabledSchools()).extracting(SchoolDTO::experimental).containsExactly(false);
        environment.setProperty("campus.schools.gdei.experimental", "true");
        assertThat(start(cas).enabledSchools()).extracting(SchoolDTO::experimental).containsExactly(true);
        environment.setProperty("campus.schools.gdei.experimental", "unknown");
        assertThatThrownBy(() -> start(cas)).isInstanceOf(BeansException.class)
                .hasStackTraceContaining("campus.schools.gdei.experimental");
    }

    @ParameterizedTest
    @ValueSource(strings = {"x", "2west", "West", "west-2", "abcdefghi", "[bad_id]"})
    void rejectsInvalidIdEvenIfDisabled(String id) {
        school("gdei", "gdei-cas", true);
        school(id, "demo", false);
        fails("Invalid school id", cas);
    }

    @Test
    void unknownAuthEvenIfDisabled() {
        school("gdei", "gdei-cas", true);
        school("west", "unregistered", false);
        fails("Unknown school auth", cas);
    }

    @Test
    void cannotChangeDefault() {
        environment.setProperty("campus.default-school", "demo");
        fails("Default school must be gdei", cas);
    }

    @Test
    void cannotOmitOrDisableDefault() {
        school("west", "demo", false);
        fails("Missing enabled default school", cas);
        school("gdei", "gdei-cas", false);
        fails("Missing enabled default school", cas);
    }

    @Test
    void reservedSchoolsCannotSwitchAuth() {
        school("gdei", "demo", true);
        fails("Reserved school auth mismatch", cas);
        school("gdei", "gdei-cas", true);
        school("demo", "gdei-cas", false);
        fails("Reserved school auth mismatch", cas);
    }

    @Test
    void missingDuplicateWrongTypeAndUnboundProvidersFailStartup() {
        school("gdei", "gdei-cas", true);
        fails("Expected one matching auth provider");
        fails("Expected one matching auth provider", cas, new GdeiCasAuthProvider(null, null));
        school("west", "gdei-cas", true);
        fails("Expected one matching auth provider", cas);
        var other = mock(AuthProvider.class);
        when(other.authType()).thenReturn("synthetic");
        when(other.supports("west")).thenReturn(true);
        fails("Expected one matching auth provider", cas, other);
    }
}
