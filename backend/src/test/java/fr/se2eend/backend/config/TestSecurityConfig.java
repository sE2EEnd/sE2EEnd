package fr.se2eend.backend.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Stub decoder for OIDC-mode tests. Simple-mode tests use the real HS256 decoder instead.
 */
@Configuration
@Profile("test")
@ConditionalOnProperty(name = AuthMode.PROPERTY, havingValue = "oidc", matchIfMissing = true)
public class TestSecurityConfig {

    @Bean
    @Primary
    public JwtDecoder jwtDecoder() {
        return token -> {
            throw new JwtException("JWT decoding not available in test profile");
        };
    }
}