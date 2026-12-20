package cn.gdeiassistant.integration.campusadapter;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;
import okio.Buffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OkHttpQiangzhiAdapterClientTest {
    private final Call call = mock(Call.class);
    private Request sent;
    private final CampusAdapterClient client = new OkHttpCampusAdapterClient(AdapterKind.QIANGZHI,
            "https://adapter.invalid", "q".repeat(32), request -> {
                sent = request;
                return call;
            });

    private void reply(int code, String json) throws Exception {
        when(call.execute()).thenAnswer(invocation -> new Response.Builder()
                .request(sent).protocol(Protocol.HTTP_1_1).code(code).message("test")
                .body(ResponseBody.create(json, MediaType.get("application/json"))).build());
    }

    @ParameterizedTest
    @ValueSource(strings = {"encoded", "sess"})
    void allRequestsCarryOnlyTheConfiguredSchoolAndOperationFields(String variant) throws Exception {
        var school = new CampusAdapterClient.School("north", "north.invalid", 8443, true, "captcha", "/login", "/edu", variant);
        for (String path : new String[]{"session", "grades", "schedule"}) {
            reply(200, """
                    {"canonical_username":"Student01","cookies":"opaque","cohort_year":2024,
                     "year":2025,"term":2,"grades":[],"courses":[]}
                    """);
            switch (path) {
                case "session" -> assertEquals(new CampusAdapterClient.Session("Student01", "opaque", 2024),
                        client.login(school, "Student01", "synthetic"));
                case "grades" -> assertTrue(client.grades(school, "opaque", 2025, 2).isEmpty());
                case "schedule" -> assertTrue(client.schedule(school, "opaque", 2025, 2).isEmpty());
            }
            assertEquals("https://adapter.invalid/v1/" + path, sent.url().toString());
            assertEquals("q".repeat(32), sent.header("X-Adapter-Token"));
            assertNull(sent.header("Cookie"));
            assertTrue(sent.body().isOneShot());
            var buffer = new Buffer();
            sent.body().writeTo(buffer);
            var json = new ObjectMapper();
            var expected = json.createObjectNode();
            expected.set("school", json.readTree("""
                    {"host":"north.invalid","port":8443,"ssl":true,"captcha_type":"captcha",
                     "login_url_path":"/login","path_prefix":"/edu","login_variant":"%s"}
                    """.formatted(variant)));
            if (path.equals("session")) expected.put("username", "Student01").put("password", "synthetic");
            else expected.put("cookies", "opaque").put("year", 2025).put("term", 2);
            assertEquals(expected, json.readTree(buffer.readUtf8()));
        }
    }

    @Test
    void failedCallsKeepContractErrorsAndLogOnlySafeDiagnostics() throws Exception {
        var school = new CampusAdapterClient.School("north", "north.invalid", 443, true, null, null, null, "sess");
        var logger = (Logger) LoggerFactory.getLogger(OkHttpCampusAdapterClient.class);
        var logs = new ListAppender<ILoggingEvent>();
        logs.start();
        logger.addAppender(logs);
        try {
            reply(401, "{\"error_code\":\"INVALID_CREDENTIALS\",\"message\":\"synthetic\"}");
            assertThrows(PasswordIncorrectException.class, () -> client.login(school, "Student01", "synthetic"));
            reply(401, "{\"error_code\":\"SESSION_EXPIRED\"}");
            assertThrows(CampusAdapterClient.SessionExpired.class, () -> client.grades(school, "opaque", 2025, 2));
            reply(502, "{\"error_code\":\"UPSTREAM_UNAVAILABLE\"}");
            assertThrows(NetWorkTimeoutException.class, () -> client.schedule(school, "opaque", 2025, 2));
            reply(500, "{\"error_code\":\"private-cookie\"}");
            var error = assertThrows(ServerErrorException.class, () -> client.login(school, "Student01", "synthetic"));
            assertEquals("userlogin.campusAuthUnavailable", error.messageKey());
            assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
                    "强智适配器调用失败 schoolId=north operation=session error=INVALID_CREDENTIALS",
                    "强智适配器调用失败 schoolId=north operation=grades error=SESSION_EXPIRED",
                    "强智适配器调用失败 schoolId=north operation=schedule error=UPSTREAM_UNAVAILABLE",
                    "强智适配器调用失败 schoolId=north operation=session error=ServerErrorException");
            assertThat(logs.list).allMatch(event -> event.getThrowableProxy() == null);
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }
}
