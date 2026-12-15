package fr.se2eend.backend.config;

import org.springframework.core.env.PropertyResolver;

import java.util.Locale;

/**
 * Source of identity, selected with {@code AUTH_MODE} ({@code auth.mode}). The modes are mutually
 * exclusive.
 */
public enum AuthMode {

    OIDC,
    SIMPLE;

    /** Property holding the mode. */
    public static final String PROPERTY = "auth.mode";

    /** Mode configured in the environment: the single rule shared by SecurityConfig and @ConditionalOnAuthMode. */
    public static AuthMode from(PropertyResolver environment) {
        return parse(environment.getProperty(PROPERTY));
    }

    public static AuthMode parse(String value) {
        if (value == null || value.isBlank()) {
            return OIDC;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "Invalid AUTH_MODE '" + value + "': expected 'oidc' (default) or 'simple'.", e);
        }
    }
}
