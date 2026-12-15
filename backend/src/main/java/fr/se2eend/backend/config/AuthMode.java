package fr.se2eend.backend.config;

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
