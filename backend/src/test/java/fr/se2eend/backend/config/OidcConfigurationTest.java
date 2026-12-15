package fr.se2eend.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Checks how application.yml maps environment variables to the OIDC settings, independently of
 * the machine's real environment.
 */
class OidcConfigurationTest {

    private static PropertySourcesPropertyResolver resolver(Map<String, Object> env, String... files) throws IOException {
        MutablePropertySources sources = new MutablePropertySources();
        sources.addFirst(new MapPropertySource("env", env));
        for (String file : files) {
            List<PropertySource<?>> yaml = new YamlPropertySourceLoader().load(file, new ClassPathResource(file));
            yaml.forEach(sources::addLast);
        }
        return new PropertySourcesPropertyResolver(sources);
    }

    @Test
    void noVariables_leavesEverythingEmpty() throws IOException {
        var r = resolver(Map.of(), "application.yml");

        assertThat(r.getProperty("auth.oidc.issuer-uri")).isEmpty();
        assertThat(r.getProperty("auth.oidc.jwk-set-uri")).isEmpty();
        assertThat(r.getProperty("auth.oidc.roles-claim")).isEmpty();
        assertThat(r.getProperty("auth.oidc.admin-role")).isEqualTo("admin");
        assertThat(r.getProperty("auth.legacy-keycloak.url")).isEmpty();
        assertThat(r.getProperty("auth.mode")).isEqualTo("oidc");
        assertThat(r.getProperty("auth.simple.admin-username")).isEqualTo("admin");
        assertThat(r.getProperty("auth.simple.admin-password")).isEmpty();
        assertThat(r.getProperty("auth.simple.jwt-secret")).isEmpty();
        assertThat(r.getProperty("auth.simple.token-ttl-seconds")).isEqualTo("3600");
    }

    @Test
    void simpleModeVariables_areMapped() throws IOException {
        var r = resolver(Map.of(
                "AUTH_MODE", "simple",
                "SIMPLE_AUTH_ADMIN_USERNAME", "root",
                "SIMPLE_AUTH_ADMIN_PASSWORD", "pw",
                "SIMPLE_AUTH_ADMIN_EMAIL", "root@example.com",
                "SIMPLE_AUTH_ADMIN_USER_ID", "550e8400-e29b-41d4-a716-446655440000",
                "SIMPLE_AUTH_JWT_SECRET", "s3cr3t",
                "SIMPLE_AUTH_TOKEN_TTL", "600"), "application.yml");

        assertThat(r.getProperty("auth.mode")).isEqualTo("simple");
        assertThat(r.getProperty("auth.simple.admin-username")).isEqualTo("root");
        assertThat(r.getProperty("auth.simple.admin-password")).isEqualTo("pw");
        assertThat(r.getProperty("auth.simple.admin-email")).isEqualTo("root@example.com");
        assertThat(r.getProperty("auth.simple.admin-user-id")).isEqualTo("550e8400-e29b-41d4-a716-446655440000");
        assertThat(r.getProperty("auth.simple.jwt-secret")).isEqualTo("s3cr3t");
        assertThat(r.getProperty("auth.simple.token-ttl-seconds")).isEqualTo("600");
    }

    @Test
    void variables_areMapped() throws IOException {
        var r = resolver(Map.of(
                "OIDC_ISSUER_URI", "https://id.example.com",
                "OIDC_JWK_SET_URI", "https://id.example.com/.well-known/jwks.json",
                "OIDC_ROLES_CLAIM", "groups",
                "OIDC_ADMIN_ROLE", "se2eend-admins",
                "KEYCLOAK_URL", "http://keycloak:8080",
                "KEYCLOAK_EXTERNAL_URL", "http://localhost:8090",
                "KEYCLOAK_REALM", "acme"), "application.yml");

        assertThat(r.getProperty("auth.oidc.issuer-uri")).isEqualTo("https://id.example.com");
        assertThat(r.getProperty("auth.oidc.jwk-set-uri")).isEqualTo("https://id.example.com/.well-known/jwks.json");
        assertThat(r.getProperty("auth.oidc.roles-claim")).isEqualTo("groups");
        assertThat(r.getProperty("auth.oidc.admin-role")).isEqualTo("se2eend-admins");
        assertThat(r.getProperty("auth.legacy-keycloak.url")).isEqualTo("http://keycloak:8080");
        assertThat(r.getProperty("auth.legacy-keycloak.external-url")).isEqualTo("http://localhost:8090");
        assertThat(r.getProperty("auth.legacy-keycloak.realm")).isEqualTo("acme");
    }

    @Test
    void devProfile_targetsLocalKeycloak() throws IOException {
        // Profile file first: it overrides application.yml, as Spring Boot does.
        var r = resolver(Map.of(), "application-dev.yml", "application.yml");

        assertThat(r.getProperty("auth.oidc.issuer-uri")).isEqualTo("http://localhost:8090/realms/se2eend");
        assertThat(r.getProperty("auth.oidc.jwk-set-uri"))
                .isEqualTo("http://localhost:8090/realms/se2eend/protocol/openid-connect/certs");
        assertThat(r.getProperty("auth.oidc.roles-claim")).isEqualTo("realm_access.roles");
    }

    @Test
    void cspOrigin_isDerivedFromIssuer() {
        assertThat(SecurityConfig.originOf("http://localhost:8090/realms/se2eend")).isEqualTo("http://localhost:8090");
        assertThat(SecurityConfig.originOf("https://auth.example.com/application/o/se2eend/"))
                .isEqualTo("https://auth.example.com");
        assertThatThrownBy(() -> SecurityConfig.originOf("not a url")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SecurityConfig.originOf("/relative")).isInstanceOf(IllegalStateException.class);
    }
}
