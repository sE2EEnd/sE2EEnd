package fr.se2eend.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Raw settings of the simple authentication mode, loaded from {@code auth.simple.*}
 * ({@code SIMPLE_AUTH_*} variables). Only bound when {@code AUTH_MODE=simple}.
 * <p>
 * Use the validated {@link SimpleAuthSettings} bean rather than this class.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "auth.simple")
@ConditionalOnProperty(name = AuthMode.PROPERTY, havingValue = "simple")
public class SimpleAuthProperties {

    private String adminUsername;
    private String adminPassword;
    private String adminEmail;
    private String adminUserId;
    private String jwtSecret;
    private long tokenTtlSeconds = 3600;
    private int loginMaxAttemptsPerClient = 10;
    private int loginMaxAttemptsPerUsername = 20;
    private long loginWindowSeconds = 900;

    @Override
    public String toString() {
        return "SimpleAuthProperties[adminUsername=" + adminUsername + ", secrets=<redacted>]";
    }
}
