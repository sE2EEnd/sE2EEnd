package fr.se2eend.backend.config;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Converts a JWT from any OpenID Connect provider into a Spring Security authentication.
 * <p>
 * Roles are read from a configurable dot-separated claim path pointing to a list of strings
 * ({@code realm_access.roles} for Keycloak, {@code groups} for most other providers). Each role
 * becomes {@code ROLE_<role>}. When the configured admin role is present, {@code ROLE_admin} is
 * granted so that {@code hasRole('admin')} checks stay provider-agnostic. Default scope
 * authorities ({@code SCOPE_*}) are kept.
 * <p>
 * A missing claim, or a claim of the wrong type, yields no role and never throws.
 */
public class OidcJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    static final String ADMIN_AUTHORITY_ROLE = "admin";

    private final JwtGrantedAuthoritiesConverter defaultGrantedAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();
    private final List<String> rolesClaimPath;
    private final String adminRole;

    public OidcJwtAuthenticationConverter(String rolesClaim, String adminRole) {
        this.rolesClaimPath = rolesClaim == null || rolesClaim.isBlank()
                ? List.of()
                : List.of(rolesClaim.trim().split("\\."));
        this.adminRole = adminRole == null ? "" : adminRole.trim();
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>(defaultGrantedAuthoritiesConverter.convert(jwt));
        authorities.addAll(extractRoles(jwt));
        return new JwtAuthenticationToken(jwt, authorities);
    }

    private Set<GrantedAuthority> extractRoles(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        for (String role : readRoles(jwt.getClaims())) {
            // With a custom admin role, a provider role literally named "admin" must not grant
            // admin rights on its own: only the configured admin role does.
            if (role.equals(ADMIN_AUTHORITY_ROLE) && !adminRole.equals(ADMIN_AUTHORITY_ROLE)) {
                continue;
            }
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
            if (!adminRole.isEmpty() && role.equals(adminRole)) {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + ADMIN_AUTHORITY_ROLE));
            }
        }
        return authorities;
    }

    private List<String> readRoles(Map<String, Object> claims) {
        if (rolesClaimPath.isEmpty()) {
            return List.of();
        }
        Object current = claims;
        for (String segment : rolesClaimPath) {
            if (!(current instanceof Map<?, ?> map)) {
                return List.of();
            }
            current = map.get(segment);
        }
        if (!(current instanceof Collection<?> values)) {
            return List.of();
        }
        return values.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(role -> !role.isBlank())
                .toList();
    }
}
