package cn.gdeiassistant.integration.zfsoft;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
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
    private final ZfsoftAdapterClient.School school =
            new ZfsoftAdapterClient.School("school.invalid", 8443, true, "captcha", "/login");
    private Request sent;
    private final ZfsoftAdapterClient client = new OkHttpZfsoftAdapterClient(BASE, TOKEN, request -> {
        sent = request;
        return call;
    });

    private void reply(int status, String body) throws Exception {
        when(call.execute()).thenAnswer(invocation -> new Response.Builder()
                .request(sent).protocol(Protocol.HTTP_1_1).code(status).message("test")
                .body(ResponseBody.create(body, MediaType.get("application/json"))).build());
    }

    @Test
    void dedicatedTransportNeverFollowsOrRetriesOrPersistsCookies() {
        var transport = new OkHttpZfsoftAdapterClient(BASE, TOKEN, 1234);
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
    void postsOnlySessionContractAndReturnsOnlyIdentity() throws Exception {
        reply(200, "{\"cookies\":\"private-cookie\",\"canonical_username\":\"Student01\"}");
        assertEquals("Student01", client.login(school, "Student01", PRIVATE));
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
                 "host":"school.invalid","port":8443,"ssl":true,"captcha_type":"captcha","login_url_path":"/login"}}
                """), json.readTree(buffer.readUtf8()));
        assertThat(sent.body().toString()).doesNotContain(PRIVATE);
        assertThat(new OkHttpZfsoftAdapterClient.Login(school, "Student01", PRIVATE).toString())
                .doesNotContain("Student01", PRIVATE);
        verify(call).execute();
    }

    @ParameterizedTest
    @CsvSource({"401,INVALID_CREDENTIALS,password", "401,UNAUTHORIZED,server", "401,SESSION_EXPIRED,server",
            "502,UPSTREAM_UNAVAILABLE,timeout", "502,UPSTREAM_CHANGED,server", "501,CAPTCHA_UNSUPPORTED,server",
            "403,SCHOOL_NOT_ALLOWED,server", "200,INVALID_CREDENTIALS,password", "500,UNKNOWN,server"})
    void mapsByCodeWithoutLeakingTheEnvelope(int status, String code, String expected) throws Exception {
        reply(status, "{\"error_code\":\"" + code + "\",\"message\":\"" + PRIVATE + TOKEN + " private-cookie\"}");
        var failure = assertThrows(Exception.class, () -> client.login(school, "Student01", PRIVATE));
        switch (expected) {
            case "password" -> assertInstanceOf(PasswordIncorrectException.class, failure);
            case "timeout" -> assertInstanceOf(NetWorkTimeoutException.class, failure);
            default -> assertEquals("userlogin.campusAuthUnavailable",
                    assertInstanceOf(ServerErrorException.class, failure).messageKey());
        }
        redacted(failure);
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
        assertNull(client.login(school, "1234", PRIVATE));
    }

    private static void redacted(Exception failure) {
        assertThat(failure).hasNoCause().hasStackTraceContaining(failure.getClass().getName());
        assertThat(failure.toString()).doesNotContain(TOKEN, PRIVATE, "private-cookie");
    }
}
