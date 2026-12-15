package fr.se2eend.backend.controller;

import fr.se2eend.backend.config.AuthMode;
import fr.se2eend.backend.dto.AuthUserDto;
import fr.se2eend.backend.dto.LoginRequestDto;
import fr.se2eend.backend.dto.LoginResponseDto;
import fr.se2eend.backend.service.SimpleAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Built-in login, only available with {@code AUTH_MODE=simple}.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@ConditionalOnProperty(name = AuthMode.PROPERTY, havingValue = "simple")
@Tag(name = "Authentication", description = "Built-in login (simple authentication mode only)")
public class AuthController {

    private final SimpleAuthService simpleAuthService;

    @PostMapping("/login")
    @Operation(summary = "Log in", description = "Checks the administrator credentials and returns an access token. 401 on wrong credentials, 429 after too many failures.")
    public ResponseEntity<LoginResponseDto> login(@Valid @RequestBody LoginRequestDto request, HttpServletRequest http) {
        LoginResponseDto response = simpleAuthService.login(request.username(), request.password(), http.getRemoteAddr());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh the access token", description = "Exchanges a still valid access token for a new one.")
    public ResponseEntity<LoginResponseDto> refresh(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(simpleAuthService.refresh(jwt));
    }

    @GetMapping("/me")
    @Operation(summary = "Current user", description = "Returns the authenticated administrator.")
    public ResponseEntity<AuthUserDto> me(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(simpleAuthService.me(jwt));
    }
}
