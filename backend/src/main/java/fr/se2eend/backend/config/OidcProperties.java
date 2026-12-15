package fr.se2eend.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Raw OpenID Connect settings, loaded from {@code auth.oidc.*} ({@code OIDC_*} variables).
 * <p>
 * Use the resolved {@link OidcSettings} bean rather than this class: it applies defaults and the
 * deprecated {@code KEYCLOAK_*} compatibility alias.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "auth.oidc")
public class OidcProperties {

    /** Issuer URI, exactly as found in the {@code iss} claim of access tokens. Required. */
    private String issuerUri;

    /**
     * JWK set URI used to verify token signatures. Optional: when empty, it is discovered from
     * {@code <issuer>/.well-known/openid-configuration} on first use.
     */
    private String jwkSetUri;

    /**
     * Dot-separated path to the claim holding the user's roles, which must be a list of strings
     * (e.g. {@code groups}, or {@code realm_access.roles} for Keycloak). Defaults to {@code groups}.
     */
    private String rolesClaim;

    /** Role (or group) name that grants administrator rights ({@code ROLE_admin}). */
    private String adminRole;
}
