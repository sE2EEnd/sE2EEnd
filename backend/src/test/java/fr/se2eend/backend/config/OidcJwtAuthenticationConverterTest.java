package fr.se2eend.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class OidcJwtAuthenticationConverterTest {

    private static Jwt jwt(Consumer<Map<String, Object>> claims) {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("user")
                .claim("scope", "openid profile")
                .claims(claims)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
    }

    private static Set<String> authorities(OidcJwtAuthenticationConverter converter, Jwt jwt) {
        return converter.convert(jwt).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }

    private static final OidcJwtAuthenticationConverter KEYCLOAK_DEFAULT =
            new OidcJwtAuthenticationConverter("realm_access.roles", "admin");

    @Test
    void keycloakToken_mapsRealmRolesAndKeepsScopes() {
        Jwt token = jwt(c -> c.put("realm_access", Map.of("roles", List.of("admin", "user", "offline_access"))));

        assertThat(authorities(KEYCLOAK_DEFAULT, token)).containsExactlyInAnyOrder(
                "ROLE_admin", "ROLE_user", "ROLE_offline_access", "SCOPE_openid", "SCOPE_profile");
    }

    @Test
    void keycloakToken_withoutAdminRole_hasNoAdminAuthority() {
        Jwt token = jwt(c -> c.put("realm_access", Map.of("roles", List.of("user"))));

        assertThat(authorities(KEYCLOAK_DEFAULT, token))
                .contains("ROLE_user")
                .doesNotContain("ROLE_admin");
    }

    @Test
    void flatGroupsClaim_isMapped() {
        OidcJwtAuthenticationConverter converter = new OidcJwtAuthenticationConverter("groups", "admin");
        Jwt token = jwt(c -> c.put("groups", List.of("admin", "staff")));

        assertThat(authorities(converter, token)).contains("ROLE_admin", "ROLE_staff");
    }

    @Test
    void missingClaim_yieldsNoRoleAndNoException() {
        Jwt token = jwt(c -> {});

        assertThat(authorities(KEYCLOAK_DEFAULT, token))
                .containsExactlyInAnyOrder("SCOPE_openid", "SCOPE_profile");
    }

    @Test
    void wrongClaimTypes_yieldNoRoleAndNoException() {
        assertThat(authorities(KEYCLOAK_DEFAULT, jwt(c -> c.put("realm_access", "not-a-map"))))
                .noneMatch(a -> a.startsWith("ROLE_"));
        assertThat(authorities(KEYCLOAK_DEFAULT, jwt(c -> c.put("realm_access", Map.of("roles", "admin")))))
                .noneMatch(a -> a.startsWith("ROLE_"));
        assertThat(authorities(new OidcJwtAuthenticationConverter("groups", "admin"),
                jwt(c -> c.put("groups", List.of(42, "staff")))))
                .contains("ROLE_staff")
                .noneMatch(a -> a.equals("ROLE_42"));
    }

    @Test
    void customAdminRole_grantsRoleAdmin() {
        OidcJwtAuthenticationConverter converter = new OidcJwtAuthenticationConverter("groups", "se2eend-admins");
        Jwt token = jwt(c -> c.put("groups", List.of("se2eend-admins", "staff")));

        assertThat(authorities(converter, token))
                .contains("ROLE_admin", "ROLE_se2eend-admins", "ROLE_staff");
    }

    @Test
    void customAdminRole_plainAdminRoleNoLongerGrantsAdmin() {
        OidcJwtAuthenticationConverter converter = new OidcJwtAuthenticationConverter("groups", "se2eend-admins");
        Jwt token = jwt(c -> c.put("groups", List.of("admin", "staff")));

        assertThat(authorities(converter, token))
                .contains("ROLE_staff")
                .doesNotContain("ROLE_admin");
    }

    @Test
    void nestedCustomPath_isRead() {
        OidcJwtAuthenticationConverter converter =
                new OidcJwtAuthenticationConverter("resource_access.se2eend-frontend.roles", "admin");
        Jwt token = jwt(c -> c.put("resource_access",
                Map.of("se2eend-frontend", Map.of("roles", List.of("admin")))));

        assertThat(authorities(converter, token)).contains("ROLE_admin");
    }
}
