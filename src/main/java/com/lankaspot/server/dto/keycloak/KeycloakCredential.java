package com.lankaspot.server.dto.keycloak;

public record KeycloakCredential(
        String type,
        String value,
        boolean temporary
) {
}
