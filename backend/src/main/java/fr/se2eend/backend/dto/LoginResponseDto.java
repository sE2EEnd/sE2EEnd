package fr.se2eend.backend.dto;

/**
 * Access token issued in simple authentication mode.
 *
 * @param token     signed JWT, to send as {@code Authorization: Bearer <token>}
 * @param expiresIn lifetime of the token, in seconds
 */
public record LoginResponseDto(String token, long expiresIn) {

    @Override
    public String toString() {
        return "LoginResponseDto[token=<redacted>, expiresIn=" + expiresIn + "]";
    }
}
