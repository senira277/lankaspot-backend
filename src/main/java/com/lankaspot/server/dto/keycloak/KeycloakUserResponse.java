package com.lankaspot.server.dto.keycloak;

import java.util.UUID;

public record KeycloakUserResponse(
        UUID id,
        String username,
        String email,
        boolean emailVerified,
        boolean enabled
) {
}
