package com.shopsphere.product.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Daily USD/INR reference rate client. A rate may be reused for up to 12 hours;
 * when the API is down, only an already-cached rate no older than four calendar
 * days is eligible for weekend/holiday operation.
 */
@Service
public class FrankfurterUsdInrRateProvider implements UsdInrRateProvider {
    private static final Duration CACHE_TTL = Duration.ofHours(12);
    private static final long MAX_RATE_AGE_DAYS = 4;

    private final String endpoint;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final HttpClient httpClient;
    private volatile UsdInrRate cachedRate;

    @Autowired
    public FrankfurterUsdInrRateProvider(
            ObjectMapper mapper,
            @Value("${app.currency.usd-inr-url:https://api.frankfurter.dev/v2/rate/USD/INR}") String endpoint
    ) {
        this(mapper, endpoint, Clock.systemUTC(), HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
    }

    FrankfurterUsdInrRateProvider(ObjectMapper mapper, String endpoint, Clock clock, HttpClient httpClient) {
        this.mapper = mapper;
        this.endpoint = endpoint;
        this.clock = clock;
        this.httpClient = httpClient;
    }

    @Override
    public UsdInrRate getLatestUsdInrRate() {
        Instant now = clock.instant();
        UsdInrRate current = cachedRate;
        if (isUsable(current, now) && Duration.between(current.fetchedAt(), now).compareTo(CACHE_TTL) < 0) {
            return current;
        }

        synchronized (this) {
            now = clock.instant();
            current = cachedRate;
            if (isUsable(current, now) && Duration.between(current.fetchedAt(), now).compareTo(CACHE_TTL) < 0) {
                return current;
            }
            try {
                UsdInrRate refreshed = fetchRate(now);
                cachedRate = refreshed;
                return refreshed;
            } catch (RuntimeException failure) {
                if (isUsable(current, now)) {
                    return current;
                }
                throw new IllegalStateException(
                        "USD-to-INR exchange rate is unavailable or too old. No USD products were imported.", failure);
            }
        }
    }

    private UsdInrRate fetchRate(Instant fetchedAt) {
        final HttpResponse<InputStream> response;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(6))
                    .header("Accept", "application/json")
                    .header("User-Agent", "ShopSphere-Product-Service/1.0")
                    .GET()
                    .build();
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException exception) {
            throw new IllegalStateException("Exchange-rate provider could not be reached.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Exchange-rate lookup was interrupted.", exception);
        }

        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Exchange-rate provider returned HTTP " + response.statusCode() + ".");
            }
            String contentType = response.headers().firstValue("Content-Type").orElse("").toLowerCase();
            if (!contentType.startsWith("application/json")) {
                throw new IllegalStateException("Exchange-rate provider returned a non-JSON response.");
            }
            byte[] responseBytes = body.readNBytes(32_769);
            if (responseBytes.length > 32_768) {
                throw new IllegalStateException("Exchange-rate provider response exceeded the size limit.");
            }
            JsonNode json = mapper.readTree(new String(responseBytes, StandardCharsets.UTF_8));
            String base = json.path("base").asText("");
            String quote = json.path("quote").asText("");
            if (!"USD".equalsIgnoreCase(base) || !"INR".equalsIgnoreCase(quote)) {
                throw new IllegalStateException("Exchange-rate provider returned an unexpected currency pair.");
            }
            BigDecimal rate = json.path("rate").decimalValue();
            LocalDate date = LocalDate.parse(json.path("date").asText());
            if (rate.signum() <= 0 || rate.compareTo(new BigDecimal("1000")) > 0) {
                throw new IllegalStateException("Exchange-rate provider returned an invalid USD/INR rate.");
            }
            UsdInrRate snapshot = new UsdInrRate(rate, date, fetchedAt, "Frankfurter");
            if (!isUsable(snapshot, fetchedAt)) {
                throw new IllegalStateException("Exchange-rate provider returned a stale or future-dated rate.");
            }
            return snapshot;
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof IllegalStateException illegalStateException) {
                throw illegalStateException;
            }
            throw new IllegalStateException("Exchange-rate provider returned invalid data.", exception);
        }
    }

    private boolean isUsable(UsdInrRate rate, Instant now) {
        if (rate == null) return false;
        LocalDate today = LocalDate.now(clock);
        return !rate.rateDate().isAfter(today)
                && !rate.rateDate().isBefore(today.minusDays(MAX_RATE_AGE_DAYS))
                && !rate.fetchedAt().isAfter(now);
    }
}
