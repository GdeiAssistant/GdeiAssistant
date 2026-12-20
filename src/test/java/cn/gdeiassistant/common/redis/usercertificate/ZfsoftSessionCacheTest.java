package cn.gdeiassistant.common.redis.usercertificate;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.filter.JwtSessionIdFilter;
import cn.gdeiassistant.common.interceptor.ApiAuthInterceptor;
import cn.gdeiassistant.common.pojo.encryption.AESEncryptConfig;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.campus.AdapterAcademicProvider;
import cn.gdeiassistant.core.campuscredential.mapper.CampusCredentialConsentMapper;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.core.close.mapper.CloseMapper;
import cn.gdeiassistant.core.deletion.mapper.DeletionCleanupMapper;
import cn.gdeiassistant.core.deletion.service.DeletionCleanupWorker;
import cn.gdeiassistant.core.privacy.mapper.PrivacyMapper;
import cn.gdeiassistant.core.user.mapper.UserMapper;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.service.CampusProperties;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.AdapterSchool;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.AdapterAuthProvider;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import com.auth0.jwt.interfaces.Claim;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

import static cn.gdeiassistant.common.redis.usercertificate.UserCertificateDaoImpl.*;
import static cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ZfsoftSessionCacheTest {
    private static final String OWNER = "west:Student01";
    private static final AdapterSchool WEST = new AdapterSchool("west.invalid", 443, true, null, null, null);
    private static final CampusProperties CAMPUS = campus(WEST);
    private static final String BINDING = CAMPUS.bindingFor("west");
    private static final List<String> KEYS = List.of(loginKey("s"), userIndexKey(OWNER), key("s"));
    private final AtomicLong nowMs = new AtomicLong();
    private final Map<String, String> state = new ConcurrentHashMap<>();
    private final CampusAdapterClient client = mock(CampusAdapterClient.class);
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final AdapterSessionCache cache = new AdapterSessionCache(redis);
    private final StringEncryptUtils encryption = new StringEncryptUtils();

    @BeforeEach
    void setup() {
        AESEncryptConfig config = new AESEncryptConfig();
        config.setPrivateKey("synthetic-key");
        encryption.setEncryptConfig(config);
        when(redis.opsForValue()).thenReturn(values);
    }

    @AfterEach
    void clear() {
        encryption.setEncryptConfig(null);
    }

    @Test
    void ciphertextBoundToSessionPrincipalAndOriginWithAtomicTtlAndIndex() throws Exception {
        assertTrue(encryption.isActive());
        var encrypted = ArgumentCaptor.forClass(String.class);
        when(redis.execute(eq(SAVE), eq(KEYS), eq(OWNER), eq(BINDING), anyString(), eq("600000"))).thenReturn(1L);
        var entry = cache.save("s", OWNER, BINDING, "private-cookie", 2024);
        verify(redis).execute(eq(SAVE), eq(KEYS), eq(OWNER), eq(BINDING), encrypted.capture(), eq("600000"));
        assertThat(entry.toString()).doesNotContain("private-cookie", OWNER);
        assertThat(encrypted.getValue()).startsWith("v1:").doesNotContain("private-cookie", OWNER, BINDING);
        assertThat(SAVE.getScriptAsString()).contains("cert.username ~= ARGV[1] or cert.schoolBinding ~= ARGV[2]",
                "math.min(redis.call('PTTL', KEYS[1]), tonumber(ARGV[4]))", "'SET', KEYS[3], ARGV[3], 'PX', ttl",
                "'SADD', KEYS[2], KEYS[3]");
        when(values.get(key("s"))).thenReturn(encrypted.getValue());
        assertEquals(entry, cache.get("s", OWNER, BINDING));
        assertNull(cache.get("s", "west:Student02", BINDING));
        assertNull(cache.get("s", "east:Student01", BINDING));
        assertNull(cache.get("s", OWNER, "https://other.invalid:443"));
        when(values.get(key("other"))).thenReturn(encrypted.getValue());
        assertNotEquals(key("s"), key("other"));
        assertNull(cache.get("other", OWNER, BINDING));
        when(values.get(key("s"))).thenReturn("private-cookie");
        var error = assertThrows(ServerErrorException.class, () -> cache.get("s", OWNER, BINDING));
        assertThat(error).hasNoCause();
        assertThat(error.toString()).doesNotContain("private-cookie");
    }

    @Test
    void failClosedIfRevokedDuringRefreshOrEncryptionInactive() {
        assertThrows(ServerErrorException.class, () -> cache.save("s", OWNER, BINDING, "opaque", null));
        verify(redis).execute(eq(SAVE), anyList(), eq(OWNER), eq(BINDING), anyString(), eq("600000"));
        encryption.setEncryptConfig(null);
        assertFalse(encryption.isActive());
        assertThrows(ServerErrorException.class, () -> cache.save("s", OWNER, BINDING, "opaque", null));
        verifyNoMoreInteractions(redis);
    }

    private static CampusProperties campus(AdapterSchool school) {
        return new CampusProperties("gdei", Map.of("west",
                new CampusProperties.School("West", "zfsoft", true, List.of("academic"), school)),
                new CampusProperties.Adapters(new CampusProperties.Adapter("https://adapter.invalid", "x".repeat(32), 20000)));
    }

    private UserCertificateService certificates(CampusProperties campus) {
        var dao = new UserCertificateDaoImpl(new ObjectMapper(), redis, campus);
        return new UserCertificateService(null, null, dao, null, null, null);
    }

    private AdapterAuthProvider login(UserCertificateService sessions) throws Exception {
        var expiresMs = new AtomicLong(Long.MAX_VALUE);
        when(values.get(anyString())).thenAnswer(call -> {
            String requested = call.getArgument(0);
            return key("s").equals(requested) && nowMs.get() >= expiresMs.get() ? null : state.get(requested);
        });
        doAnswer(call -> state.put(loginKey("s"), call.getArgument(1)))
                .when(values).set(eq(loginKey("s")), anyString(), eq(Duration.ofHours(1)));
        when(redis.execute(eq(SAVE), eq(KEYS), eq(OWNER), eq(BINDING), anyString(), anyString())).thenAnswer(call -> {
            expiresMs.set(nowMs.get() + Long.parseLong(call.getArgument(5)));
            state.put(key("s"), call.getArgument(4));
            return 1L;
        });
        when(redis.execute(DELETE_KEY_AND_UNINDEX_SCRIPT, KEYS)).thenAnswer(call -> {
            state.remove(loginKey("s"));
            state.remove(key("s"));
            return 1L;
        });
        var auth = new AdapterAuthProvider(CAMPUS, client, mock(UserDataService.class), sessions, cache, encryption);
        when(client.login(any(), eq("Student01"), eq("synthetic")))
                .thenReturn(new CampusAdapterClient.Session("Student01", "old", 2024));
        auth.authenticate("s", OWNER, "Student01", "synthetic", false);
        assertThat(state.get(loginKey("s"))).contains(BINDING).doesNotContain("synthetic", WEST.host());
        assertEquals(OWNER, sessions.getUserLoginCertificate("s").getUsername());
        assertEquals("old", cache.get("s", OWNER, BINDING).cookies());
        clearInvocations(client);
        return auth;
    }

    @Test
    void absentPrefixKeepsExistingLoginBinding() {
        String original = """
                {"host":"west.invalid","port":443,"ssl":true,"captchaType":null,"loginUrlPath":null}""";
        assertEquals("zfsoft:" + StringEncryptUtils.sha256HexString(original), BINDING);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void changedOriginExpiresApplicationSessionBeforeAnyAdapterCall(boolean cookiePresent) throws Exception {
        login(certificates(CAMPUS));
        if (!cookiePresent) state.remove(key("s"));
        var changed = campus(new AdapterSchool("other.invalid", 443, true, null, null, null));
        var sessions = spy(certificates(changed));
        doReturn(true).when(sessions).isAccountActive(OWNER);
        var auth = new AdapterAuthProvider(changed, client, mock(UserDataService.class), sessions, cache, encryption);
        var request = new MockHttpServletRequest("GET", "/api/schedule");
        var response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer synthetic");
        var jwt = mock(JwtUtil.class);
        var claim = mock(Claim.class);
        when(claim.asString()).thenReturn("s");
        when(jwt.verifyAndParse("synthetic")).thenReturn(Map.of("sessionId", claim));
        new JwtSessionIdFilter(jwt, sessions).doFilter(request, response, (req, res) -> {
            try {
                if (new ApiAuthInterceptor(List.of()).preHandle(request, response, this)) {
                    auth.read("s", "west", (adapter, school, entry) -> adapter.schedule(school, entry.cookies(), 2025, 1));
                }
            } catch (Exception failure) {
                fail(failure);
            }
        });
        assertEquals(401, response.getStatus());
        assertThat(response.getContentAsString()).contains("AUTH_REQUIRED");
        assertThat(state).isEmpty();
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "auth", "scheme", "port", "path", "prefix", "captcha"})
    void allConnectionFieldsAreRequiredEvenAfterCookieExpiry(String change) throws Exception {
        login(certificates(CAMPUS));
        state.remove(key("s"));
        if (change.equals("missing") || change.equals("auth")) {
            var login = new ObjectMapper().readTree(state.get(loginKey("s")));
            var payload = (com.fasterxml.jackson.databind.node.ObjectNode) login;
            if (change.equals("missing")) payload.remove("schoolBinding");
            else payload.put("schoolBinding", BINDING.replace("zfsoft:", "different:"));
            state.put(loginKey("s"), payload.toString());
        }
        var current = campus(new AdapterSchool(WEST.host(), change.equals("port") ? 8443 : 443,
                !change.equals("scheme"), change.equals("captcha") ? "captcha" : null, change.equals("path") ? "/login" : null,
                change.equals("prefix") ? "/jwglxt" : null));
        assertNull(certificates(current).getUserLoginCertificate("s"));
        assertThat(state).isEmpty();
        verifyNoInteractions(client);
    }

    @Test
    void missingBindingAtRefreshLockAcquisitionPreventsPasswordReuse() throws Exception {
        var auth = login(certificates(CAMPUS));
        state.remove(key("s"));
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenAnswer(call -> {
            var login = new ObjectMapper().readValue(state.get(loginKey("s")), Map.class);
            login.remove("schoolBinding");
            state.put(loginKey("s"), new ObjectMapper().writeValueAsString(login));
            return true;
        });
        assertThrows(cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException.class,
                () -> auth.read("s", "west", (adapter, school, entry) -> adapter.schedule(school, entry.cookies(), 2025, 1)));
        assertThat(state).isEmpty();
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(strings = {"logout", "withdraw", "delete", "account"})
    void cleanupRemovesBoundCertificateAndIndexedAdapterState(String path) throws Exception {
        var sessions = certificates(CAMPUS);
        login(sessions);
        verify(redis).execute(INDEX_CREDENTIAL_SCRIPT, List.of(userIndexKey(OWNER)), loginKey("s"), "3600");
        sessions.updateUserLoginExpiration("s");
        verify(redis).expire(loginKey("s"), Duration.ofHours(1));
        assertEquals(OWNER, sessions.getUserLoginCertificate("s").getUsername());
        when(redis.execute(DELETE_CREDENTIALS_BY_USERNAME_SCRIPT, List.of(userIndexKey(OWNER)),
                "0", SESSION_KEY_PREFIX, LOGIN_KEY_PREFIX, COOKIE_KEY_PREFIX)).thenAnswer(call -> {
            state.keySet().removeIf(k -> k.startsWith(LOGIN_KEY_PREFIX));
            return 2L;
        });
        var consent = new CampusCredentialService(mock(HttpClientUtils.class), mock(CampusCredentialConsentMapper.class),
                mock(PrivacyMapper.class), mock(UserMapper.class), sessions);
        switch (path) {
            case "logout" -> sessions.clearUserLoginAndSession("s");
            case "withdraw" -> consent.revokeConsent("s");
            case "delete" -> consent.deleteSavedCredential("s");
            case "account" -> {
                var tasks = mock(DeletionCleanupMapper.class);
                var task = new DeletionCleanupMapper.CleanupTask();
                task.setUsername(OWNER);
                when(tasks.claim("task")).thenReturn(1);
                when(tasks.find("task")).thenReturn(task);
                var tx = mock(PlatformTransactionManager.class);
                when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
                new DeletionCleanupWorker(tasks, mock(UserMapper.class), tx, sessions, mock(CloseMapper.class), List.of())
                        .runOne("task");
                verify(tasks).complete("task");
            }
        }
        assertThat(state).isEmpty();
        assertNull(sessions.getUserLoginCertificate("s"));
        if (path.equals("logout")) verify(redis).execute(DELETE_KEY_AND_UNINDEX_SCRIPT, KEYS);
        else verify(redis).execute(DELETE_CREDENTIALS_BY_USERNAME_SCRIPT, List.of(userIndexKey(OWNER)),
                "0", SESSION_KEY_PREFIX, LOGIN_KEY_PREFIX, COOKIE_KEY_PREFIX);
        assertThat(DELETE_KEY_AND_UNINDEX_SCRIPT.getScriptAsString())
                .contains("'DEL', KEYS[3]", "'SREM', KEYS[2], KEYS[3]");
        assertThat(DELETE_CREDENTIALS_BY_USERNAME_SCRIPT.getScriptAsString())
                .contains("string.sub(k, 1, #ARGV[3]) == ARGV[3]", "'DEL', unpack(toDelete", "'SREM', KEYS[1]");
    }

    @Test
    void slowSecondTermSharesFailedRefreshAfterOneCallTimeout() throws Exception {
        var auth = login(certificates(CAMPUS));
        var provider = new AdapterAcademicProvider("west", auth,
                Clock.fixed(Instant.parse("2026-01-15T00:00:00Z"), ZoneOffset.UTC));
        when(values.setIfAbsent(eq("refresh:" + key("s")), anyString(), any(Duration.class))).thenReturn(true);
        when(client.login(any(), anyString(), anyString())).thenThrow(new PasswordIncorrectException());

        var started = new CountDownLatch(1);
        var failed = new CountDownLatch(1);
        // Both queries start at t=0. The fast year fails at 3s while the slow year takes 18s per term.
        when(client.grades(any(), eq("old"), eq(2025), eq(1))).thenReturn(List.of());
        when(client.grades(any(), eq("old"), eq(2024), eq(1))).thenAnswer(call -> {
            started.countDown();
            assertTrue(failed.await(10, TimeUnit.SECONDS));
            nowMs.set(18_000);
            return List.of();
        });
        when(client.grades(any(), eq("old"), anyInt(), eq(2))).thenAnswer(call -> {
            nowMs.set(call.<Integer>getArgument(2) == 2024 ? 36_000 : 3_000);
            throw new CampusAdapterClient.SessionExpired();
        });

        var pool = Executors.newSingleThreadExecutor();
        try {
            var slow = pool.submit(() -> provider.fetchGrades("s", 0));
            assertTrue(started.await(10, TimeUnit.SECONDS));
            var fast = assertThrows(PasswordIncorrectException.class, () -> provider.fetchGrades("s", 1));
            failed.countDown();
            var error = assertThrows(ExecutionException.class, () -> slow.get(10, TimeUnit.SECONDS));
            assertEquals(fast.getClass(), error.getCause().getClass());
            assertEquals(36_000, nowMs.get());
            verify(client, times(1)).login(any(), anyString(), anyString());
        } finally {
            pool.shutdownNow();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"success", "timeout", "credentials", "server"})
    void concurrentExpiredQueriesShareOneLoginAndItsOutcome(String result) throws Exception {
        var auth = login(certificates(CAMPUS));
        int readers = 6;
        var contenders = new CountDownLatch(readers);
        String lock = "refresh:" + key("s");
        when(values.setIfAbsent(eq(lock), anyString(), eq(Duration.ofSeconds(25)))).thenAnswer(call -> {
            boolean won = state.putIfAbsent(lock, call.getArgument(1)) == null;
            contenders.countDown();
            return won;
        });
        when(redis.execute(any(org.springframework.data.redis.core.script.RedisScript.class),
                eq(List.of(lock)), anyString())).thenAnswer(call -> state.remove(lock, call.getArgument(2)) ? 1L : 0L);
        when(client.schedule(any(), eq("old"), anyInt(), anyInt())).thenThrow(new CampusAdapterClient.SessionExpired());
        when(client.login(any(), eq("Student01"), eq("synthetic"))).thenAnswer(call -> {
            assertTrue(contenders.await(10, TimeUnit.SECONDS));
            return switch (result) {
                case "timeout" -> throw new NetWorkTimeoutException();
                case "credentials" -> throw new PasswordIncorrectException();
                case "server" -> throw new ServerErrorException();
                default -> new CampusAdapterClient.Session("Student01", "fresh", 2024);
            };
        });
        Callable<String> query = () -> {
            try {
                return auth.read("s", "west", (adapter, school, entry) -> {
                    adapter.schedule(school, entry.cookies(), 2025, 1);
                    return entry.cookies();
                });
            } catch (NetWorkTimeoutException error) {
                return "timeout";
            } catch (PasswordIncorrectException error) {
                return "credentials";
            } catch (ServerErrorException error) {
                return "server";
            }
        };
        var pool = Executors.newFixedThreadPool(readers);
        try {
            var results = new ArrayList<Future<String>>();
            for (int i = 0; i < readers; i++) results.add(pool.submit(query));
            String expected = result.equals("success") ? "fresh" : result;
            for (var future : results) assertEquals(expected, future.get(15, TimeUnit.SECONDS));
            assertEquals(expected, query.call());
            verify(client, times(readers)).schedule(any(), eq("old"), anyInt(), anyInt());
            verify(client, times(1)).login(any(), eq("Student01"), eq("synthetic"));
            assertFalse(state.containsKey(lock));
            if (result.equals("success")) {
                verify(client, times(readers + 1)).schedule(any(), eq("fresh"), anyInt(), anyInt());
            } else {
                assertEquals(result, state.get(key("s")));
                verify(redis).execute(SAVE, KEYS, OWNER, BINDING, result, "70000");
                cache.save("s", OWNER, BINDING, "fresh", 2024);
                assertEquals("fresh", cache.get("s", OWNER, BINDING).cookies());
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
