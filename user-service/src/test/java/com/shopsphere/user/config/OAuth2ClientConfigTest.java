package com.shopsphere.user.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OAuth2ClientConfigTest {

    @Test
    void productionRequiresSecureSessionCookie() {
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "production", false,
                        "https://api.example.com",
                        "https://shop.example.com/oauth/callback",
                        "https://shop.example.com/login"));
    }

    @Test
    void productionRejectsInsecureOrLocalOAuthUrls() {
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "prod", true,
                        "http://api.example.com",
                        "https://shop.example.com/oauth/callback",
                        "https://shop.example.com/login"));
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "prod", true,
                        "https://api.example.com",
                        "http://shop.example.com/oauth/callback",
                        "https://shop.example.com/login"));
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "prod", true,
                        "https://api.example.com",
                        "https://localhost/oauth/callback",
                        "https://localhost/login"));
    }

    @Test
    void productionRequiresSuccessAndFailureUrlsOnSameOrigin() {
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "production", true,
                        "https://api.example.com",
                        "https://shop.example.com/oauth/callback",
                        "https://other.example.com/login"));
    }


    @Test
    void productionRejectsLoopbackRangesAndAmbiguousCallbackUrls() {
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "production", true,
                        "https://127.0.0.2",
                        "https://shop.example.com/oauth/callback",
                        "https://shop.example.com/login"));
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "production", true,
                        "https://api.example.com",
                        "https://tenant.localhost/oauth/callback",
                        "https://tenant.localhost/login"));
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "production", true,
                        "https://user:password@api.example.com",
                        "https://shop.example.com/oauth/callback",
                        "https://shop.example.com/login"));
        assertThrows(IllegalStateException.class, () ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "production", true,
                        "https://api.example.com?unexpected=1",
                        "https://shop.example.com/oauth/callback",
                        "https://shop.example.com/login"));
    }

    @Test
    void developmentMayUseLocalHttpOAuthUrls() {
        assertDoesNotThrow(() ->
                OAuth2ClientConfig.validateProductionOAuthTransport(
                        "development", false,
                        "http://localhost:8080",
                        "http://localhost:5173/oauth/callback",
                        "http://localhost:5173/login"));
    }
}
