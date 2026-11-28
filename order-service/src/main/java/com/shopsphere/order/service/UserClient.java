package com.shopsphere.order.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
public class UserClient {
    private final RestClient client;

    public UserClient(@Value("${app.services.user-url:http://user-service:8081}") String baseUrl) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Uses the caller's already authenticated JWT to ask User Service for its
     * authoritative profile. The browser never supplies a delivery phone.
     */
    public UserProfile getCurrentUser(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")
                || authorizationHeader.length() <= 7) {
            throw new IllegalArgumentException("An authenticated access token is required");
        }
        UserProfile profile = client.get()
                .uri("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                .retrieve()
                .body(UserProfile.class);
        if (profile == null) {
            throw new IllegalStateException("User Service returned an empty profile");
        }
        return profile;
    }

    public record UserProfile(
            String id,
            String name,
            String email,
            String phone,
            boolean emailVerified,
            boolean phoneVerified,
            String role
    ) {}
}
