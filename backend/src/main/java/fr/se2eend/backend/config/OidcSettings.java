package fr.se2eend.backend.config;

import static fr.se2eend.backend.config.LegacyKeycloakProperties.hasText;

/**
 * Effective OpenID Connect settings, resolved from {@code OIDC_*} variables or, for backward
 * compatibility, from the deprecated {@code KEYCLOAK_*} variables.
 *
 * @param issuerUri  expected {@code iss} claim
 * @param jwkSetUri  JWK set URI, or {@code null} to discover it from the issuer
 * @param rolesClaim dot-separated path to the roles claim
 * @param adminRole  role granting {@code ROLE_admin}
 * @param legacy     {@code true} when resolved from the deprecated {@code KEYCLOAK_*} variables
 */
public record OidcSettings(String issuerUri, String jwkSetUri, String rolesClaim, String adminRole, boolean legacy) {

    static final String DEFAULT_ROLES_CLAIM = "groups";
    static final String DEFAULT_ADMIN_ROLE = "admin";

    static final String LEGACY_DEFAULT_URL = "http://localhost:8090";
    static final String LEGACY_DEFAULT_REALM = "se2eend";
    static final String LEGACY_ROLES_CLAIM = "realm_access.roles";

    /**
     * Resolves the effective settings.
     * <ol>
     *   <li>{@code OIDC_ISSUER_URI} set: generic OIDC. The JWK set URI is optional (discovery),
     *       the roles claim defaults to {@code groups}.</li>
     *   <li>Otherwise, any {@code KEYCLOAK_*} variable set: deprecated alias, resolved exactly as
     *       in 1.5 ({@code realm_access.roles}, Keycloak URLs). {@code OIDC_JWK_SET_URI},
     *       {@code OIDC_ROLES_CLAIM} and {@code OIDC_ADMIN_ROLE} still apply when set.</li>
     *   <li>Otherwise: fails, since there is no identity provider to trust.</li>
     * </ol>
     */
    @SuppressWarnings("removal")
    static OidcSettings resolve(OidcProperties oidc, LegacyKeycloakProperties keycloak) {
        String adminRole = hasText(oidc.getAdminRole()) ? oidc.getAdminRole().trim() : DEFAULT_ADMIN_ROLE;
        String jwkSetUri = hasText(oidc.getJwkSetUri()) ? oidc.getJwkSetUri().trim() : null;
        String rolesClaim = hasText(oidc.getRolesClaim()) ? oidc.getRolesClaim().trim() : null;

        if (hasText(oidc.getIssuerUri())) {
            return new OidcSettings(oidc.getIssuerUri().trim(), jwkSetUri,
                    rolesClaim != null ? rolesClaim : DEFAULT_ROLES_CLAIM, adminRole, false);
        }

        if (keycloak.isConfigured()) {
            String internalUrl = hasText(keycloak.getUrl()) ? keycloak.getUrl().trim() : LEGACY_DEFAULT_URL;
            String externalUrl = hasText(keycloak.getExternalUrl()) ? keycloak.getExternalUrl().trim() : internalUrl;
            String realm = hasText(keycloak.getRealm()) ? keycloak.getRealm().trim() : LEGACY_DEFAULT_REALM;
            return new OidcSettings(
                    externalUrl + "/realms/" + realm,
                    jwkSetUri != null ? jwkSetUri : internalUrl + "/realms/" + realm + "/protocol/openid-connect/certs",
                    rolesClaim != null ? rolesClaim : LEGACY_ROLES_CLAIM,
                    adminRole,
                    true);
        }

        throw new IllegalStateException(
                "No identity provider configured: set OIDC_ISSUER_URI (and OIDC_JWK_SET_URI if the issuer's "
                        + "discovery document is not reachable from the backend).");
    }
}
