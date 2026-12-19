package cn.gdeiassistant.common.ratelimit;

import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Stateful script substitute with a controllable server clock shared by independent limiters. */
public final class FakeRateLimitRedis {

    private final Map<String, Map<String, Long>> events = new HashMap<>();
    private long now;
    public boolean unavailable;

    @SuppressWarnings("unchecked")
    public final RedisTemplate<String, String> template = mock(RedisTemplate.class);

    public FakeRateLimitRedis() {
        when(template.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString(), anyString()))
                .thenAnswer(call -> {
                    if (unavailable) throw new RedisConnectionFailureException("offline");
                    List<String> keys = call.getArgument(1);
                    return apply(keys.get(0), Integer.parseInt(call.getArgument(2)), Long.parseLong(call.getArgument(3)),
                            call.getArgument(4), call.getArgument(5));
                });
        when(template.delete(anyString())).thenAnswer(call -> events.remove(call.getArgument(0)) != null);
    }

    public void advanceMillis(long millis) {
        now += millis;
    }

    public Set<String> keys() {
        return events.keySet();
    }

    private long apply(String key, int limit, long window, String mode, String member) {
        Map<String, Long> entries = events.computeIfAbsent(key, ignored -> new HashMap<>());
        entries.values().removeIf(expiry -> expiry <= now);
        if (entries.size() >= limit && !"RECORD".equals(mode)) {
            long next = entries.values().stream().sorted().skip(entries.size() - limit).findFirst().orElseThrow();
            return (next - now + 999) / 1000;
        }
        if (!"CHECK".equals(mode)) {
            entries.put(member, now + window);
        }
        return 0;
    }
}
