package com.shopsphere.product.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class FrankfurterUsdInrRateProviderTest {
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void retrievesAndCachesOneUsdInrSnapshot() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        startServer(exchange -> {
            requests.incrementAndGet();
            byte[] response = "{\"date\":\"2026-11-06\",\"base\":\"USD\",\"quote\":\"INR\",\"rate\":94.25}"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var body = exchange.getResponseBody()) { body.write(response); }
        });
        var provider = provider();

        var first = provider.getLatestUsdInrRate();
        var second = provider.getLatestUsdInrRate();

        assertEquals(new java.math.BigDecimal("94.25"), first.rate());
        assertEquals(LocalDate.parse("2026-11-06"), first.rateDate());
        assertSame(first, second);
        assertEquals(1, requests.get());
    }

    @Test
    void rejectsStaleUsdInrRateResponses() throws Exception {
        startServer(exchange -> {
            byte[] response = "{\"date\":\"2026-11-01\",\"base\":\"USD\",\"quote\":\"INR\",\"rate\":94.25}"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var body = exchange.getResponseBody()) { body.write(response); }
        });

        assertThrows(IllegalStateException.class, () -> provider().getLatestUsdInrRate());
    }

    @Test
    void rejectsUnexpectedCurrencyPair() throws Exception {
        startServer(exchange -> {
            byte[] response = "{\"date\":\"2026-11-06\",\"base\":\"EUR\",\"quote\":\"INR\",\"rate\":94.25}"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var body = exchange.getResponseBody()) { body.write(response); }
        });
        assertThrows(IllegalStateException.class, () -> provider().getLatestUsdInrRate());
    }

    @Test
    void rejectsProviderFailureWhenNoCachedRateExists() throws Exception {
        startServer(exchange -> {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        assertThrows(IllegalStateException.class, () -> provider().getLatestUsdInrRate());
    }

    private FrankfurterUsdInrRateProvider provider() {
        Instant instant = Instant.parse("2026-11-08T06:00:00Z");
        return new FrankfurterUsdInrRateProvider(new ObjectMapper(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v2/rate/USD/INR",
                Clock.fixed(instant, ZoneOffset.UTC),
                java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NEVER).build());
    }

    private void startServer(com.sun.net.httpserver.HttpHandler handler) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v2/rate/USD/INR", handler);
        server.start();
    }
}
