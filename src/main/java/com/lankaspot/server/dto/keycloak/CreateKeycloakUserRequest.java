package com.lankaspot.server.dto.keycloak;

import java.util.List;

public record CreateKeycloakUserRequest(
        String username,
        String email,
        boolean emailVerified,
        boolean enabled,
        List<KeycloakCredential> credentials
) {
}
