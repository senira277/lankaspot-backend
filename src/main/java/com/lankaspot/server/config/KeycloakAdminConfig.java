package com.lankaspot.server.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(KeycloakAdminProperties.class)
public class KeycloakAdminConfig {

    @Bean("keycloakRestClient")
    public RestClient keycloakRestClient(
            KeycloakAdminProperties properties
    ) {
        return RestClient.builder()
                .baseUrl(properties.getServerUrl())
                .build();
    }
}
