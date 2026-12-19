package cn.gdeiassistant.integration.zfsoft;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.Call;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSink;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeUnit;

public final class OkHttpZfsoftAdapterClient implements ZfsoftAdapterClient {

    private static final ObjectMapper JSON = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final Call.Factory calls;
    private final HttpUrl endpoint;
    private final String token;

    public OkHttpZfsoftAdapterClient(String baseUrl, String token, int timeoutMs) {
        this(baseUrl, token, new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .cookieJar(CookieJar.NO_COOKIES).callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build());
    }

    OkHttpZfsoftAdapterClient(String baseUrl, String token, Call.Factory calls) {
        this.endpoint = HttpUrl.get(baseUrl).newBuilder().addPathSegments("v1/session").build();
        this.token = token;
        this.calls = calls;
    }

    record Login(School school, String username, String password) {
        @Override public String toString() { return "Login[redacted]"; }
    }

    @Override
    public String login(School school, String username, String password)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        try {
            byte[] payload = JSON.writeValueAsBytes(new Login(school, username, password));
            // Also prevent HTTP follow-ups that would replay a POST (e.g. 503 with Retry-After: 0).
            RequestBody body = new RequestBody() {
                @Override public boolean isOneShot() { return true; }
                @Override public MediaType contentType() { return MediaType.get("application/json"); }
                @Override public long contentLength() { return payload.length; }
                @Override public void writeTo(BufferedSink sink) throws IOException { sink.write(payload); }
            };
            Request request = new Request.Builder().url(endpoint).header("X-Adapter-Token", token).post(body).build();
            try (Response response = calls.newCall(request).execute()) {
                JsonNode result = JSON.readTree(response.body().bytes());
                if (!result.isObject() || result.has("error_code") || response.code() != 200) {
                    switch (result.path("error_code").asText()) {
                        case "INVALID_CREDENTIALS" -> throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
                        case "UPSTREAM_UNAVAILABLE" -> throw NetWorkTimeoutException.ofKey("userlogin.campusAuthTimeout");
                        default -> throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
                    }
                }
                return result.path("canonical_username").textValue();
            }
        } catch (InterruptedIOException | SocketException | UnknownHostException unavailable) {
            throw NetWorkTimeoutException.ofKey("userlogin.campusAuthTimeout");
        } catch (IOException | RuntimeException invalid) {
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
    }
}
