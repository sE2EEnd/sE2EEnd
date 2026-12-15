package fr.se2eend.backend.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityUtilsTest {

    private static final String ISSUER = "https://auth.example.com/application/o/se2eend/";

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(String issuer, String subject) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60));
        if (issuer != null) {
            builder.claim("iss", issuer);
        }
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(builder.build(), List.of()));
    }

    @Test
    void uuidSubject_isReturnedUnchanged() {
        String sub = "3f2b8c1e-9d4a-4e7f-8b6c-1a2b3c4d5e6f";
        authenticate("http://localhost:8090/realms/se2eend", sub);

        assertThat(SecurityUtils.currentUserId()).isEqualTo(UUID.fromString(sub));
    }

    @Test
    void nonUuidSubject_isMappedToStableUuid() {
        authenticate(ISSUER, "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2");
        UUID first = SecurityUtils.currentUserId();
        UUID second = SecurityUtils.currentUserId();

        assertThat(first).isNotNull().isEqualTo(second);
        assertThat(first).isEqualTo(UUID.nameUUIDFromBytes(
                (ISSUER + "|a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2").getBytes()));
    }

    @Test
    void nonUuidSubject_isScopedToIssuer() {
        assertThat(SecurityUtils.userIdFor("https://idp-a.example.com", "alice"))
                .isNotEqualTo(SecurityUtils.userIdFor("https://idp-b.example.com", "alice"));
    }

    @Test
    void nonUuidSubject_withoutIssuer_isStillStable() {
        authenticate(null, "alice");

        assertThat(SecurityUtils.currentUserId())
                .isNotNull()
                .isEqualTo(SecurityUtils.userIdFor(null, "alice"));
    }

    @Test
    void nonCanonicalUuidLikeSubject_isDerivedNotParsed() {
        // UUID.fromString would leniently accept "1-2-3-4-5"; it must not collide with a real UUID.
        assertThat(SecurityUtils.userIdFor(ISSUER, "1-2-3-4-5"))
                .isNotEqualTo(UUID.fromString("1-2-3-4-5"));
    }

    @Test
    void noAuthentication_returnsNull() {
        assertThat(SecurityUtils.currentUserId()).isNull();
    }

    @Test
    void blankSubject_returnsNull() {
        assertThat(SecurityUtils.userIdFor(ISSUER, null)).isNull();
        assertThat(SecurityUtils.userIdFor(ISSUER, " ")).isNull();
    }
}
