package fr.se2eend.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Credentials of the simple authentication mode.
 */
public record LoginRequestDto(
        @NotBlank @Size(max = 255) String username,
        @NotBlank @Size(max = 1024) String password) {

    @Override
    public String toString() {
        return "LoginRequestDto[username=" + username + ", password=<redacted>]";
    }
}
