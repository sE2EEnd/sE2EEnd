package fr.se2eend.backend.config;

import org.springframework.security.crypto.password.PasswordEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static fr.se2eend.backend.config.LegacyKeycloakProperties.hasText;

/**
 * Validated settings of the simple authentication mode. Built once at startup: any missing or
 * weak value makes the application refuse to start.
 *
 * @param username        administrator login
 * @param email           administrator e-mail
 * @param userId          stable administrator id, used as {@code sub}
 * @param passwordHash    BCrypt hash of the administrator password
 * @param signingKey      HS256 key
 * @param tokenTtlSeconds token lifetime
 */
public record SimpleAuthSettings(
        String username,
        String email,
        UUID userId,
        String passwordHash,
        SecretKey signingKey,
        long tokenTtlSeconds) {

    /** {@code iss} of every token issued in simple mode. */
    public static final String ISSUER = "se2eend-simple";

    /** Role granted to the administrator, in {@code realm_access.roles}. */
    public static final String ADMIN_ROLE = "admin";

    /** Path of the roles claim, as issued by Keycloak. */
    public static final String ROLES_CLAIM = "realm_access.roles";

    static final int MIN_SECRET_BYTES = 32;
    static final int MAX_PASSWORD_BYTES = 72;
    static final String DEFAULT_EMAIL = "admin@se2eend.local";

    static SimpleAuthSettings resolve(SimpleAuthProperties props, PasswordEncoder passwordEncoder) {
        String username = hasText(props.getAdminUsername()) ? props.getAdminUsername().trim() : null;
        if (username == null) {
            throw fail("SIMPLE_AUTH_ADMIN_USERNAME must not be blank.");
        }

        String password = props.getAdminPassword();
        if (!hasText(password)) {
            throw fail("SIMPLE_AUTH_ADMIN_PASSWORD is required.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw fail("SIMPLE_AUTH_ADMIN_PASSWORD must be at most " + MAX_PASSWORD_BYTES + " bytes (BCrypt limit).");
        }

        String secret = props.getJwtSecret();
        if (!hasText(secret)) {
            throw fail("SIMPLE_AUTH_JWT_SECRET is required (at least " + MIN_SECRET_BYTES
                    + " bytes, e.g. the output of 'openssl rand -base64 48').");
        }
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw fail("SIMPLE_AUTH_JWT_SECRET is too short: " + secretBytes.length + " bytes, at least "
                    + MIN_SECRET_BYTES + " required (e.g. the output of 'openssl rand -base64 48').");
        }

        UUID userId;
        if (hasText(props.getAdminUserId())) {
            try {
                userId = UUID.fromString(props.getAdminUserId().trim());
            } catch (IllegalArgumentException e) {
                throw fail("SIMPLE_AUTH_ADMIN_USER_ID is not a valid UUID: " + props.getAdminUserId());
            }
        } else {
            userId = derivedUserId(username);
        }

        if (props.getTokenTtlSeconds() <= 0) {
            throw fail("SIMPLE_AUTH_TOKEN_TTL must be a positive number of seconds.");
        }

        String email = hasText(props.getAdminEmail()) ? props.getAdminEmail().trim() : DEFAULT_EMAIL;
        return new SimpleAuthSettings(username, email, userId, passwordEncoder.encode(password),
                new SecretKeySpec(secretBytes, "HmacSHA256"), props.getTokenTtlSeconds());
    }

    /**
     * Name-based (version 3) UUID of the administrator, stable across restarts. Derived from
     * {@code ISSUER + "|" + username}, the same scheme {@link SecurityUtils} uses for non-UUID
     * subjects.
     */
    static UUID derivedUserId(String username) {
        return UUID.nameUUIDFromBytes((ISSUER + "|" + username).getBytes(StandardCharsets.UTF_8));
    }

    private static IllegalStateException fail(String message) {
        return new IllegalStateException("AUTH_MODE=simple: " + message);
    }

    @Override
    public String toString() {
        return "SimpleAuthSettings[username=" + username + ", userId=" + userId + ", tokenTtlSeconds="
                + tokenTtlSeconds + ", secrets=<redacted>]";
    }
}
