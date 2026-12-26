package cn.gdeiassistant.integration.campusadapter;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.ProbeResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;
import okio.Buffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.ProtocolException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.zip.ZipException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OkHttpZfsoftAdapterClientTest {
    private static final String BASE = "https://adapter.invalid/internal/";
    private static final String TOKEN = "x".repeat(32);
    private static final String PRIVATE = "private-password";
    private final Call call = mock(Call.class);
    private final CampusAdapterClient.School school =
            new CampusAdapterClient.School("west", "school.invalid", 8443, true, "captcha", "/login", "/jwglxt");
    private Request sent;
    private final CampusAdapterClient client = new OkHttpCampusAdapterClient(BASE, TOKEN, request -> {
        sent = request;
        return call;
    });

    private void reply(int status, String body) throws Exception {
        when(call.execute()).thenAnswer(invocation -> new Response.Builder()
                .request(sent).protocol(Protocol.HTTP_1_1).code(status).message("test")
                .body(ResponseBody.create(body, MediaType.get("application/json"))).build());
    }

    @Test
    void anonymousProbeOnlyPostsTheSchoolAndUsesTheSameTransport() throws Exception {
        reply(200, """
                {"result":{"passed":true,"reason":"OK"}}
                """);
        assertEquals(ProbeResult.OK, client.probe(school));
        assertEquals(BASE + "v1/probe", sent.url().toString());
        assertEquals("POST", sent.method());
        assertEquals(TOKEN, sent.header("X-Adapter-Token"));
        assertNull(sent.header("Cookie"));
        assertTrue(sent.body().isOneShot());
        var buffer = new Buffer();
        sent.body().writeTo(buffer);
        var json = new ObjectMapper();
        assertEquals(json.valueToTree(java.util.Map.of("school", school)), json.readTree(buffer.readUtf8()));
        verify(call).execute();
    }

    @Test
    void probeAcceptsOnlyFixedReasonsWithConsistentStatus() throws Exception {
        for (String reason : List.of("CAPTCHA", "NO_FORM", "HTTP_STATUS", "REDIRECT_LIMIT", "INVALID_PAGE")) {
            reply(200, """
                    {"result":{"passed":false,"reason":"%s"}}
                    """.formatted(reason));
            assertEquals(ProbeResult.valueOf(reason), client.probe(school));
        }
        for (String body : List.of("invalid", "{}", "{\"result\":{\"passed\":false,\"reason\":\"OK\"}}",
                "{\"result\":{\"passed\":true,\"reason\":\"CAPTCHA\"}}",
                "{\"result\":{\"passed\":\"false\",\"reason\":\"NO_FORM\"}}",
                "{\"result\":{\"passed\":false,\"reason\":\"private-cookie\"}}")) {
            reply(200, body);
            assertEquals(ProbeResult.INFRASTRUCTURE, client.probe(school));
        }
        reply(503, "{\"result\":{\"passed\":true,\"reason\":\"OK\"}}");
        assertEquals(ProbeResult.INFRASTRUCTURE, client.probe(school));
        doThrow(new ConnectException(PRIVATE)).when(call).execute();
        assertEquals(ProbeResult.INFRASTRUCTURE, client.probe(school));
    }

    @ParameterizedTest
    @CsvSource({"403,SCHOOL_NOT_ALLOWED,SCHOOL_NOT_ALLOWED,false", "502,UPSTREAM_UNAVAILABLE,UPSTREAM_UNAVAILABLE,false",
            "502,UPSTREAM_CHANGED,INFRASTRUCTURE,true", "401,UPSTREAM_CHANGED,INFRASTRUCTURE,false",
            "429,UPSTREAM_UNAVAILABLE,INFRASTRUCTURE,false", "429,RATE_LIMITED,INFRASTRUCTURE,false",
            "501,CAPTCHA_UNSUPPORTED,INFRASTRUCTURE,false", "401,INVALID_CREDENTIALS,INFRASTRUCTURE,false",
            "401,UNAUTHORIZED,INFRASTRUCTURE,false", "503,UNKNOWN,INFRASTRUCTURE,false"})
    void classifiesOnlyExplicitSchoolFailures(int status, String code, ProbeResult expected, boolean counts) throws Exception {
        reply(status, "{\"error_code\":\"" + code + "\"}");
        assertEquals(expected, client.probe(school));
        var failure = assertThrows(Exception.class, () -> client.login(school, "Student01", PRIVATE));
        assertEquals(counts, failure instanceof CampusAdapterClient.UpstreamChanged);
        redacted(failure);
    }

    @Test
    void dedicatedTransportNeverFollowsOrRetriesOrPersistsCookies() {
        var transport = new OkHttpCampusAdapterClient(BASE, TOKEN, 1234);
        var http = (OkHttpClient) ReflectionTestUtils.getField(transport, "calls");
        assertFalse(http.followRedirects());
        assertFalse(http.followSslRedirects());
        assertFalse(http.retryOnConnectionFailure());
        assertSame(CookieJar.NO_COOKIES, http.cookieJar());
        assertEquals(1234, http.callTimeoutMillis());
        assertTrue(http.interceptors().isEmpty());
        assertTrue(http.networkInterceptors().isEmpty());
    }

    @Test
    void omitsUnsetPathPrefix() throws Exception {
        var original = new CampusAdapterClient.School("west", "school.invalid", 443, true, null, null, null);
        assertEquals("{\"host\":\"school.invalid\",\"port\":443,\"ssl\":true}", new ObjectMapper().writeValueAsString(original));
    }

    @Test
    void postsSessionContractAndRedactsSecrets() throws Exception {
        reply(200, "{\"cookies\":\"private-cookie\",\"canonical_username\":\"Student01\"}");
        var session = client.login(school, "Student01", PRIVATE);
        assertEquals(new CampusAdapterClient.Session("Student01", "private-cookie", null), session);
        assertThat(session.toString()).doesNotContain("Student01", "private-cookie");
        assertEquals(BASE + "v1/session", sent.url().toString());
        assertEquals("POST", sent.method());
        assertEquals(TOKEN, sent.header("X-Adapter-Token"));
        assertNull(sent.header("Cookie"));
        assertTrue(sent.body().isOneShot());
        var buffer = new Buffer();
        sent.body().writeTo(buffer);
        var json = new ObjectMapper();
        assertEquals(json.readTree("""
                {"username":"Student01","password":"private-password","school":{
                 "host":"school.invalid","port":8443,"ssl":true,"captcha_type":"captcha","login_url_path":"/login",
                 "path_prefix":"/jwglxt"}}
                """), json.readTree(buffer.readUtf8()));
        assertThat(sent.body().toString()).doesNotContain(PRIVATE);
        assertThat(new OkHttpCampusAdapterClient.Login(school, "Student01", PRIVATE).toString())
                .doesNotContain("Student01", PRIVATE);
        verify(call).execute();
    }

    @ParameterizedTest
    @CsvSource({"401,INVALID_CREDENTIALS,password", "401,UNAUTHORIZED,server", "401,SESSION_EXPIRED,expired",
            "502,UPSTREAM_UNAVAILABLE,timeout", "502,UPSTREAM_CHANGED,server", "501,CAPTCHA_UNSUPPORTED,server",
            "403,SCHOOL_NOT_ALLOWED,server", "200,INVALID_CREDENTIALS,password", "500,UNKNOWN,server"})
    void mapsByCodeWithoutLeakingTheEnvelope(int status, String code, String expected) throws Exception {
        reply(status, "{\"error_code\":\"" + code + "\",\"message\":\"" + PRIVATE + TOKEN + " private-cookie\"}");
        var failure = assertThrows(Exception.class, () -> client.login(school, "Student01", PRIVATE));
        switch (expected) {
            case "expired" -> assertInstanceOf(CampusAdapterClient.SessionExpired.class, failure);
            case "password" -> assertInstanceOf(PasswordIncorrectException.class, failure);
            case "timeout" -> assertInstanceOf(NetWorkTimeoutException.class, failure);
            default -> assertEquals("userlogin.campusAuthUnavailable",
                    assertInstanceOf(ServerErrorException.class, failure).messageKey());
        }
        redacted(failure);
    }

    @Test
    void logsOneSafeDiagnosticPerFailedCall() throws Exception {
        var logger = (Logger) org.slf4j.LoggerFactory.getLogger("cn.gdeiassistant.integration.zfsoft.OkHttpZfsoftAdapterClient");
        var logs = new ListAppender<ILoggingEvent>();
        logs.start();
        logger.addAppender(logs);
        try {
            reply(501, "{\"error_code\":\"CAPTCHA_UNSUPPORTED\",\"message\":\"" + PRIVATE + TOKEN + "\"}");
            assertThrows(ServerErrorException.class, () -> client.login(school, "Student01", PRIVATE));
            reply(500, "{\"error_code\":\"private-cookie\"}");
            assertThrows(ServerErrorException.class, () -> client.grades(school, "private-cookie", 2025, 2));
            doThrow(new SocketTimeoutException(PRIVATE)).when(call).execute();
            assertThrows(NetWorkTimeoutException.class, () -> client.schedule(school, "private-cookie", 2025, 2));

            assertThat(logs.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
                    "正方适配器调用失败 schoolId=west operation=session error=CAPTCHA_UNSUPPORTED",
                    "正方适配器调用失败 schoolId=west operation=grades error=ServerErrorException",
                    "正方适配器调用失败 schoolId=west operation=schedule error=SocketTimeoutException");
            assertThat(logs.list).allSatisfy(event -> {
                assertNull(event.getThrowableProxy());
                assertThat(event.getFormattedMessage()).doesNotContain("Student01", PRIVATE, TOKEN, "private-cookie");
            });
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }

    @Test
    void malformedBodyAndTransportFailuresDropUnderlyingException() throws Exception {
        reply(200, "{private-cookie " + PRIVATE);
        redacted(assertThrows(ServerErrorException.class, () -> client.login(school, "Student01", PRIVATE)));
        for (IOException error : List.of(new SocketTimeoutException(PRIVATE), new ConnectException(TOKEN),
                new InterruptedIOException(PRIVATE), new UnknownHostException(TOKEN), new SocketException(PRIVATE))) {
            doThrow(error).when(call).execute();
            redacted(assertThrows(NetWorkTimeoutException.class, () -> client.login(school, "Student01", PRIVATE)));
        }
    }

    @Test
    void protocolCompressionAndOtherIoErrorsAreServerErrors() throws Exception {
        for (IOException error : List.of(new ProtocolException(PRIVATE), new ZipException("private-cookie"),
                new IOException(TOKEN))) {
            doThrow(error).when(call).execute();
            var failure = assertThrows(ServerErrorException.class, () -> client.login(school, "Student01", PRIVATE));
            assertEquals("userlogin.campusAuthUnavailable", failure.messageKey());
            redacted(failure);
        }
    }

    @Test
    void doesNotCoerceNumbersIntoCanonicalNames() throws Exception {
        reply(200, "{\"canonical_username\":1234}");
        assertNull(client.login(school, "1234", PRIVATE).canonicalUsername());
    }

    @Test
    void academicRequestsUseOnlyServerSchoolPeriodAndCookie() throws Exception {
        reply(200, """
                {"canonical_username":"Student01","cookies":"private-cookie","cohort_year":2024}
                """);
        assertEquals(2024, client.login(school, "Student01", PRIVATE).cohortYear());
        reply(200, """
                {"year":2025,"term":2,"grades":[{"course_id":"1","course_name":"Example",
                 "grade_point":3.7,"credit":2.5,"term":2,"score":"88","course_type":"Optional"}]}
                """);
        assertEquals(new CampusAdapterClient.GradeRow("1", "Example", 2.5, "88", 3.7, "Optional", 2),
                client.grades(school, "private-cookie", 2025, 2).get(0));
        checkRead("grades");
        reply(200, """
                {"year":2025,"term":2,"courses":[{"name":"Example","weekday":3,"start_section":1,
                 "section_count":2,"weeks":[1,3]}]}
                """);
        assertEquals(new CampusAdapterClient.Course("Example", null, null, 3, 1, 2, List.of(1, 3)),
                client.schedule(school, "private-cookie", 2025, 2).get(0));
        checkRead("schedule");
        reply(401, """
                {"error_code":"SESSION_EXPIRED","message":"private-cookie"}
                """);
        redacted(assertThrows(CampusAdapterClient.SessionExpired.class,
                () -> client.grades(school, "private-cookie", 2025, 2)));
        reply(200, """
                {"year":2025,"term":2,"courses":[{"weeks":"private-cookie"}]}
                """);
        redacted(assertThrows(ServerErrorException.class,
                () -> client.schedule(school, "private-cookie", 2025, 2)));
    }

    private void checkRead(String path) throws IOException {
        assertEquals(BASE + "v1/" + path, sent.url().toString());
        assertEquals(TOKEN, sent.header("X-Adapter-Token"));
        assertTrue(sent.body().isOneShot());
        assertNull(sent.header("Cookie"));
        var buffer = new Buffer();
        sent.body().writeTo(buffer);
        var json = new ObjectMapper();
        assertEquals(json.readTree("""
                {"year":2025,"term":2,"cookies":"private-cookie","school":{
                 "host":"school.invalid","port":8443,"ssl":true,"captcha_type":"captcha","login_url_path":"/login",
                 "path_prefix":"/jwglxt"}}
                """), json.readTree(buffer.readUtf8()));
        assertThat(new OkHttpCampusAdapterClient.Query(school, "private-cookie", 2025, 2).toString())
                .doesNotContain("private-cookie");
    }

    private static void redacted(Exception failure) {
        assertThat(failure).hasNoCause().hasStackTraceContaining(failure.getClass().getName());
        assertThat(failure.toString()).doesNotContain(TOKEN, PRIVATE, "private-cookie");
    }
}
