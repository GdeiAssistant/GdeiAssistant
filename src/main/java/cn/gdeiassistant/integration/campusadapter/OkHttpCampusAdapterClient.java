package cn.gdeiassistant.integration.campusadapter;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.module.SimpleModule;
import okhttp3.Call;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSink;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

public final class OkHttpCampusAdapterClient implements CampusAdapterClient {

    // Only contract codes may enter logs, even if an upstream echoes credentials in error_code.
    private static final Set<String> ERROR_CODES = Set.of("RATE_LIMITED", "UNAUTHORIZED", "INVALID_REQUEST", "SCHOOL_NOT_ALLOWED",
            "INVALID_CREDENTIALS", "SESSION_EXPIRED", "CAPTCHA_UNSUPPORTED", "UPSTREAM_UNAVAILABLE", "UPSTREAM_CHANGED");
    private static final ObjectMapper JSON = new ObjectMapper()
            .registerModule(new SimpleModule()
                    .addDeserializer(Double.class, optionalNumber(Double::valueOf))
                    .addDeserializer(Integer.class, optionalNumber(Integer::valueOf)))
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final Logger logger;
    private final AdapterKind kind;
    private final Call.Factory calls;
    private final HttpUrl endpoint;
    private final String token;

    private static <T extends Number> JsonDeserializer<T> optionalNumber(Function<String, T> parse) {
        return new JsonDeserializer<>() {
            @Override
            public T deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                String text = parser.getValueAsString();
                if (text == null) {
                    parser.skipChildren();
                    return null;
                }
                text = text.trim();
                if (!text.matches("[0-9eE+.-]+")) return null;
                try {
                    return parse.apply(text);
                } catch (NumberFormatException invalid) {
                    return null;
                }
            }
        };
    }

    public OkHttpCampusAdapterClient(String baseUrl, String token, int timeoutMs) {
        this(AdapterKind.ZFSOFT, baseUrl, token, timeoutMs);
    }

    public OkHttpCampusAdapterClient(AdapterKind kind, String baseUrl, String token, int timeoutMs) {
        this(kind, baseUrl, token, new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .cookieJar(CookieJar.NO_COOKIES).callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build());
    }

    OkHttpCampusAdapterClient(String baseUrl, String token, Call.Factory calls) {
        this(AdapterKind.ZFSOFT, baseUrl, token, calls);
    }

    OkHttpCampusAdapterClient(AdapterKind kind, String baseUrl, String token, Call.Factory calls) {
        this.kind = kind;
        // The logger category is part of the deployed log format.
        this.logger = kind == AdapterKind.ZFSOFT
                ? LoggerFactory.getLogger("cn.gdeiassistant.integration.zfsoft.OkHttpZfsoftAdapterClient")
                : LoggerFactory.getLogger(OkHttpCampusAdapterClient.class);
        this.endpoint = HttpUrl.get(baseUrl).newBuilder().addPathSegment("v1").build();
        this.token = token;
        this.calls = calls;
    }

    private interface Payload {
        School school();
    }

    record Login(School school, String username, String password) implements Payload {
        @Override public String toString() { return "Login[redacted]"; }
    }

    record Query(School school, String cookies, int year, int term) implements Payload {
        @Override public String toString() { return "Query[redacted]"; }
    }

    @Override
    public Session login(School school, String username, String password)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        JsonNode result = post("session", new Login(school, username, password));
        JsonNode cohort = result.path("cohort_year");
        return new Session(result.path("canonical_username").textValue(), result.path("cookies").textValue(),
                cohort.isIntegralNumber() && cohort.canConvertToInt() ? cohort.intValue() : null);
    }

    @Override
    public List<GradeRow> grades(School school, String cookies, int year, int term)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        return read("grades", "grades", new Query(school, cookies, year, term), GradeRow.class);
    }

    @Override
    public List<Course> schedule(School school, String cookies, int year, int term)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        return read("schedule", "courses", new Query(school, cookies, year, term), Course.class);
    }

    private <T> List<T> read(String path, String field, Query query, Class<T> type)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        JsonNode result = post(path, query);
        if (result.path("year").asInt() != query.year() || result.path("term").asInt() != query.term()
                || !result.path(field).isArray()) {
            logFailure(query, path, ServerErrorException.class.getSimpleName());
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
        try {
            return JSON.convertValue(result.get(field), JSON.getTypeFactory().constructCollectionType(List.class, type));
        } catch (RuntimeException invalid) {
            logFailure(query, path, invalid.getClass().getSimpleName());
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
    }

    private void logFailure(Payload input, String path, String error) {
        logger.warn(kind.label + "适配器调用失败 schoolId={} operation={} error={}", input.school().id(), path, error);
    }

    private Response send(String path, Payload input) throws IOException {
        byte[] payload = JSON.writeValueAsBytes(input);
        // Also prevent HTTP follow-ups that would replay a POST (e.g. 503 with Retry-After: 0).
        RequestBody body = new RequestBody() {
            @Override public boolean isOneShot() { return true; }
            @Override public MediaType contentType() { return MediaType.get("application/json"); }
            @Override public long contentLength() { return payload.length; }
            @Override public void writeTo(BufferedSink sink) throws IOException { sink.write(payload); }
        };
        Request request = new Request.Builder().url(endpoint.newBuilder().addPathSegment(path).build())
                .header("X-Adapter-Token", token).post(body).build();
        return calls.newCall(request).execute();
    }

    private record Probe(School school) implements Payload { }

    @Override
    public ProbeResult probe(School school) {
        try (Response response = send("probe", new Probe(school))) {
            if (response.code() == 401 || response.code() == 429) return ProbeResult.INFRASTRUCTURE;
            JsonNode body = JSON.readTree(response.body().bytes());
            if (body.has("error_code")) {
                return switch (body.path("error_code").asText()) {
                    case "SCHOOL_NOT_ALLOWED" -> ProbeResult.SCHOOL_NOT_ALLOWED;
                    case "UPSTREAM_UNAVAILABLE" -> ProbeResult.UPSTREAM_UNAVAILABLE;
                    default -> ProbeResult.INFRASTRUCTURE;
                };
            }
            JsonNode result = body.path("result");
            if (response.code() != 200 || !result.path("passed").isBoolean()) return ProbeResult.INFRASTRUCTURE;
            String reason = result.path("reason").asText();
            if (result.path("passed").booleanValue()) return "OK".equals(reason) ? ProbeResult.OK : ProbeResult.INFRASTRUCTURE;
            return switch (reason) {
                case "CAPTCHA", "NO_FORM", "HTTP_STATUS", "REDIRECT_LIMIT", "INVALID_PAGE" -> ProbeResult.valueOf(reason);
                default -> ProbeResult.INFRASTRUCTURE;
            };
        } catch (IOException | RuntimeException unavailable) {
            return ProbeResult.INFRASTRUCTURE;
        }
    }

    private JsonNode post(String path, Payload input)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        try (Response response = send(path, input)) {
            JsonNode result = JSON.readTree(response.body().bytes());
            if (!result.isObject() || result.has("error_code") || response.code() != 200) {
                String code = result.path("error_code").asText();
                logFailure(input, path, ERROR_CODES.contains(code) ? code : ServerErrorException.class.getSimpleName());
                if (input instanceof Login && response.code() != 401 && response.code() != 429) {
                    if ("UPSTREAM_CHANGED".equals(code)) throw new UpstreamChanged();
                    if ("UPSTREAM_UNAVAILABLE".equals(code)) throw new UpstreamUnavailable();
                }
                switch (code) {
                    case "SESSION_EXPIRED" -> throw new SessionExpired();
                    case "INVALID_CREDENTIALS" -> throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
                    case "UPSTREAM_UNAVAILABLE" -> throw NetWorkTimeoutException.ofKey("userlogin.campusAuthTimeout");
                    default -> throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
                }
            }
            return result;
        } catch (InterruptedIOException | SocketException | UnknownHostException unavailable) {
            logFailure(input, path, unavailable.getClass().getSimpleName());
            throw NetWorkTimeoutException.ofKey("userlogin.campusAuthTimeout");
        } catch (IOException | RuntimeException invalid) {
            logFailure(input, path, invalid.getClass().getSimpleName());
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
    }
}
