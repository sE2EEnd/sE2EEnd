package fr.se2eend.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Deprecated {@code KEYCLOAK_URL}, {@code KEYCLOAK_EXTERNAL_URL} and {@code KEYCLOAK_REALM}
 * variables, loaded from {@code auth.legacy-keycloak.*}.
 * <p>
 * Only used as a compatibility alias when {@code OIDC_ISSUER_URI} is not set, so that 1.x
 * deployments keep working unchanged.
 *
 * @deprecated set the {@code OIDC_*} variables instead; this alias will be removed in 2.0.
 */
@Deprecated(since = "1.6.0", forRemoval = true)
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "auth.legacy-keycloak")
public class LegacyKeycloakProperties {

    /** Keycloak URL reachable from the backend ({@code KEYCLOAK_URL}). */
    private String url;

    /** Keycloak URL seen by browsers, used in the token issuer ({@code KEYCLOAK_EXTERNAL_URL}). */
    private String externalUrl;

    /** Keycloak realm ({@code KEYCLOAK_REALM}). */
    private String realm;

    boolean isConfigured() {
        return hasText(url) || hasText(externalUrl) || hasText(realm);
    }

    static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
