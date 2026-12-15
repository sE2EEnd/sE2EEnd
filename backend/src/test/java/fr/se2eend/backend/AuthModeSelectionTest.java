package fr.se2eend.backend;

import fr.se2eend.backend.config.AuthMode;
import fr.se2eend.backend.config.OidcSettings;
import fr.se2eend.backend.config.SimpleAuthSettings;
import fr.se2eend.backend.controller.AuthController;
import fr.se2eend.backend.service.SimpleAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The application starts in the mode {@code AUTH_MODE} designates, with the same parsing rule for
 * every component: blank means oidc, case-insensitive, surrounding spaces ignored.
 * <p>
 * {@code AUTH_MODE} is passed as is (command-line arguments keep spaces and empty values) and
 * resolved through {@code auth.mode: ${AUTH_MODE:oidc}} in application.yml, like the real
 * environment variable.
 */
class AuthModeSelectionTest {

    private static ConfigurableApplicationContext start(String... args) {
        // Own in-memory database: closing this context drops its schema (create-drop), which must
        // not affect the shared database of the cached test contexts.
        String[] withDb = java.util.Arrays.copyOf(args, args.length + 1);
        withDb[args.length] = "--spring.datasource.url=jdbc:h2:mem:" + java.util.UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1;MODE=PostgreSQL;NON_KEYWORDS=KEY";
        return new SpringApplicationBuilder(SE2EEndApplication.class)
                .profiles("test")
                .run(withDb);
    }

    @Test
    void emptyAuthMode_startsInOidcMode() {
        try (ConfigurableApplicationContext ctx = start("--server.port=0", "--AUTH_MODE=")) {
            assertThat(ctx.getEnvironment().getProperty(AuthMode.PROPERTY)).isEmpty();
            assertThat(AuthMode.from(ctx.getEnvironment())).isEqualTo(AuthMode.OIDC);

            assertThat(ctx.getBeanNamesForType(OidcSettings.class)).hasSize(1);
            assertThat(ctx.getBeanNamesForType(SimpleAuthSettings.class)).isEmpty();
            assertThat(ctx.getBeanNamesForType(SimpleAuthService.class)).isEmpty();
            assertThat(ctx.getBeanNamesForType(AuthController.class)).isEmpty();
        }
    }

    @Test
    void paddedMixedCaseAuthMode_startsInSimpleMode() {
        try (ConfigurableApplicationContext ctx = start("--server.port=0", "--AUTH_MODE= Simple ",
                "--SIMPLE_AUTH_ADMIN_PASSWORD=a-long-enough-password",
                "--SIMPLE_AUTH_JWT_SECRET=0123456789abcdef0123456789abcdef")) {
            assertThat(ctx.getEnvironment().getProperty(AuthMode.PROPERTY)).isEqualTo(" Simple ");
            assertThat(AuthMode.from(ctx.getEnvironment())).isEqualTo(AuthMode.SIMPLE);

            assertThat(ctx.getBeanNamesForType(SimpleAuthSettings.class)).hasSize(1);
            assertThat(ctx.getBeanNamesForType(SimpleAuthService.class)).hasSize(1);
            assertThat(ctx.getBeanNamesForType(AuthController.class)).hasSize(1);
            assertThat(ctx.getBeanNamesForType(OidcSettings.class)).isEmpty();
        }
    }
}
