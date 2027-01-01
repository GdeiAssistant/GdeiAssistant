package cn.gdeiassistant.core.i18n;

import cn.gdeiassistant.core.capability.ai.AiProperties;
import cn.gdeiassistant.core.capability.ai.AiRequest;
import cn.gdeiassistant.core.capability.ai.AiService;
import com.github.houbb.opencc4j.util.ZhConverterUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.*;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Machine translation of Chinese response text. Callers never wait for a provider: a lookup returns
 * what the cache holds and queues the rest, which then appears on a later request.
 */
public class I18nTranslationService {

    private static final Logger log = LoggerFactory.getLogger(I18nTranslationService.class);

    /** Cached in place of a translation after a failure, so that page views do not repeat the call. */
    private static final String FAILED = "";
    private static final int FAILURE_TTL_MINUTES = 15;

    private static final Map<String, String> DEEPL_LANG_MAP = Map.of("en", "EN", "ja", "JA", "ko", "KO");

    private final I18nConfig config;
    private RestTemplate restTemplate = cn.gdeiassistant.common.tools.springutils.OutboundHttpClients.create(3000, 6000);
    @Autowired(required=false)
    public void configureHttp(cn.gdeiassistant.common.config.application.OutboundIntegrationProperties settings) {
        restTemplate = cn.gdeiassistant.common.tools.springutils.OutboundHttpClients.create(settings.getConnectTimeoutMs(), settings.getReadTimeoutMs());
    }

    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    private final RedisTemplate<String, String> redisTemplate;

    private final Executor i18nExecutor;

    private final AiService aiService;

    private final AiProperties aiProperties;

    public I18nTranslationService(I18nConfig config,
                                  RedisTemplate<String, String> redisTemplate,
                                  Executor i18nExecutor,
                                  AiService aiService,
                                  AiProperties aiProperties) {
        this.config = config;
        this.redisTemplate = redisTemplate;
        this.i18nExecutor = i18nExecutor;
        this.aiService = aiService;
        this.aiProperties = aiProperties;
    }

    /** Test factory: allow RestTemplate override without field reflection. */
    I18nTranslationService(I18nConfig config,
                           RedisTemplate<String, String> redisTemplate,
                           Executor i18nExecutor,
                           RestTemplate restTemplate,
                           AiService aiService,
                           AiProperties aiProperties) {
        this(config, redisTemplate, i18nExecutor, aiService, aiProperties);
        this.restTemplate = restTemplate;
    }

    /**
     * Returns the available translations by source text. A text without an entry stays as it is:
     * it has no Chinese, or its translation is queued, failed recently or cannot be cached.
     * Traditional Chinese is converted locally and never sent to a provider.
     */
    public Map<String, String> lookup(Collection<String> texts, String targetLang) {
        Map<String, String> result = new HashMap<>();
        if ("zh-HK".equals(targetLang) || "zh-TW".equals(targetLang)) {
            for (String text : texts) {
                if (TranslationText.hasChinese(text)) {
                    result.put(text, ZhConverterUtil.toTraditional(text));
                }
            }
            return result;
        }
        if (!TranslationText.LANGUAGE_NAMES.containsKey(targetLang)) {
            return result;
        }

        Map<String, List<String>> segmentsByText = new LinkedHashMap<>();
        Set<String> wanted = new LinkedHashSet<>();
        for (String text : texts) {
            if (!TranslationText.hasChinese(text) || text.length() > TranslationText.MAX_TEXT) {
                continue;
            }
            List<String> segments = TranslationText.segments(text);
            segmentsByText.put(text, segments);
            segments.stream().filter(TranslationText::hasChinese).map(String::strip).forEach(wanted::add);
        }
        if (wanted.isEmpty()) {
            return result;
        }
        Map<String, String> cached = readCache(List.copyOf(wanted), targetLang);
        if (cached == null) {
            return result;
        }
        segmentsByText.forEach((text, segments) -> {
            String translated = TranslationText.join(segments, cached, targetLang);
            if (translated != null) {
                result.put(text, translated);
            }
        });
        enqueue(wanted.stream().filter(segment -> !cached.containsKey(segment)).toList(), targetLang);
        return result;
    }

    /** Queues new official content for every language, so that its first reader already gets a translation. */
    public void prepare(Collection<String> texts) {
        List<String> present = texts.stream().filter(Objects::nonNull).toList();
        TranslationText.LANGUAGE_NAMES.keySet().forEach(language -> lookup(present, language));
    }

    /** Returns null when the cache is unavailable; translating without it would repeat every call. */
    private Map<String, String> readCache(List<String> segments, String targetLang) {
        if (redisTemplate == null) {
            return null;
        }
        try {
            List<String> values = redisTemplate.opsForValue().multiGet(
                    segments.stream().map(segment -> cacheKey(targetLang, segment)).toList());
            if (values == null || values.size() != segments.size()) {
                return null;
            }
            Map<String, String> cached = new HashMap<>();
            for (int i = 0; i < segments.size(); i++) {
                if (values.get(i) != null) {
                    cached.put(segments.get(i), values.get(i));
                }
            }
            return cached;
        } catch (Exception e) {
            log.warn("Redis lookup failed for i18n cache: {}", e.getMessage());
            return null;
        }
    }

    private void enqueue(List<String> missing, String targetLang) {
        if (i18nExecutor == null) {
            return;
        }
        List<String> claimed = missing.stream().filter(segment -> inFlight.add(cacheKey(targetLang, segment))).toList();
        for (List<String> batch : TranslationText.batches(claimed)) {
            try {
                i18nExecutor.execute(() -> translateAndStore(batch, targetLang));
            } catch (RejectedExecutionException e) {
                release(batch, targetLang);
                log.warn("i18n queue full; retaining original text");
            }
        }
    }

    private void translateAndStore(List<String> batch, String targetLang) {
        try {
            Map<String, String> translated = translate(batch, targetLang);
            batch.forEach(segment -> storeInCache(segment, targetLang, translated.get(segment)));
        } catch (RuntimeException e) {
            log.warn("i18n translation failed for lang={}: {}", targetLang, e.getMessage());
        } finally {
            release(batch, targetLang);
        }
    }

    private void release(List<String> batch, String targetLang) {
        batch.forEach(segment -> inFlight.remove(cacheKey(targetLang, segment)));
    }

    private Map<String, String> translate(List<String> batch, String targetLang) {
        Map<String, String> result = new HashMap<>();
        if (isDeepLPermitted()) {
            for (String segment : batch) {
                String translated = callDeepL(segment, targetLang);
                if (TranslationText.isPlausible(segment, translated, targetLang)) {
                    result.put(segment, translated.strip());
                }
            }
        }
        List<String> remaining = batch.stream().filter(segment -> !result.containsKey(segment)).toList();
        if (remaining.size() > 1) {
            String answer = callAi(TranslationText.batchPrompt(remaining, targetLang), targetLang);
            result.putAll(TranslationText.parseBatch(remaining, answer, targetLang));
            remaining = remaining.stream().filter(segment -> !result.containsKey(segment)).toList();
            if (answer == null) {
                return result;
            }
        }
        for (String segment : remaining) {
            String translated = callAi(TranslationText.prompt(segment, targetLang), targetLang);
            if (TranslationText.isPlausible(segment, translated, targetLang)) {
                result.put(segment, translated.strip());
            }
        }
        return result;
    }

    private boolean isDeepLPermitted() {
        if (config.getDeeplApiKey() == null || config.getDeeplApiKey().isBlank()) {
            return false;
        }
        return aiProperties == null || !aiProperties.isRegionRestrictionEnabled()
                || aiProperties.getRegion() != AiProperties.Region.MAINLAND;
    }

    private String callAi(String prompt, String targetLang) {
        if (!config.isAiFallbackEnabled() || aiService == null) {
            return null;
        }
        try {
            return aiService.generate("translate", new AiRequest(
                    List.of(AiRequest.Message.text(AiRequest.Role.USER, prompt)), 4096));
        } catch (Exception e) {
            log.warn("AI translation failed for lang={}: {}", targetLang, e.getMessage());
            return null;
        }
    }

    private String callDeepL(String text, String targetLang) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set("Authorization", "DeepL-Auth-Key " + config.getDeeplApiKey());

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("text", text);
        body.add("target_lang", DEEPL_LANG_MAP.get(targetLang));

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        int maxRetries = 3;
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            if (Thread.currentThread().isInterrupted()) return null;
            try {
                ResponseEntity<Map> response = restTemplate.exchange(
                        config.getDeeplApiUrl(), HttpMethod.POST, request, Map.class);

                if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                    List<Map<String, String>> translations = (List<Map<String, String>>) response.getBody().get("translations");
                    if (translations != null && !translations.isEmpty()) {
                        return translations.get(0).get("text");
                    }
                }
                return null;
            } catch (Exception e) {
                if (attempt < maxRetries - 1) {
                    try { Thread.sleep((long) Math.pow(2, attempt) * 1000); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return null; }
                } else {
                    log.warn("DeepL API call failed after {} retries: {}", maxRetries, e.getMessage());
                }
            }
        }
        return null;
    }

    private void storeInCache(String segment, String targetLang, String translated) {
        String key = cacheKey(targetLang, segment);
        try {
            if (translated == null) {
                redisTemplate.opsForValue().set(key, FAILED, FAILURE_TTL_MINUTES, TimeUnit.MINUTES);
            } else {
                redisTemplate.opsForValue().set(key, translated, config.getCacheTtlDays(), TimeUnit.DAYS);
            }
        } catch (Exception e) {
            log.warn("Redis store failed for i18n cache: {}", e.getMessage());
        }
    }

    private static String cacheKey(String lang, String text) {
        return "i18n:" + lang + ":" + sha256(Normalizer.normalize(text.strip(), Normalizer.Form.NFC));
    }

    private static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
