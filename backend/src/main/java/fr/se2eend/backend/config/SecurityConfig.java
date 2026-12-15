package fr.se2eend.backend.config;

import fr.se2eend.backend.service.InstanceSettingsService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${security.frontend-url}")
    private String frontendUrls;

    private final AuthMode authMode;
    private final ObjectProvider<OidcSettings> oidcSettings;

    public SecurityConfig(@Value("${" + AuthMode.PROPERTY + ":oidc}") String authMode,
                          ObjectProvider<OidcSettings> oidcSettings) {
        this.authMode = AuthMode.parse(authMode);
        this.oidcSettings = oidcSettings;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, InstanceSettingsService instanceSettings) {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    if (authMode == AuthMode.SIMPLE) {
                        auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll();
                    }
                    auth
                            .requestMatchers(HttpMethod.GET, "/api/v1/sends/*/download").access(authIfRequired(instanceSettings))
                            .requestMatchers(HttpMethod.POST, "/api/v1/sends/*/destroy").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/sends/history").authenticated()
                            .requestMatchers(HttpMethod.GET, "/api/v1/sends/*").access(authIfRequired(instanceSettings))
                            .requestMatchers(HttpMethod.GET, "/api/v1/config/theme").permitAll()
                            .anyRequest().authenticated();
                })
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                )
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp
                                .policyDirectives(
                                        "default-src 'self'; " +
                                        "script-src 'self'; " +
                                        "style-src 'self' 'unsafe-inline'; " +
                                        "img-src 'self' data: https:; " +
                                        "connect-src " + connectSrc() + "; " +
                                        "frame-ancestors 'none'; " +
                                        "base-uri 'self'; " +
                                        "form-action 'self'"
                                )
                        )
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000)
                        )
                );

        return http.build();
    }

    /**
     * In simple mode, roles are always read from {@code realm_access.roles} with admin role
     * {@code admin}, the format of the tokens the backend issues, whatever {@code OIDC_ROLES_CLAIM}
     * and {@code OIDC_ADMIN_ROLE} say.
     */
    private OidcJwtAuthenticationConverter jwtAuthenticationConverter() {
        if (authMode == AuthMode.SIMPLE) {
            return new OidcJwtAuthenticationConverter(SimpleAuthSettings.ROLES_CLAIM, SimpleAuthSettings.ADMIN_ROLE);
        }
        OidcSettings settings = oidcSettings.getObject();
        return new OidcJwtAuthenticationConverter(settings.rolesClaim(), settings.adminRole());
    }

    /**
     * Sources the browser may connect to: the identity provider in OIDC mode, only the
     * application itself in simple mode (login goes through the backend, same origin).
     */
    private String connectSrc() {
        if (authMode == AuthMode.SIMPLE) {
            return "'self'";
        }
        return "'self' " + originOf(oidcSettings.getObject().issuerUri());
    }

    /**
     * Origin (scheme://host[:port]) of the given URL, used to allow the browser to reach the
     * identity provider in the CSP connect-src directive.
     */
    static String originOf(String url) {
        URI uri;
        try {
            uri = URI.create(url == null ? "" : url.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("OIDC issuer URI is not a valid URL: " + url, e);
        }
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalStateException("OIDC issuer URI must be an absolute URL: " + url);
        }
        String origin = uri.getScheme() + "://" + uri.getHost();
        return uri.getPort() == -1 ? origin : origin + ":" + uri.getPort();
    }

    private static AuthorizationManager<RequestAuthorizationContext> authIfRequired(InstanceSettingsService settings) {
        return (authentication, context) -> {
            if (!settings.getBoolean("require_auth_for_download", true)) {
                return new AuthorizationDecision(true);
            }
            Authentication auth = authentication.get();
            return new AuthorizationDecision(auth != null && auth.isAuthenticated()
                    && !(auth instanceof AnonymousAuthenticationToken));
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> allowedOrigins = Arrays.asList(frontendUrls.split(","));
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setExposedHeaders(List.of("Content-Length"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}