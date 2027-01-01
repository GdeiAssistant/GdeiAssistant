package cn.gdeiassistant.core.i18n;

import cn.gdeiassistant.core.capability.ai.AiProperties;
import cn.gdeiassistant.core.capability.ai.AiRequest;
import cn.gdeiassistant.core.capability.ai.AiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class I18nTranslationServiceTest {
    private final Map<String, String> store = new HashMap<>();
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    private final RestTemplate http = mock(RestTemplate.class);
    private final AiService ai = mock(AiService.class);
    private final AiProperties settings = new AiProperties();
    private final List<String> prompts = new ArrayList<>();
    private final List<Runnable> queue = new ArrayList<>();
    private UnaryOperator<String> model = prompt -> "translated";

    @BeforeEach void setup() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        when(values.multiGet(any())).thenAnswer(call -> {
            List<String> found = new ArrayList<>();
            ((Collection<String>) call.getArgument(0)).forEach(key -> found.add(store.get(key)));
            return found;
        });
        doAnswer(call -> store.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        when(ai.generate(eq("translate"), any(AiRequest.class))).thenAnswer(call -> {
            String prompt = ((AiRequest) call.getArgument(1)).messages().get(0).text();
            prompts.add(prompt);
            return model.apply(prompt);
        });
    }

    private I18nTranslationService service(String deeplKey, Executor executor) {
        return new I18nTranslationService(new I18nConfig(deeplKey, "https://translation.example.invalid", 30, true),
                redis, executor, http, ai, settings);
    }

    private void runQueue() {
        List.copyOf(queue).forEach(Runnable::run);
        queue.clear();
    }

    @Test void theFirstLookupQueuesAndALaterOneReturnsTheCachedTranslation() {
        var service = service("", queue::add);
        assertTrue(service.lookup(List.of("高等数学"), "en").isEmpty());
        assertTrue(service.lookup(List.of(" 高等数学 "), "en").isEmpty());
        assertEquals(1, queue.size(), "the same text is requested once while it is queued");
        model = prompt -> "Advanced Mathematics";
        runQueue();

        assertEquals(Map.of("高等数学", "Advanced Mathematics"), service.lookup(List.of("高等数学"), "en"));
        assertEquals(" Advanced Mathematics ", service.lookup(List.of(" 高等数学 "), "en").get(" 高等数学 "));
        assertTrue(queue.isEmpty());
        assertEquals(1, prompts.size());
        assertTrue(prompts.get(0).contains("英语") && prompts.get(0).endsWith("\n\n高等数学"));
        verify(values).set(matches("i18n:en:[0-9a-f]{64}"), eq("Advanced Mathematics"), eq(30L), eq(TimeUnit.DAYS));
    }

    @Test void shortTextsShareOneRequestAndAMisnumberedAnswerFallsBackToSingleRequests() {
        var service = service("", Runnable::run);
        model = prompt -> "[1] Library\n[2] Clinic\n";
        service.lookup(List.of("图书馆", "医务室"), "en");
        assertEquals(1, prompts.size());
        assertEquals(Map.of("图书馆", "Library", "医务室", "Clinic"), service.lookup(List.of("图书馆", "医务室"), "en"));

        prompts.clear();
        model = prompt -> prompt.contains("[1]") ? "[2] Clinic\n[1] Library" : prompt.endsWith("图书馆") ? "図書館" : "保健室";
        service.lookup(List.of("图书馆", "医务室"), "ja");
        assertEquals(3, prompts.size());
        assertEquals(Map.of("图书馆", "図書館", "医务室", "保健室"), service.lookup(List.of("图书馆", "医务室"), "ja"));
    }

    @Test void failuresAreRememberedBrieflyInsteadOfBeingRepeatedOnEveryView() {
        var service = service("", Runnable::run);
        model = prompt -> "高等数学";
        service.lookup(List.of("高等数学"), "en");
        assertTrue(service.lookup(List.of("高等数学"), "en").isEmpty());
        assertEquals(1, prompts.size());
        verify(values).set(anyString(), eq(""), eq(15L), eq(TimeUnit.MINUTES));
    }

    @Test void longTextsAreTranslatedInPiecesAndShownOnlyWhenComplete() {
        String first = "甲".repeat(700) + "\n", second = "乙".repeat(700);
        var service = service("", queue::add);
        service.lookup(List.of(first + second), "en");
        assertEquals(2, queue.size());
        model = prompt -> prompt.contains("甲") ? "First" : "Second";
        queue.remove(0).run();
        assertTrue(service.lookup(List.of(first + second), "en").isEmpty());
        runQueue();
        assertEquals("First\nSecond", service.lookup(List.of(first + second), "en").get(first + second));
    }

    @Test void nothingIsSentWithoutChineseTextACacheOrASupportedLanguage() {
        var service = service("", Runnable::run);
        assertTrue(service.lookup(List.of("iPhone 15", "020-12345678"), "en").isEmpty());
        assertTrue(service.lookup(List.of("高等数学"), "fr").isEmpty());
        when(redis.opsForValue()).thenThrow(new IllegalStateException("synthetic cache outage"));
        assertTrue(service.lookup(List.of("高等数学"), "en").isEmpty());
        assertTrue(new I18nTranslationService(new I18nConfig("", "", 30, true), null, Runnable::run, ai, settings)
                .lookup(List.of("高等数学"), "en").isEmpty());
        verifyNoInteractions(ai, http);
    }

    @Test void traditionalChineseIsConvertedLocally() {
        var service = service("synthetic-key", Runnable::run);
        for (String language : List.of("zh-HK", "zh-TW")) {
            assertEquals(Map.of("后台", "後臺"), service.lookup(List.of("后台", "OK"), language));
        }
        verifyNoInteractions(ai, http, redis);
    }

    @Test void rejectedWorkCanBeSubmittedAgain() {
        var attempts = new ArrayList<Runnable>();
        var service = service("", task -> { attempts.add(task); throw new RejectedExecutionException(); });
        assertDoesNotThrow(() -> service.lookup(List.of("高等数学"), "en"));
        assertDoesNotThrow(() -> service.lookup(List.of("高等数学"), "en"));
        assertEquals(2, attempts.size());
    }

    @Test void newAnnouncementsArePreparedForEveryProviderLanguage() {
        var service = service("", queue::add);
        service.prepare(java.util.Arrays.asList("系统通知", null));
        assertEquals(3, queue.size());
    }

    @Test void deepLIsNeverCalledInMainlandModeAndComesFirstWhereAllowed() {
        when(http.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("translations", List.of(Map.of("text", "Library")))));
        service("synthetic-key", Runnable::run).lookup(List.of("图书馆"), "en");
        verifyNoInteractions(http);
        assertEquals(1, prompts.size());

        store.clear();
        settings.setRegionRestrictionEnabled(false);
        var service = service("synthetic-key", Runnable::run);
        service.lookup(List.of("图书馆"), "en");
        assertEquals("Library", service.lookup(List.of("图书馆"), "en").get("图书馆"));
        assertEquals(1, prompts.size());
    }
}
