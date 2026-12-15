package fr.se2eend.backend;

import fr.se2eend.backend.config.OidcSettings;
import fr.se2eend.backend.config.SimpleAuthConfig;
import fr.se2eend.backend.config.SimpleAuthProperties;
import fr.se2eend.backend.config.SimpleAuthSettings;
import fr.se2eend.backend.controller.AuthController;
import fr.se2eend.backend.service.LoginAttemptLimiter;
import fr.se2eend.backend.service.SimpleAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Default mode (no {@code AUTH_MODE}): nothing of the simple mode exists.
 */
@SpringBootTest
@ActiveProfiles("test")
class OidcModeNonRegressionTest {

    @Autowired private ApplicationContext applicationContext;
    @Autowired private WebApplicationContext context;

    @Test
    void noSimpleModeBean() {
        for (Class<?> type : new Class<?>[] {SimpleAuthConfig.class, SimpleAuthProperties.class, SimpleAuthSettings.class,
                SimpleAuthService.class, LoginAttemptLimiter.class, AuthController.class}) {
            assertThat(applicationContext.getBeanNamesForType(type)).as(type.getSimpleName()).isEmpty();
        }
        assertThat(applicationContext.getBeanNamesForType(OidcSettings.class)).hasSize(1);
    }

    @Test
    void loginEndpoint_isNotExposed() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin\"}"))
                .andExpect(status().isUnauthorized());
    }
}
