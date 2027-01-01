package cn.gdeiassistant.core.i18n;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TranslationResponseTest {
    private final I18nTranslationService translations = mock(I18nTranslationService.class);
    private final ObjectMapper json = new ObjectMapper();
    private final I18nTranslationFilter filter = new I18nTranslationFilter(translations, json);
    private final TreeSet<String> sent = new TreeSet<>();

    @BeforeEach void setup() {
        when(translations.lookup(anyCollection(), anyString())).thenAnswer(call -> {
            Map<String, String> result = new HashMap<>();
            for (String text : (Collection<String>) call.getArgument(0)) {
                sent.add(text);
                if (!text.startsWith("缺")) result.put(text, "T(" + text + ")");
            }
            return result;
        });
    }
    private MockHttpServletResponse run(String path, String lang, String type, String body, boolean keepOriginal) throws Exception {
        var request = new MockHttpServletRequest("GET", path); if (lang != null) request.addHeader("Accept-Language", lang);
        var response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> {
            if (keepOriginal) I18nTranslationFilter.keepOriginal(req);
            res.setContentType(type); res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        };
        filter.doFilter(request, response, chain); return response;
    }
    private JsonNode data(String path, String data) throws Exception {
        var response = run(path, "en", "application/json", "{\"success\":true,\"data\":" + data + "}", false);
        if (!I18nFieldConfig.getFieldsForPath(path).isEmpty())
            assertEquals(response.getContentAsByteArray().length, response.getContentLength());
        return json.readTree(response.getContentAsByteArray()).get("data");
    }
    @Test void onlyAllowedFieldsAreReplacedAndMissingTranslationsKeepTheOriginal() throws Exception {
        assertEquals(json.readTree("{\"title\":\"T(标题)\",\"content\":\"缺正文\",\"id\":\"编号\",\"type\":1}"),
                data("/api/information/news/1", "{\"title\":\"标题\",\"content\":\"缺正文\",\"id\":\"编号\",\"type\":1}"));
        assertEquals(json.readTree("{\"festival\":{\"name\":\"T(节日)\",\"description\":[\"T(一)\",\"\",123]},\"notice\":null,\"notices\":[{\"title\":\"T(通知)\"},null]}"),
                data("/api/information/overview", "{\"festival\":{\"name\":\"节日\",\"description\":[\"一\",\"\",123]},\"notice\":null,\"notices\":[{\"title\":\"通知\"},null]}"));
        verify(translations, times(2)).lookup(anyCollection(), eq("en"));
    }
    @Test void detailsListsAndCommentsOfCommunityPostsAreCovered() throws Exception {
        String item = "{\"name\":\"台灯\",\"description\":\"九成新\",\"location\":\"北门\",\"displayName\":\"小明\"}";
        String expected = "{\"name\":\"T(台灯)\",\"description\":\"T(九成新)\",\"location\":\"北门\",\"displayName\":\"小明\"}";
        for (String module : new String[]{"marketplace", "lostandfound"}) {
            assertEquals(json.readTree("{\"item\":" + expected + "}"), data("/api/" + module + "/item/7", "{\"item\":" + item + "}"));
        }
        assertEquals(json.readTree("[" + expected + "]"), data("/api/marketplace/item/start/0", "[" + item + "]"));
        assertEquals("T(好看)", data("/api/photograph/3/comment", "[{\"comment\":\"好看\"}]").get(0).get("comment").asText());
        assertEquals("T(加油)", data("/api/secret/3", "{\"secretCommentList\":[{\"comment\":\"加油\"}]}")
                .get("secretCommentList").get(0).get("comment").asText());
        assertEquals("小红", data("/api/express/3", "{\"content\":\"你好\",\"name\":\"小红\"}").get("name").asText());
    }
    @Test void personalEntriesAndCardStatesAreNeverSent() throws Exception {
        data("/api/schedule", "{\"scheduleList\":[{\"scheduleName\":\"高等数学\",\"scheduleTeacher\":\"张三\"},{\"scheduleName\":\"和家人吃饭\",\"isCustom\":true}]}");
        data("/api/card/query", "{\"cardInfo\":{\"name\":\"张三\",\"cardLostState\":\"挂失\"},\"cardList\":[{\"merchantName\":\"食堂\"}]}");
        data("/api/data/electricfees", "{\"name\":\"张三\",\"buildingNumber\":\"一栋\"}");
        data("/api/marketplace/profile", "{\"doing\":[{\"name\":\"台灯\"}]}");
        data("/api/social/conversations/1/messages", "{\"items\":[{\"content\":\"私信\"}]}");
        assertEquals(new TreeSet<>(java.util.List.of("高等数学", "食堂")), sent);
    }
    @Test void unsupportedRequestsAuthorsAndFailuresGetTheOriginalBytes() throws Exception {
        String body = "{\"data\":{ \"item\":{\"name\":\"台灯\"},\"content\":\"正文\"}}";
        for (String[] sample : new String[][]{
                {"/api/topic/1","zh-CN","application/json",body},
                {"/api/topic/1",null,"application/json",body},
                {"/api/auth/login","en","application/json",body},
                {"/api/topic/1","en","text/plain","unchanged"},
                {"/api/topic/1","en","application/json",""},
                {"/api/topic/1","en","application/json","malformed-json"}}) {
            assertArrayEquals(sample[3].getBytes(StandardCharsets.UTF_8), run(sample[0],sample[1],sample[2],sample[3],false).getContentAsByteArray());
        }
        assertEquals(body, run("/api/marketplace/item/1","en","application/json",body,true).getContentAsString(StandardCharsets.UTF_8));
        verifyNoInteractions(translations);
        when(translations.lookup(anyCollection(), anyString())).thenThrow(new IllegalStateException("synthetic"));
        assertEquals(body, run("/api/topic/1","en","application/json",body,false).getContentAsString(StandardCharsets.UTF_8));
    }
    @Test void onlyResponsesWithMachineTranslatedTextAreMarked() throws Exception {
        String header = cn.gdeiassistant.common.i18n.ApiLanguageResolver.MACHINE_TRANSLATED_HEADER;
        String body = "{\"data\":{\"topic\":\"话题\",\"content\":\"缺正文\"}}";
        for (String lang : new String[]{"en", "ja", "ko"})
            assertEquals("true", run("/api/topic/1", lang, "application/json", body, false).getHeader(header));
        for (String lang : new String[]{"zh-CN", "zh-HK", "zh-TW"})
            assertNull(run("/api/topic/1", lang, "application/json", body, false).getHeader(header));
        assertNull(run("/api/topic/1", "en", "application/json", body, true).getHeader(header));
        assertNull(run("/api/topic/1", "en", "application/json", "{\"data\":{\"content\":\"缺正文\"}}", false).getHeader(header));
    }
}
