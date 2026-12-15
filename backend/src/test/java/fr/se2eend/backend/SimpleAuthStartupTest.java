package fr.se2eend.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * {@code AUTH_MODE=simple} must refuse to start without its required secrets.
 */
class SimpleAuthStartupTest {

    private static ConfigurableApplicationContext start(String... args) {
        return new SpringApplicationBuilder(SE2EEndApplication.class)
                .profiles("test")
                .run(args);
    }

    @Test
    void missingJwtSecret_refusesToStart() {
        Throwable thrown = catchThrowable(() -> start(
                "--server.port=0", "--auth.mode=simple",
                "--auth.simple.admin-password=a-long-enough-password", "--auth.simple.jwt-secret="));
        assertThat(thrown).isNotNull()
                .hasStackTraceContaining("SIMPLE_AUTH_JWT_SECRET is required");
    }

    @Test
    void shortJwtSecret_refusesToStart() {
        Throwable thrown = catchThrowable(() -> start(
                "--server.port=0", "--auth.mode=simple",
                "--auth.simple.admin-password=a-long-enough-password", "--auth.simple.jwt-secret=too-short"));
        assertThat(thrown).isNotNull()
                .hasStackTraceContaining("SIMPLE_AUTH_JWT_SECRET is too short");
    }

    @Test
    void missingAdminPassword_refusesToStart() {
        Throwable thrown = catchThrowable(() -> start(
                "--server.port=0", "--auth.mode=simple", "--auth.simple.admin-password=",
                "--auth.simple.jwt-secret=0123456789abcdef0123456789abcdef"));
        assertThat(thrown).isNotNull()
                .hasStackTraceContaining("SIMPLE_AUTH_ADMIN_PASSWORD is required");
    }

    @Test
    void unknownAuthMode_refusesToStart() {
        Throwable thrown = catchThrowable(() -> start("--server.port=0", "--auth.mode=local"));
        assertThat(thrown).isNotNull()
                .hasStackTraceContaining("Invalid AUTH_MODE 'local'");
    }
}
