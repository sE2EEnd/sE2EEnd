package fr.se2eend.backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.time.Instant;
import java.util.Objects;

/**
 * Simple authentication mode ({@code AUTH_MODE=simple}): a single administrator, with HS256
 * tokens issued and verified by the backend.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = AuthMode.PROPERTY, havingValue = "simple")
public class SimpleAuthConfig {

    @Bean
    public SimpleAuthSettings simpleAuthSettings(SimpleAuthProperties properties, PasswordEncoder passwordEncoder) {
        SimpleAuthSettings settings = SimpleAuthSettings.resolve(properties, passwordEncoder);
        if (properties.getAdminPassword().length() < 12) {
            log.warn("AUTH_MODE=simple: SIMPLE_AUTH_ADMIN_PASSWORD is shorter than 12 characters. Use a long random password.");
        }
        log.info("Simple authentication mode: administrator '{}' (id {}), token lifetime {}s",
                settings.username(), settings.userId(), settings.tokenTtlSeconds());
        return settings;
    }

    /**
     * Accepts only HS256 tokens signed with the configured secret, issued by
     * {@value SimpleAuthSettings#ISSUER}, carrying an {@code exp} claim and not expired.
     */
    @Bean
    public JwtDecoder simpleJwtDecoder(SimpleAuthSettings settings) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(settings.signingKey())
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(SimpleAuthSettings.ISSUER),
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull)));
        return decoder;
    }
}
