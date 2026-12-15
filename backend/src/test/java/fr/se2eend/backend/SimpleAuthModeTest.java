package fr.se2eend.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;
import fr.se2eend.backend.config.OidcSettings;
import fr.se2eend.backend.dto.SendRequestDto;
import fr.se2eend.backend.model.enums.SendType;
import fr.se2eend.backend.repository.DeletedSendRepository;
import fr.se2eend.backend.repository.FileRepository;
import fr.se2eend.backend.repository.SendRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests of {@code AUTH_MODE=simple}: login, token issuance and verification,
 * brute-force protection, and access to protected and admin routes.
 */
@SpringBootTest(properties = {
        "auth.mode=simple",
        "auth.simple.admin-username=admin",
        "auth.simple.admin-password=" + SimpleAuthModeTest.PASSWORD,
        "auth.simple.jwt-secret=" + SimpleAuthModeTest.SECRET,
        "auth.simple.login-max-attempts-per-client=3",
        "auth.simple.login-max-attempts-per-username=1000",
        // Ignored in simple mode: roles always come from realm_access.roles with admin role 'admin'.
        "auth.oidc.roles-claim=groups",
        "auth.oidc.admin-role=se2eend-admins"
})
@ActiveProfiles("test")
class SimpleAuthModeTest {

    static final String PASSWORD = "correct-horse-battery-staple";
    static final String SECRET = "test-secret-test-secret-test-secret-0123";
    static final UUID ADMIN_ID = UUID.nameUUIDFromBytes("se2eend-simple|admin".getBytes(StandardCharsets.UTF_8));

    @Autowired private WebApplicationContext context;
    @Autowired private ApplicationContext applicationContext;
    @Autowired private JwtDecoder jwtDecoder;
    @Autowired private SendRepository sendRepository;
    @Autowired private FileRepository fileRepository;
    @Autowired private DeletedSendRepository deletedSendRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void tearDown() {
        fileRepository.deleteAll();
        deletedSendRepository.deleteAll();
        sendRepository.deleteAll();
    }

    // ---------------------------------------------------------------------------------------------
    // Login
    // ---------------------------------------------------------------------------------------------

    @Test
    void login_ok_issuesTokenWithRealmAccessRoles() throws Exception {
        String body = mockMvc.perform(login("admin", PASSWORD, "10.0.0.1"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andReturn().getResponse().getContentAsString();

        Jwt jwt = jwtDecoder.decode(objectMapper.readTree(body).get("token").asText());
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("se2eend-simple");
        assertThat(jwt.getSubject()).isEqualTo(ADMIN_ID.toString());
        assertThat(jwt.getClaimAsString("preferred_username")).isEqualTo("admin");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("admin@se2eend.local");
        assertThat(jwt.getClaimAsMap("realm_access")).containsEntry("roles", List.of("admin"));
        assertThat(jwt.getExpiresAt()).isAfter(Instant.now().plusSeconds(3500));
    }

    @Test
    void login_wrongPasswordOrUnknownUser_returnsSameGeneric401() throws Exception {
        String wrongPassword = mockMvc.perform(login("admin", "wrong", "10.0.0.2"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();
        String unknownUser = mockMvc.perform(login("nobody", PASSWORD, "10.0.0.2"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(wrongPassword).get("message"))
                .isEqualTo(objectMapper.readTree(unknownUser).get("message"));
    }

    @Test
    void login_blankBody_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_tooManyFailures_returns429_evenWithTheRightPassword() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(login("admin", "wrong", "10.0.0.3")).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login("admin", "wrong", "10.0.0.3"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        mockMvc.perform(login("admin", PASSWORD, "10.0.0.3"))
                .andExpect(status().isTooManyRequests());

        // Another client is not affected.
        mockMvc.perform(login("admin", PASSWORD, "10.0.0.4")).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------------------------------------
    // Using the token
    // ---------------------------------------------------------------------------------------------

    @Test
    void token_grantsProtectedAndAdminRoutes_andSubIsTheOwnerId() throws Exception {
        String token = loginToken("10.0.0.5");

        mockMvc.perform(get("/api/v1/admin/stats").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/sends").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        SendRequestDto request = new SendRequestDto("My Send", SendType.FILE, null, 3, false, null);
        mockMvc.perform(post("/api/v1/sends")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
        assertThat(sendRepository.findByOwnerId(ADMIN_ID)).hasSize(1);
    }

    @Test
    void noToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredToken_returns401() throws Exception {
        Instant past = Instant.now().minusSeconds(3600);
        String token = sign(SECRET, c -> c.issuedAt(past).expiresAt(past.plusSeconds(600)));

        mockMvc.perform(get("/api/v1/sends").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongSignature_wrongIssuer_orNoExpiry_returns401() throws Exception {
        String otherSecret = sign("another-secret-another-secret-another-sec", c -> c);
        String otherIssuer = sign(SECRET, c -> c.issuer("http://localhost:8090/realms/se2eend"));
        String noExpiry = sign(SECRET, c -> c.claims(claims -> claims.remove("exp")));

        for (String token : List.of(otherSecret, otherIssuer, noExpiry)) {
            mockMvc.perform(get("/api/v1/admin/stats").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
        // Sanity check: the same builder with the right secret is accepted.
        mockMvc.perform(get("/api/v1/admin/stats").header(HttpHeaders.AUTHORIZATION, "Bearer " + sign(SECRET, c -> c)))
                .andExpect(status().isOk());
    }

    // ---------------------------------------------------------------------------------------------
    // Refresh and me
    // ---------------------------------------------------------------------------------------------

    @Test
    void refresh_validToken_issuesANewOne() throws Exception {
        String token = loginToken("10.0.0.6");
        String body = mockMvc.perform(post("/api/v1/auth/refresh").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String refreshed = objectMapper.readTree(body).get("token").asText();
        assertThat(refreshed).isNotEqualTo(token);
        Jwt original = jwtDecoder.decode(token);
        Jwt renewed = jwtDecoder.decode(refreshed);
        assertThat(renewed.getSubject()).isEqualTo(ADMIN_ID.toString());
        assertThat(renewed.getClaims().get("auth_time")).isEqualTo(original.getClaims().get("auth_time"));
    }

    @Test
    void refresh_tokenOfAnotherSubject_returns401() throws Exception {
        String token = sign(SECRET, c -> c.subject(UUID.randomUUID().toString()));
        mockMvc.perform(post("/api/v1/auth/refresh").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_returnsTheAdministrator() throws Exception {
        String token = loginToken("10.0.0.7");
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ADMIN_ID.toString()))
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.roles[0]").value("admin"));
    }

    // ---------------------------------------------------------------------------------------------
    // Configuration
    // ---------------------------------------------------------------------------------------------

    @Test
    void noOidcBeans_andCspAllowsOnlySelf() throws Exception {
        assertThat(applicationContext.getBeanNamesForType(OidcSettings.class)).isEmpty();
        assertThat(applicationContext.containsBean("oidcJwtDecoder")).isFalse();

        mockMvc.perform(get("/api/v1/config/theme"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("connect-src 'self';")));
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private static MockHttpServletRequestBuilder login(String username, String password, String clientIp) {
        return post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}")
                .with(request -> {
                    request.setRemoteAddr(clientIp);
                    return request;
                });
    }

    private String loginToken(String clientIp) throws Exception {
        String body = mockMvc.perform(login("admin", PASSWORD, clientIp))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        return node.get("token").asText();
    }

    /** Signs an admin token with the given secret, after customizing its claims. */
    private static String sign(String secret, UnaryOperator<JwtClaimsSet.Builder> customizer) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("se2eend-simple")
                .subject(ADMIN_ID.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("preferred_username", "admin")
                .claim("realm_access", Map.of("roles", List.of("admin")));
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(key))
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                        customizer.apply(claims).build()))
                .getTokenValue();
    }
}
