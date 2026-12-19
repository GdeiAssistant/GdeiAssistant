package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.spi.campus.CardProviderRegistry;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.core.demo.DemoCardProvider;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.integration.card.CardClient;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CardProviderRegistryTest {

    @Test
    void demoAndDefaultSchoolResolveToTheirOwnProviders() {
        var certificates = mock(UserCertificateService.class);
        when(certificates.isDemoAccount("demo-user")).thenReturn(true);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getBeanFactory().registerSingleton("userCertificateService", certificates);
            context.getBeanFactory().registerSingleton("httpClientUtils", mock(HttpClientUtils.class));
            context.getBeanFactory().registerSingleton("cardClient", mock(CardClient.class));
            context.register(DefaultSchoolResolver.class, CardProviderRegistry.class,
                    GdeiCardProvider.class, DemoCardProvider.class);
            context.refresh();

            var providers = context.getBean(CardProviderRegistry.class);
            assertThat(providers.forUser("demo-user")).isSameAs(context.getBean(DemoCardProvider.class));
            assertThat(providers.forUser("student")).isSameAs(context.getBean(GdeiCardProvider.class));
        }
    }

    @Test
    void unregisteredSchoolDoesNotFallBack() {
        var providers = new CardProviderRegistry(username -> "unknown-school", List.of(new DemoCardProvider()));
        assertThatThrownBy(() -> providers.forUser("student"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("unknown-school");
    }

    @Test
    void duplicateSchoolIsRejected() {
        assertThatThrownBy(() -> new CardProviderRegistry(username -> SchoolId.DEMO,
                List.of(new DemoCardProvider(), new DemoCardProvider())))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(SchoolId.DEMO);
    }
}
