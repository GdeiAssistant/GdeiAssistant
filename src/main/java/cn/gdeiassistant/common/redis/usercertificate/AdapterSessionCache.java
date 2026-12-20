package cn.gdeiassistant.common.redis.usercertificate;

import cn.gdeiassistant.common.config.CampusAdapterConfigured;
import cn.gdeiassistant.common.exception.KeyedBusinessException;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static cn.gdeiassistant.common.redis.usercertificate.UserCertificateDaoImpl.*;

@Component
@Conditional(CampusAdapterConfigured.class)
public class AdapterSessionCache {
    // One adapter slot per login, retaining the original key for logout and rolling upgrades.
    // The login prefix includes these keys in the existing per-user revocation script.
    static String key(String sessionId) {
        return LOGIN_KEY_PREFIX + "zfsoft:" + StringEncryptUtils.sha256HexString(sessionId);
    }

    public record Entry(String key, String principal, String binding, String cookies, Integer cohortYear, String version) {
        @Override public String toString() { return "Entry[redacted]"; }
    }

    static final DefaultRedisScript<Long> SAVE = new DefaultRedisScript<>("""
            local login = redis.call('GET', KEYS[1])
            if not login then return 0 end
            local cert = cjson.decode(login)
            if cert.username ~= ARGV[1] or cert.schoolBinding ~= ARGV[2] then return 0 end
            local ttl = math.min(redis.call('PTTL', KEYS[1]), tonumber(ARGV[4]))
            if ttl <= 0 then return 0 end
            redis.call('SADD', KEYS[2], KEYS[3])
            if redis.call('PTTL', KEYS[2]) < ttl then redis.call('PEXPIRE', KEYS[2], ttl) end
            redis.call('SET', KEYS[3], ARGV[3], 'PX', ttl)
            return 1
            """, Long.class);
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);

    private final RedisTemplate<String, String> redis;
    private final ObjectMapper json = new ObjectMapper();

    public AdapterSessionCache(@Qualifier("redisTemplate") RedisTemplate<String, String> redis) {
        this.redis = redis;
    }

    public Entry get(String id, String principal, String binding)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        String value = redis.opsForValue().get(key(id));
        if (value == null) return null;
        switch (value) {
            case "timeout" -> throw NetWorkTimeoutException.ofKey("userlogin.campusAuthTimeout");
            case "credentials" -> throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
            case "server" -> throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
        try {
            Entry entry = json.readValue(StringEncryptUtils.decryptString(value), Entry.class);
            return key(id).equals(entry.key()) && principal.equals(entry.principal()) && binding.equals(entry.binding())
                    ? entry : null;
        } catch (Exception invalid) {
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
    }

    public Entry save(String id, String principal, String binding, String cookies, Integer cohort) throws ServerErrorException {
        Entry entry = new Entry(key(id), principal, binding, cookies, cohort, UUID.randomUUID().toString());
        try {
            String payload = json.writeValueAsString(entry);
            String encrypted = StringEncryptUtils.encryptString(payload);
            if (!payload.equals(encrypted) && store(id, principal, binding, encrypted, 600000)) return entry;
        } catch (Exception invalid) {
            // Never retain serialization exceptions containing session material.
        }
        throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
    }

    public void failed(String id, String principal, String binding, KeyedBusinessException error, long ttlMs) {
        String marker = error instanceof NetWorkTimeoutException ? "timeout"
                : error instanceof PasswordIncorrectException ? "credentials" : "server";
        store(id, principal, binding, marker, ttlMs);
    }

    private boolean store(String id, String principal, String binding, String value, long ttlMs) {
        return Long.valueOf(1).equals(redis.execute(SAVE, List.of(loginKey(id), userIndexKey(principal), key(id)),
                principal, binding, value, Long.toString(ttlMs)));
    }

    public boolean tryRefresh(String id, String owner, long lockMs) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent("refresh:" + key(id), owner,
                Duration.ofMillis(lockMs)));
    }

    public void release(String id, String owner) {
        redis.execute(RELEASE, List.of("refresh:" + key(id)), owner);
    }
}
