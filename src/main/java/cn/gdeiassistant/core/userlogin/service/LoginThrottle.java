package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.ratelimit.SlidingWindowRateLimiter;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.Locale;

@Service
public class LoginThrottle {

    private final SlidingWindowRateLimiter limiter;
    private final int maxFailures;
    private final int windowSeconds;

    public LoginThrottle(SlidingWindowRateLimiter limiter,
                         @Value("${app.login-throttle.max-failures:5}") int maxFailures,
                         @Value("${app.login-throttle.window-seconds:900}") int windowSeconds) {
        Assert.isTrue(maxFailures > 0 && windowSeconds > 0, "Login throttle limits must be positive");
        this.limiter = limiter;
        this.maxFailures = maxFailures;
        this.windowSeconds = windowSeconds;
    }

    public long retryAfterSeconds(String username) {
        return limiter.retryAfterSeconds(key(username), maxFailures);
    }

    public void passwordRejected(String username) {
        limiter.record(key(username), maxFailures, windowSeconds);
    }

    public void loginSucceeded(String username) {
        limiter.clear(key(username));
    }

    private static String key(String username) {
        return "rate:login:" + StringEncryptUtils.sha256HexString(username.strip().toLowerCase(Locale.ROOT));
    }
}
