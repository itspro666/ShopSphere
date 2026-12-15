package com.shopsphere.common.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class JwtTokenServiceRedisIntegrationTest {
    private static final String JWT_SECRET =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379)
            .withCommand("redis-server", "--appendonly", "yes", "--appendfsync", "always", "--maxmemory-policy", "noeviction");

    private LettuceConnectionFactory issuerConnection;
    private final List<LettuceConnectionFactory> serviceConnections = new ArrayList<>();
    private JwtTokenService issuer;
    private List<JwtTokenService> serviceVerifiers;

    @BeforeEach
    void connectIndependentServiceClientsToSharedRedis() {
        issuerConnection = connectionFactory();
        issuer = tokenService(issuerConnection);

        // Product, Order, and Payment each use their own Redis client, as separate
        // application instances do, while sharing the same session-version store.
        serviceVerifiers = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            LettuceConnectionFactory connection = connectionFactory();
            serviceConnections.add(connection);
            serviceVerifiers.add(tokenService(connection));
        }
    }

    @AfterEach
    void closeRedisConnections() {
        if (issuerConnection != null) issuerConnection.destroy();
        serviceConnections.forEach(LettuceConnectionFactory::destroy);
        serviceConnections.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void passwordRevocationIsVisibleAcrossIndependentServiceRedisConnections() {
        String userId = "redis-integration-user";
        String oldToken = issuer.issue(userId, "customer@example.com", false, List.of("CUSTOMER"));

        serviceVerifiers.forEach(verifier ->
                assertEquals(userId, verifier.verify(oldToken).userId()));

        issuer.revokeAllSessions(userId);

        serviceVerifiers.forEach(verifier ->
                assertThrows(IllegalArgumentException.class, () -> verifier.verify(oldToken),
                        "every service instance must reject a token after the shared version increment"));

        String newToken = issuer.issue(userId, "customer@example.com", false, List.of("CUSTOMER"));
        serviceVerifiers.forEach(verifier ->
                assertEquals(userId, verifier.verify(newToken).userId()));
    }

    @Test
    void authenticationFiltersRejectRevokedTokensAcrossIndependentServices() throws Exception {
        String userId = "redis-filter-integration-user";
        String oldToken = issuer.issue(userId, "customer@example.com", false, List.of("CUSTOMER"));
        List<JwtAuthenticationFilter> filters = serviceVerifiers.stream()
                .map(JwtAuthenticationFilter::new)
                .toList();

        for (JwtAuthenticationFilter filter : filters) {
            assertFilterStatus(filter, oldToken, 200);
        }

        issuer.revokeAllSessions(userId);

        for (JwtAuthenticationFilter filter : filters) {
            assertFilterStatus(filter, oldToken, 401);
        }

        String newToken = issuer.issue(userId, "customer@example.com", false, List.of("CUSTOMER"));
        for (JwtAuthenticationFilter filter : filters) {
            assertFilterStatus(filter, newToken, 200);
        }
    }

    private static void assertFilterStatus(JwtAuthenticationFilter filter, String token, int expectedStatus)
            throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> { };

        try {
            filter.doFilter(request, response, chain);
            assertEquals(expectedStatus, response.getStatus());
            if (expectedStatus == 200) {
                assertNotNull(SecurityContextHolder.getContext().getAuthentication());
            } else {
                assertNull(SecurityContextHolder.getContext().getAuthentication());
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static LettuceConnectionFactory connectionFactory() {
        LettuceConnectionFactory factory = new LettuceConnectionFactory(
                REDIS.getHost(), REDIS.getMappedPort(6379));
        factory.afterPropertiesSet();
        return factory;
    }

    private static JwtTokenService tokenService(LettuceConnectionFactory connection) {
        StringRedisTemplate redis = new StringRedisTemplate(connection);
        redis.afterPropertiesSet();
        return new JwtTokenService(JWT_SECRET, "shopsphere-test", 900, redis);
    }
}
