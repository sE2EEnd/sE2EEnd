package fr.se2eend.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SuppressWarnings("removal")
class OidcSettingsTest {

    private static OidcProperties oidc(String issuer, String jwks, String rolesClaim, String adminRole) {
        OidcProperties p = new OidcProperties();
        p.setIssuerUri(issuer);
        p.setJwkSetUri(jwks);
        p.setRolesClaim(rolesClaim);
        p.setAdminRole(adminRole);
        return p;
    }

    private static LegacyKeycloakProperties keycloak(String url, String externalUrl, String realm) {
        LegacyKeycloakProperties p = new LegacyKeycloakProperties();
        p.setUrl(url);
        p.setExternalUrl(externalUrl);
        p.setRealm(realm);
        return p;
    }

    private static final LegacyKeycloakProperties NO_KEYCLOAK = keycloak("", "", "");

    // --- Generic OIDC -------------------------------------------------------------------------

    @Test
    void oidc_issuerOnly_discoversJwksAndDefaultsToGroups() {
        OidcSettings s = OidcSettings.resolve(oidc("https://id.example.com", "", "", ""), NO_KEYCLOAK);

        assertThat(s).isEqualTo(new OidcSettings("https://id.example.com", null, "groups", "admin", false));
    }

    @Test
    void oidc_allValuesSet_areUsedAsIs() {
        OidcSettings s = OidcSettings.resolve(oidc(" https://id.example.com ",
                "https://id.example.com/.well-known/jwks.json", "roles", "se2eend-admins"), NO_KEYCLOAK);

        assertThat(s).isEqualTo(new OidcSettings("https://id.example.com",
                "https://id.example.com/.well-known/jwks.json", "roles", "se2eend-admins", false));
    }

    @Test
    void oidc_takesPrecedenceOverKeycloakVariables() {
        OidcSettings s = OidcSettings.resolve(oidc("https://id.example.com", "", "", "admin"),
                keycloak("http://keycloak:8080", "http://localhost:8090", "se2eend"));

        assertThat(s.legacy()).isFalse();
        assertThat(s.issuerUri()).isEqualTo("https://id.example.com");
        assertThat(s.jwkSetUri()).isNull();
        assertThat(s.rolesClaim()).isEqualTo("groups");
    }

    // --- Deprecated KEYCLOAK_* alias ----------------------------------------------------------

    @Test
    void legacy_dockerComposeValues_resolveExactlyAsBefore() {
        OidcSettings s = OidcSettings.resolve(oidc("", "", "", "admin"),
                keycloak("http://keycloak:8080", "http://localhost:8090", "se2eend"));

        assertThat(s).isEqualTo(new OidcSettings(
                "http://localhost:8090/realms/se2eend",
                "http://keycloak:8080/realms/se2eend/protocol/openid-connect/certs",
                "realm_access.roles", "admin", true));
    }

    @Test
    void legacy_partialValues_useFormerDefaults() {
        OidcSettings realmOnly = OidcSettings.resolve(oidc(null, null, null, null), keycloak(null, null, "acme"));
        assertThat(realmOnly.issuerUri()).isEqualTo("http://localhost:8090/realms/acme");
        assertThat(realmOnly.jwkSetUri()).isEqualTo("http://localhost:8090/realms/acme/protocol/openid-connect/certs");

        OidcSettings urlOnly = OidcSettings.resolve(oidc(null, null, null, null), keycloak("https://sso.example.com", null, null));
        assertThat(urlOnly.issuerUri()).isEqualTo("https://sso.example.com/realms/se2eend");
        assertThat(urlOnly.jwkSetUri()).isEqualTo("https://sso.example.com/realms/se2eend/protocol/openid-connect/certs");
        assertThat(urlOnly.adminRole()).isEqualTo("admin");
    }

    @Test
    void legacy_oidcOverridesStillApply() {
        OidcSettings s = OidcSettings.resolve(oidc("", "https://jwks.example.com", "groups", "se2eend-admins"),
                keycloak("http://keycloak:8080", "http://localhost:8090", "se2eend"));

        assertThat(s).isEqualTo(new OidcSettings("http://localhost:8090/realms/se2eend",
                "https://jwks.example.com", "groups", "se2eend-admins", true));
    }

    // --- Nothing configured -------------------------------------------------------------------

    @Test
    void nothingConfigured_failsWithClearMessage() {
        assertThatThrownBy(() -> OidcSettings.resolve(oidc("", "", "", "admin"), NO_KEYCLOAK))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OIDC_ISSUER_URI");
    }

    // --- JWT decoder ------------------------------------------------------------------------------

    @Test
    void decoder_withJwkSetUri_usesIt_withoutDiscovery() {
        var decoder = new OidcConfig().oidcJwtDecoder(
                new OidcSettings("https://id.example.com", "https://id.example.com/jwks", "groups", "admin", false));

        assertThat(decoder).isInstanceOf(NimbusJwtDecoder.class);
    }

    @Test
    void decoder_withoutJwkSetUri_discoversLazily() {
        // Unreachable issuer: building the decoder must not contact it (startup independent of the IdP).
        var decoder = new OidcConfig().oidcJwtDecoder(
                new OidcSettings("https://idp.invalid", null, "groups", "admin", false));

        assertThat(decoder).isNotNull();
        // Discovery failure is reported as a JWT error (401), not as a server error.
        assertThatThrownBy(() -> decoder.decode("a.b.c")).isInstanceOf(JwtException.class);
    }
}
