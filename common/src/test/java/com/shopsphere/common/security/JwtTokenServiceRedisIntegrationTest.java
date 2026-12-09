package com.shopsphere.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
class JwtTokenServiceRedisIntegrationTest {
    private static final String JWT_SECRET =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379)
            .withCommand("redis-server", "--appendonly", "yes", "--appendfsync", "always");

    private LettuceConnectionFactory issuerConnection;
    private LettuceConnectionFactory verifierConnection;
    private JwtTokenService issuer;
    private JwtTokenService verifier;

    @BeforeEach
    void connectIndependentServiceClientsToSharedRedis() {
        issuerConnection = connectionFactory();
        verifierConnection = connectionFactory();
        issuer = tokenService(issuerConnection);
        verifier = tokenService(verifierConnection);
    }

    @AfterEach
    void closeRedisConnections() {
        if (issuerConnection != null) issuerConnection.destroy();
        if (verifierConnection != null) verifierConnection.destroy();
    }

    @Test
    void passwordRevocationIsVisibleAcrossIndependentServiceRedisConnections() {
        String userId = "redis-integration-user";
        String oldToken = issuer.issue(userId, "customer@example.com", false, List.of("CUSTOMER"));

        assertEquals(userId, verifier.verify(oldToken).userId());

        issuer.revokeAllSessions(userId);

        assertThrows(IllegalArgumentException.class, () -> verifier.verify(oldToken),
                "a second service instance must reject a token immediately after shared version increment");

        String newToken = issuer.issue(userId, "customer@example.com", false, List.of("CUSTOMER"));
        assertEquals(userId, verifier.verify(newToken).userId());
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
