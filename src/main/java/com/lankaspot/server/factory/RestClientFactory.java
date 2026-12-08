package com.lankaspot.server.factory;

import com.lankaspot.server.enums.RestClientType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class RestClientFactory {

    private final Map<RestClientType, RestClient> clients;

    public RestClientFactory(
            @Qualifier("geoapifyRestClient") RestClient geoapifyRestClient,
            @Qualifier("keycloakRestClient") RestClient keycloakRestClient
    ) {
        this.clients = Map.of(
                RestClientType.GEOAPIFY, geoapifyRestClient,
                RestClientType.KEYCLOAK, keycloakRestClient
        );
    }

    public RestClient getClient(RestClientType type) {
        RestClient client = clients.get(type);

        if (client == null) {
            throw new IllegalArgumentException(
                    "No RestClient configured for type: " + type
            );
        }

        return client;
    }
}
