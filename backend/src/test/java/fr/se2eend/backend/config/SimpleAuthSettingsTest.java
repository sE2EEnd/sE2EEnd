package fr.se2eend.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SimpleAuthSettingsTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private static SimpleAuthProperties props(String password, String secret) {
        SimpleAuthProperties p = new SimpleAuthProperties();
        p.setAdminUsername("admin");
        p.setAdminPassword(password);
        p.setAdminEmail("admin@se2eend.local");
        p.setJwtSecret(secret);
        return p;
    }

    @Test
    void validSettings_hashPasswordAndDeriveStableId() {
        SimpleAuthSettings s = SimpleAuthSettings.resolve(props("correct horse battery", SECRET), encoder);

        assertThat(encoder.matches("correct horse battery", s.passwordHash())).isTrue();
        assertThat(s.passwordHash()).doesNotContain("correct horse battery");
        assertThat(s.userId()).isEqualTo(SimpleAuthSettings.resolve(props("other", SECRET), encoder).userId());
        assertThat(s.userId()).isEqualTo(UUID.nameUUIDFromBytes("se2eend-simple|admin".getBytes()));
        assertThat(s.signingKey().getAlgorithm()).isEqualTo("HmacSHA256");
        assertThat(s.tokenTtlSeconds()).isEqualTo(3600);
        assertThat(s.toString()).doesNotContain(s.passwordHash());
    }

    @Test
    void explicitUserId_isUsed() {
        SimpleAuthProperties p = props("pw", SECRET);
        p.setAdminUserId("550e8400-e29b-41d4-a716-446655440000");
        assertThat(SimpleAuthSettings.resolve(p, encoder).userId())
                .isEqualTo(UUID.fromString("550e8400-e29b-41d4-a716-446655440000"));
    }

    @Test
    void missingPassword_fails() {
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(props("", SECRET), encoder))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("SIMPLE_AUTH_ADMIN_PASSWORD is required");
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(props(null, SECRET), encoder))
                .hasMessageContaining("SIMPLE_AUTH_ADMIN_PASSWORD is required");
    }

    @Test
    void tooLongPassword_fails() {
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(props("x".repeat(73), SECRET), encoder))
                .hasMessageContaining("at most 72 bytes");
    }

    @Test
    void missingOrShortSecret_fails() {
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(props("pw", null), encoder))
                .hasMessageContaining("SIMPLE_AUTH_JWT_SECRET is required");
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(props("pw", " "), encoder))
                .hasMessageContaining("SIMPLE_AUTH_JWT_SECRET is required");
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(props("pw", SECRET.substring(1)), encoder))
                .hasMessageContaining("too short: 31 bytes");
    }

    @Test
    void invalidUserId_fails() {
        SimpleAuthProperties p = props("pw", SECRET);
        p.setAdminUserId("not-a-uuid");
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(p, encoder))
                .hasMessageContaining("SIMPLE_AUTH_ADMIN_USER_ID is not a valid UUID");
    }

    @Test
    void blankUsernameOrBadTtl_fails() {
        SimpleAuthProperties p = props("pw", SECRET);
        p.setAdminUsername(" ");
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(p, encoder)).hasMessageContaining("SIMPLE_AUTH_ADMIN_USERNAME");
        SimpleAuthProperties q = props("pw", SECRET);
        q.setTokenTtlSeconds(0);
        assertThatThrownBy(() -> SimpleAuthSettings.resolve(q, encoder)).hasMessageContaining("SIMPLE_AUTH_TOKEN_TTL");
    }

    @Test
    void authMode_parse() {
        assertThat(AuthMode.parse(null)).isEqualTo(AuthMode.OIDC);
        assertThat(AuthMode.parse("")).isEqualTo(AuthMode.OIDC);
        assertThat(AuthMode.parse("OIDC")).isEqualTo(AuthMode.OIDC);
        assertThatThrownBy(() -> AuthMode.parse("keycloak")).hasMessageContaining("Invalid AUTH_MODE 'keycloak'");
        assertThat(AuthMode.parse("Simple")).isEqualTo(AuthMode.SIMPLE);
        assertThat(AuthMode.parse(" Simple ")).isEqualTo(AuthMode.SIMPLE);
        assertThat(AuthMode.parse("  ")).isEqualTo(AuthMode.OIDC);
        assertThatThrownBy(() -> AuthMode.parse("local")).hasMessageContaining("Invalid AUTH_MODE 'local'");
    }
}
