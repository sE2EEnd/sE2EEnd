package fr.se2eend.backend.dto;

import java.util.List;
import java.util.UUID;

/**
 * Authenticated user, as seen by the simple authentication mode.
 */
public record AuthUserDto(UUID id, String username, String email, List<String> roles) {}
