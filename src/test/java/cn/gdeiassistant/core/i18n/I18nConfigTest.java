package cn.gdeiassistant.core.i18n;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class I18nConfigTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(I18nConfig.class).withBean(ObjectMapper.class);

    @Test void translationIsOffByDefault() {
        runner.withInitializer(new ConfigDataApplicationContextInitializer()).run(context -> {
            assertNull(context.getStartupFailure());
            assertTrue(context.getBeansOfType(I18nTranslationService.class).isEmpty());
        });
    }

    @Test void oneSwitchTurnsOnTheFilterAndTheAiTranslation() {
        runner.withInitializer(new ConfigDataApplicationContextInitializer())
                .withSystemProperties("I18N_ENABLED=true").run(context -> {
                    assertNull(context.getStartupFailure());
                    assertTrue(context.containsBean("i18nFilter"));
                    assertEquals(1, context.getBeansOfType(I18nTranslationService.class).size());
                    assertTrue(context.getBean(I18nConfig.class).isAiFallbackEnabled());
                    assertEquals(30, context.getBean(I18nConfig.class).getCacheTtlDays());
                });
    }
}
