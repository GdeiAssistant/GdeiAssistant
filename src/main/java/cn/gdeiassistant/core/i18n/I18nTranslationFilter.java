package cn.gdeiassistant.core.i18n;

import cn.gdeiassistant.common.i18n.ApiLanguageResolver;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class I18nTranslationFilter implements Filter {

    private static final String KEEP_ORIGINAL = I18nTranslationFilter.class.getName() + ".keepOriginal";

    /** A text in the response and the way to put another one in its place. */
    private record Slot(String text, Consumer<JsonNode> replace) {}

    private final I18nTranslationService translationService;
    private final ObjectMapper objectMapper;

    public I18nTranslationFilter(I18nTranslationService translationService, ObjectMapper objectMapper) {
        this.translationService = translationService;
        this.objectMapper = objectMapper;
    }

    /**
     * Sends this response untranslated. Edit forms load the same detail response, so an author who
     * received a translation would save it over the original.
     */
    public static void keepOriginal(ServletRequest request) {
        request.setAttribute(KEEP_ORIGINAL, Boolean.TRUE);
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String targetLang = ApiLanguageResolver.normalizeLanguage(httpRequest.getHeader("Accept-Language"));
        List<String> fields = I18nFieldConfig.getFieldsForPath(httpRequest.getRequestURI());
        if ("zh-CN".equals(targetLang) || fields.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }

        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(httpResponse);
        chain.doFilter(request, responseWrapper);

        String contentType = responseWrapper.getContentType();
        byte[] body = responseWrapper.getContentAsByteArray();
        if (body.length == 0 || contentType == null || !contentType.contains("application/json")
                || request.getAttribute(KEEP_ORIGINAL) != null) {
            responseWrapper.copyBodyToResponse();
            return;
        }

        byte[] translated;
        try {
            translated = translate(body, fields, targetLang, httpResponse);
        } catch (Exception e) {
            responseWrapper.copyBodyToResponse();
            return;
        }
        httpResponse.setContentLength(translated.length);
        httpResponse.getOutputStream().write(translated);
    }

    private byte[] translate(byte[] body, List<String> fields, String targetLang, HttpServletResponse response) throws IOException {
        JsonNode root = objectMapper.readTree(body);
        List<Slot> slots = new ArrayList<>();
        for (String field : fields) {
            collect(root, field.split("\\."), 0, slots);
        }
        if (slots.isEmpty()) {
            return body;
        }
        Map<String, String> translations = translationService.lookup(
                slots.stream().map(Slot::text).distinct().toList(), targetLang);
        for (Slot slot : slots) {
            String translation = translations.get(slot.text());
            if (translation != null) {
                slot.replace().accept(new TextNode(translation));
            }
        }
        byte[] result = objectMapper.writeValueAsBytes(root);
        // Traditional Chinese only changes the script; its wording is still the author's.
        if (!translations.isEmpty() && TranslationText.LANGUAGE_NAMES.containsKey(targetLang)) {
            response.setHeader(ApiLanguageResolver.MACHINE_TRANSLATED_HEADER, "true");
        }
        return result;
    }

    private void collect(JsonNode node, String[] segments, int index, List<Slot> slots) {
        // Courses that the user typed in are personal notes and stay as written.
        if (!(node instanceof ObjectNode object) || object.path("isCustom").asBoolean()) {
            return;
        }
        boolean last = index == segments.length - 1;
        boolean isArray = segments[index].endsWith("[]");
        String name = isArray ? segments[index].substring(0, segments[index].length() - 2) : segments[index];
        JsonNode child = object.get(name);
        if (!isArray) {
            if (last) {
                addSlot(child, value -> object.set(name, value), slots);
            } else {
                collect(child, segments, index + 1, slots);
            }
        } else if (child instanceof ArrayNode array) {
            for (int i = 0; i < array.size(); i++) {
                int position = i;
                if (last) {
                    addSlot(array.get(i), value -> array.set(position, value), slots);
                } else {
                    collect(array.get(i), segments, index + 1, slots);
                }
            }
        }
    }

    private void addSlot(JsonNode value, Consumer<JsonNode> replace, List<Slot> slots) {
        if (value != null && value.isTextual() && !value.asText().isBlank()) {
            slots.add(new Slot(value.asText(), replace));
        }
    }
}
