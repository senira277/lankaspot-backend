
package com.lankaspot.server.service.keycloak;

import com.lankaspot.server.dto.keycloak.KeycloakTokenResponse;
import com.lankaspot.server.config.KeycloakAdminProperties;
import com.lankaspot.server.dto.keycloak.KeycloakUserResponse;
import com.lankaspot.server.enums.RestClientType;
import com.lankaspot.server.factory.RestClientFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class KeycloakAdminAuthService {

    private final KeycloakAdminProperties properties;
    private final RestClientFactory restClientFactory;

    public KeycloakTokenResponse authenticate() {

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());

        return restClientFactory
                .getClient(RestClientType.KEYCLOAK)
                .post()
                .uri(
                        properties.getServerUrl()
                                + "/realms/"
                                + properties.getRealm()
                                + "/protocol/openid-connect/token"
                )
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(KeycloakTokenResponse.class);
    }

    public Optional<KeycloakUserResponse> findKeycloakUser(
            String username,
            String accessToken
    ) {
        KeycloakUserResponse[] users = restClientFactory
                .getClient(RestClientType.KEYCLOAK)
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/admin/realms/{realm}/users")
                        .queryParam("username", username)
                        .queryParam("exact", true)
                        .build(properties.getRealm())
                )
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + accessToken
                )
                .retrieve()
                .body(KeycloakUserResponse[].class);

        if (users == null || users.length == 0) {
            return Optional.empty();
        }

        return Optional.of(users[0]);
    }

    public List<String> getUserRealmRoles(String keycloakUserId) {

        String accessToken = authenticate().accessToken();

        List<Map<String, Object>> roles = restClientFactory
                .getClient(RestClientType.KEYCLOAK)
                .get()
                .uri("/admin/realms/{realm}/users/{userId}/role-mappings/realm",
                        properties.getRealm(), keycloakUserId)
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + accessToken
                )
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        if (roles == null) {
            return List.of();
        }

        return roles.stream()
                .map(role -> (String) role.get("name"))
                .toList();
    }
}
