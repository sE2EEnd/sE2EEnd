package fr.se2eend.backend.service;

import fr.se2eend.backend.config.AuthMode;
import fr.se2eend.backend.config.SimpleAuthProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory limiter of failed logins (simple authentication mode), tracked per username and per
 * client address.
 */
@Component
@ConditionalOnProperty(name = AuthMode.PROPERTY, havingValue = "simple")
public class LoginAttemptLimiter {

    private static final int PURGE_THRESHOLD = 10_000;

    private record Window(int failures, long startedAtMs) {}

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final int maxAttemptsPerUsername;
    private final int maxAttemptsPerClient;
    private final long windowMs;
    private final Clock clock;

    @Autowired
    public LoginAttemptLimiter(SimpleAuthProperties properties) {
        this(properties.getLoginMaxAttemptsPerUsername(), properties.getLoginMaxAttemptsPerClient(),
                properties.getLoginWindowSeconds(), Clock.systemUTC());
    }

    LoginAttemptLimiter(int maxAttemptsPerUsername, int maxAttemptsPerClient, long windowSeconds, Clock clock) {
        this.maxAttemptsPerUsername = maxAttemptsPerUsername;
        this.maxAttemptsPerClient = maxAttemptsPerClient;
        this.windowMs = windowSeconds * 1000;
        this.clock = clock;
    }

    /** Returns 0 if a login attempt is allowed, otherwise the number of seconds to wait. */
    public long retryAfterSeconds(String username, String clientKey) {
        return Math.max(
                remaining(usernameKey(username), maxAttemptsPerUsername),
                clientKey == null ? 0 : remaining(clientKey(clientKey), maxAttemptsPerClient));
    }

    public void recordFailure(String username, String clientKey) {
        increment(usernameKey(username));
        if (clientKey != null) increment(clientKey(clientKey));
    }

    public void reset(String username, String clientKey) {
        windows.remove(usernameKey(username));
        if (clientKey != null) windows.remove(clientKey(clientKey));
    }

    private static String usernameKey(String username) {
        return "u:" + (username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
    }

    private static String clientKey(String clientKey) {
        return "c:" + clientKey;
    }

    private long remaining(String key, int max) {
        Window w = windows.get(key);
        if (w == null) return 0;
        long now = clock.millis();
        if (now - w.startedAtMs >= windowMs) return 0;
        if (w.failures < max) return 0;
        return Math.max(1, (w.startedAtMs + windowMs - now + 999) / 1000);
    }

    private void increment(String key) {
        long now = clock.millis();
        if (windows.size() > PURGE_THRESHOLD) {
            windows.values().removeIf(w -> now - w.startedAtMs >= windowMs);
        }
        windows.compute(key, (k, w) ->
                (w == null || now - w.startedAtMs >= windowMs) ? new Window(1, now) : new Window(w.failures + 1, w.startedAtMs));
    }
}
