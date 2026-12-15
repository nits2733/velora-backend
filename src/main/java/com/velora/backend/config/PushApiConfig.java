package com.velora.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class PushApiConfig {

    /** The access token is optional: only needed if "enhanced security" is switched on for the Expo project. */
    @Bean
    public RestClient expoPushRestClient(@Value("${app.push.expo-access-token:}") String accessToken) {
        RestClient.Builder builder = RestClient.builder()
                .requestFactory(HttpTimeouts.factory())
                .baseUrl("https://exp.host/--/api/v2")
                .defaultHeader("Content-Type", "application/json")
                .defaultHeader("Accept", "application/json");
        if (accessToken != null && !accessToken.isBlank()) {
            builder.defaultHeader("Authorization", "Bearer " + accessToken);
        }
        return builder.build();
    }
}
