package fr.se2eend.backend.config;

import fr.se2eend.backend.exception.ResourceNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Helpers around the authenticated principal (OpenID Connect JWT).
 */
public final class SecurityUtils {

    private static final Pattern CANONICAL_UUID =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private SecurityUtils() {}

    /**
     * Current authenticated user's id, derived from the JWT {@code sub} claim, or {@code null} if
     * there is no JWT principal or no subject.
     * <ul>
     *   <li>If {@code sub} is a canonical UUID (Keycloak), it is returned as is, so existing
     *       owner ids are unchanged.</li>
     *   <li>Otherwise (e.g. Authentik, Pocket ID, Google), a deterministic name-based UUID
     *       (version 3) is derived from {@code iss + "|" + sub}. It is stable across logins and
     *       scoped to the issuer, so the same subject from two providers never collides.</li>
     * </ul>
     */
    public static UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            return userIdFor(jwt.getClaimAsString(JwtClaimNames.ISS), jwt.getSubject());
        }
        return null;
    }

    /**
     * Maps an issuer/subject pair to a user id. See {@link #currentUserId()}.
     */
    static UUID userIdFor(String issuer, String subject) {
        if (subject == null || subject.isBlank()) {
            return null;
        }
        if (CANONICAL_UUID.matcher(subject).matches()) {
            return UUID.fromString(subject);
        }
        String name = (issuer == null ? "" : issuer) + "|" + subject;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Ensure the given owner id belongs to the current authenticated user, otherwise behave as
     * if the resource did not exist (404, not 403) so its existence isn't leaked to a non-owner.
     */
    public static void requireOwner(UUID ownerId) {
        UUID current = currentUserId();
        if (current == null || !current.equals(ownerId)) {
            throw ResourceNotFoundException.sendNotFound();
        }
    }
}
