package fr.se2eend.backend.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import fr.se2eend.backend.config.AuthMode;
import fr.se2eend.backend.config.SimpleAuthSettings;
import fr.se2eend.backend.dto.AuthUserDto;
import fr.se2eend.backend.dto.LoginResponseDto;
import fr.se2eend.backend.exception.InvalidCredentialsException;
import fr.se2eend.backend.exception.SendRateLimitedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Login and token issuance of the simple authentication mode ({@code AUTH_MODE=simple}).
 * <p>
 * Issued tokens carry the claims the backend reads from Keycloak tokens ({@code sub},
 * {@code preferred_username}, {@code name}, {@code email}, {@code realm_access.roles}), so that
 * the rest of the application works unchanged.
 */
@Slf4j
@Service
@ConditionalOnProperty(name = AuthMode.PROPERTY, havingValue = "simple")
public class SimpleAuthService {

    private static final String CLAIM_AUTH_TIME = "auth_time";

    private final SimpleAuthSettings settings;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptLimiter attemptLimiter;
    private final JwtEncoder encoder;
    private final Clock clock;

    @Autowired
    public SimpleAuthService(SimpleAuthSettings settings, PasswordEncoder passwordEncoder, LoginAttemptLimiter attemptLimiter) {
        this(settings, passwordEncoder, attemptLimiter, Clock.systemUTC());
    }

    SimpleAuthService(SimpleAuthSettings settings, PasswordEncoder passwordEncoder, LoginAttemptLimiter attemptLimiter, Clock clock) {
        this.settings = settings;
        this.passwordEncoder = passwordEncoder;
        this.attemptLimiter = attemptLimiter;
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(settings.signingKey()));
        this.clock = clock;
    }

    /**
     * Checks the administrator credentials and issues a token.
     *
     * @throws SendRateLimitedException    too many failed attempts for this username or client
     * @throws InvalidCredentialsException wrong username or password (same answer for both)
     */
    public LoginResponseDto login(String username, String password, String clientKey) {
        long retryAfter = attemptLimiter.retryAfterSeconds(username, clientKey);
        if (retryAfter > 0) {
            log.warn("Login rate limited for client {}", clientKey);
            throw new SendRateLimitedException(retryAfter);
        }

        // Both checks always run, so the response time does not reveal whether the username exists.
        boolean usernameMatches = MessageDigest.isEqual(
                username.getBytes(StandardCharsets.UTF_8), settings.username().getBytes(StandardCharsets.UTF_8));
        boolean passwordMatches = passwordEncoder.matches(password, settings.passwordHash());
        if (!(usernameMatches && passwordMatches)) {
            attemptLimiter.recordFailure(username, clientKey);
            log.info("Failed login from client {}", clientKey);
            throw new InvalidCredentialsException();
        }

        attemptLimiter.reset(username, clientKey);
        log.info("Administrator logged in from client {}", clientKey);
        return issue(clock.instant());
    }

    /**
     * Issues a new token for a still valid one (already verified by the resource server). The
     * original {@code auth_time} is kept.
     *
     * @throws InvalidCredentialsException the token is not the administrator's
     */
    public LoginResponseDto refresh(Jwt current) {
        requireAdmin(current);
        Instant authTime = readAuthTime(current);
        return issue(authTime != null ? authTime : clock.instant());
    }

    /** The administrator, if the token is theirs. */
    public AuthUserDto me(Jwt current) {
        requireAdmin(current);
        return new AuthUserDto(settings.userId(), settings.username(), settings.email(),
                List.of(SimpleAuthSettings.ADMIN_ROLE));
    }

    private void requireAdmin(Jwt jwt) {
        if (jwt == null || !settings.userId().toString().equals(jwt.getSubject())) {
            throw new InvalidCredentialsException();
        }
    }

    private static Instant readAuthTime(Jwt jwt) {
        Object value = jwt.getClaims().get(CLAIM_AUTH_TIME);
        if (value instanceof Instant instant) return instant;
        if (value instanceof Number seconds) return Instant.ofEpochSecond(seconds.longValue());
        return null;
    }

    private LoginResponseDto issue(Instant authTime) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SimpleAuthSettings.ISSUER)
                .subject(settings.userId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(settings.tokenTtlSeconds()))
                .claim(CLAIM_AUTH_TIME, authTime.getEpochSecond())
                .claim("preferred_username", settings.username())
                .claim("name", settings.username())
                .claim("email", settings.email())
                .claim("email_verified", true)
                .claim("realm_access", Map.of("roles", List.of(SimpleAuthSettings.ADMIN_ROLE)))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponseDto(token, settings.tokenTtlSeconds());
    }
}
