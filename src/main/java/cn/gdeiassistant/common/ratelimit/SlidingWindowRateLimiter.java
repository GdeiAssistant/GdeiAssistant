package cn.gdeiassistant.common.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SlidingWindowRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(SlidingWindowRateLimiter.class);

    // Scores are expiry times on the Redis clock. Only the newest N events can affect admission.
    private static final DefaultRedisScript<Long> WINDOW = new DefaultRedisScript<>("""
            local key, limit, window, mode = KEYS[1], tonumber(ARGV[1]), tonumber(ARGV[2]), ARGV[3]
            local t = redis.call('TIME')
            local now = t[1] * 1000 + math.floor(t[2] / 1000)
            redis.call('ZREMRANGEBYSCORE', key, '-inf', now)
            if redis.call('ZCARD', key) >= limit then
                if mode ~= 'RECORD' then
                    local first = redis.call('ZRANGE', key, -limit, -limit, 'WITHSCORES')
                    return math.ceil((tonumber(first[2]) - now) / 1000)
                end
                redis.call('ZREMRANGEBYRANK', key, 0, -limit)
            end
            if mode ~= 'CHECK' then
                redis.call('ZADD', key, now + window, ARGV[4])
                redis.call('PEXPIRE', key, window)
            end
            return 0
            """, Long.class);

    private enum Mode { ACQUIRE, CHECK, RECORD }

    private final RedisTemplate<String, String> redis;
    private final ConcurrentHashMap<String, Deque<Long>> local = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(RedisTemplate<String, String> redis) {
        this.redis = redis;
    }

    /** Atomically consume a slot if available. Return zero on admission, otherwise seconds to wait. */
    public long tryAcquire(String key, int limit, int windowSeconds) {
        return apply(key, limit, windowSeconds, Mode.ACQUIRE);
    }

    public long retryAfterSeconds(String key, int limit) {
        return apply(key, limit, 0, Mode.CHECK);
    }

    /** Record a completed event even if other concurrent completions have since filled the window. */
    public void record(String key, int limit, int windowSeconds) {
        apply(key, limit, windowSeconds, Mode.RECORD);
    }

    public void clear(String key) {
        local.remove(key);
        try {
            redis.delete(key);
        } catch (RuntimeException e) {
            log.warn("Could not clear Redis rate limit, remaining entries will expire");
        }
    }

    private long apply(String key, int limit, int windowSeconds, Mode mode) {
        long windowMillis = windowSeconds * 1000L;
        try {
            Long retry = redis.execute(WINDOW, List.of(key), String.valueOf(limit), String.valueOf(windowMillis),
                    mode.name(), mode == Mode.CHECK ? "" : UUID.randomUUID().toString());
            if (retry != null) {
                return retry;
            }
        } catch (RuntimeException e) {
            log.debug("Redis rate limit unavailable, using local window");
        }
        return applyLocally(key, limit, windowMillis, mode);
    }

    private long applyLocally(String key, int limit, long windowMillis, Mode mode) {
        long now = System.currentTimeMillis();
        if (local.size() > 1000) {
            for (String candidate : local.keySet()) {
                local.computeIfPresent(candidate, (k, deadlines) -> deadlines.getLast() <= now ? null : deadlines);
            }
        }

        long[] retry = {0};
        local.compute(key, (k, existing) -> {
            Deque<Long> deadlines = existing != null ? existing : new ArrayDeque<>();
            while (!deadlines.isEmpty() && deadlines.getFirst() <= now) {
                deadlines.removeFirst();
            }
            if (deadlines.size() >= limit && mode != Mode.RECORD) {
                retry[0] = (deadlines.getFirst() - now + 999) / 1000;
            } else if (mode != Mode.CHECK) {
                if (deadlines.size() >= limit) {
                    deadlines.removeFirst();
                }
                deadlines.addLast(now + windowMillis);
            }
            return deadlines.isEmpty() ? null : deadlines;
        });
        return retry[0];
    }
}
