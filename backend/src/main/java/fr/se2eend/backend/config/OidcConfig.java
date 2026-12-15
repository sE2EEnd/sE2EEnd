package fr.se2eend.backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoderInitializationException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;

/**
 * Wires the resource server to any OpenID Connect provider.
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = AuthMode.PROPERTY, havingValue = "oidc", matchIfMissing = true)
public class OidcConfig {

    @Bean
    @SuppressWarnings("removal")
    public OidcSettings oidcSettings(OidcProperties oidcProperties, LegacyKeycloakProperties legacyKeycloak) {
        OidcSettings settings = OidcSettings.resolve(oidcProperties, legacyKeycloak);
        if (settings.legacy()) {
            log.warn("KEYCLOAK_URL / KEYCLOAK_EXTERNAL_URL / KEYCLOAK_REALM are deprecated and will be removed in 2.0. "
                    + "Set OIDC_ISSUER_URI={}, OIDC_JWK_SET_URI={} and OIDC_ROLES_CLAIM={} instead.",
                    settings.issuerUri(), settings.jwkSetUri(), settings.rolesClaim());
        } else if (legacyKeycloak.isConfigured()) {
            log.info("OIDC_ISSUER_URI is set: KEYCLOAK_URL / KEYCLOAK_EXTERNAL_URL / KEYCLOAK_REALM are ignored by the backend.");
        }
        log.info("OIDC issuer: {}, JWK set: {}, roles claim: {}, admin role: {}",
                settings.issuerUri(),
                settings.jwkSetUri() != null ? settings.jwkSetUri() : "(discovered from issuer)",
                settings.rolesClaim(), settings.adminRole());
        return settings;
    }

    /**
     * Verifies token signatures with the configured JWK set, or with the one advertised by the
     * issuer's discovery document (resolved lazily on the first token, so startup does not depend
     * on the provider being up). The {@code iss} claim must match the issuer in both cases.
     */
    @Bean
    public JwtDecoder oidcJwtDecoder(OidcSettings settings) {
        if (settings.jwkSetUri() == null) {
            JwtDecoder discovered = new SupplierJwtDecoder(() -> JwtDecoders.fromIssuerLocation(settings.issuerUri()));
            return token -> {
                try {
                    return discovered.decode(token);
                } catch (JwtDecoderInitializationException e) {
                    // Surface as an authentication failure (401), not a server error.
                    log.warn("Cannot load the OIDC discovery document from {}: {}. "
                            + "Set OIDC_JWK_SET_URI if the issuer is not reachable from the backend.",
                            settings.issuerUri(), e.getMessage());
                    throw new JwtException("OIDC issuer discovery failed", e);
                }
            };
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(settings.jwkSetUri()).build();
        OAuth2TokenValidator<Jwt> validator = JwtValidators.createDefaultWithIssuer(settings.issuerUri());
        decoder.setJwtValidator(validator);
        return decoder;
    }
}
