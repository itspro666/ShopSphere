package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.time.Duration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "razorpay")
public class RazorpayPaymentProvider implements PaymentProvider {
    private final RestClient client;
    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;

    public RazorpayPaymentProvider(
            @Value("${app.payment.razorpay.key-id}") String keyId,
            @Value("${app.payment.razorpay.key-secret}") String keySecret,
            @Value("${app.payment.razorpay.webhook-secret}") String webhookSecret) {
        if (keyId.isBlank() || keySecret.length() < 16 || webhookSecret.length() < 16) {
            throw new IllegalArgumentException("Razorpay key and webhook secrets must be configured in Razorpay mode");
        }
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().baseUrl("https://api.razorpay.com/v1")
                .requestFactory(requestFactory).build();
    }

    private RestClient.RequestHeadersSpec<?> auth(RestClient.RequestHeadersSpec<?> spec) {
        spec.headers(h -> h.setBasicAuth(keyId, keySecret));
        return spec;
    }

    public ProviderOrder createOrder(String orderId, BigDecimal amount, String currency) {
        long paise = amount.multiply(new BigDecimal("100"))
                .setScale(0, RoundingMode.HALF_UP).longValueExact();

        // Razorpay documents receipt as a unique merchant reference. Look it up
        // before creating so a Kafka redelivery can recover an order created just
        // before a process/database failure instead of creating another checkout.
        ProviderOrder existing = findOrderByReceipt(orderId, paise, currency);
        if (existing != null) return existing;

        try {
            JsonNode created = auth(client.post().uri("/orders")
                    .body(Map.of("amount", paise, "currency", currency, "receipt", orderId,
                            "notes", Map.of("shopsphere_order_id", orderId))))
                    .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> {
                        throw new IllegalStateException(
                                "Payment provider order creation failed: HTTP " + res.getStatusCode());
                    }).body(JsonNode.class);
            return parseOrder(created, orderId, paise, currency);
        } catch (RuntimeException creationFailure) {
            // The provider may have created the order even when the HTTP response
            // was lost. Resolve by the same receipt before allowing the listener to
            // treat the initiation as failed.
            try {
                ProviderOrder recovered = findOrderByReceipt(orderId, paise, currency);
                if (recovered != null) return recovered;
            } catch (RuntimeException lookupFailure) {
                creationFailure.addSuppressed(lookupFailure);
            }
            throw creationFailure;
        }
    }

    private ProviderOrder findOrderByReceipt(String receipt, long expectedAmount, String expectedCurrency) {
        JsonNode root = auth(client.get().uri(uriBuilder -> uriBuilder.path("/orders")
                        .queryParam("receipt", receipt).queryParam("count", 2).build()))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new IllegalStateException(
                            "Payment provider order lookup failed: HTTP " + res.getStatusCode());
                }).body(JsonNode.class);
        if (root == null || !root.path("items").isArray()) {
            throw new IllegalStateException("Payment provider returned an invalid order lookup response");
        }

        JsonNode items = root.path("items");
        if (items.size() > 1) {
            throw new IllegalStateException(
                    "Multiple provider orders match the payment receipt; manual reconciliation is required");
        }
        if (items.isEmpty()) return null;
        return parseOrder(items.get(0), receipt, expectedAmount, expectedCurrency);
    }

    private ProviderOrder parseOrder(JsonNode order, String expectedReceipt,
                                     long expectedAmount, String expectedCurrency) {
        String id = order == null ? "" : order.path("id").asText("");
        String receipt = order == null ? "" : order.path("receipt").asText("");
        long amount = order == null ? -1 : order.path("amount").asLong(-1);
        String currency = order == null ? "" : order.path("currency").asText("");
        if (id.isBlank() || !expectedReceipt.equals(receipt)
                || amount != expectedAmount || !expectedCurrency.equals(currency)) {
            throw new IllegalStateException(
                    "Payment provider order does not match the expected receipt, amount, and currency");
        }
        return new ProviderOrder(id);
    }

    public boolean verifyCheckoutSignature(String providerOrderId, String paymentId, String signature) {
        return SignatureSupport.equal(SignatureSupport.hmac(keySecret, providerOrderId + "|" + paymentId), signature);
    }

    public ProviderPayment fetchPayment(String paymentId) {
        JsonNode j = auth(client.get().uri("/payments/{id}", paymentId)).retrieve().body(JsonNode.class);
        if (j == null || !j.isObject()) {
            throw new IllegalStateException("Payment provider returned an empty payment response");
        }
        String id = j.path("id").asText("");
        String orderId = j.path("order_id").asText("");
        String status = j.path("status").asText("");
        long amount = j.path("amount").asLong(-1);
        String currency = j.path("currency").asText("");
        if (id.isBlank() || orderId.isBlank() || status.isBlank() || amount <= 0 || currency.isBlank()) {
            throw new IllegalStateException("Payment provider returned incomplete payment details");
        }
        return new ProviderPayment(id, orderId, status, amount, currency);
    }

    public java.util.List<ProviderPayment> fetchPaymentsForOrder(String providerOrderId) {
        JsonNode root = auth(client.get().uri("/orders/{id}/payments?count=100", providerOrderId))
                .retrieve().body(JsonNode.class);
        if (root == null) {
            throw new IllegalStateException("Payment provider returned an empty order payment response");
        }
        JsonNode items = root.path("items");
        if (!items.isArray()) {
            throw new IllegalStateException("Payment provider returned an invalid order payment list");
        }
        if (items.size() >= 100) {
            throw new IllegalStateException("Provider returned the maximum payment-attempt page; manual paginated reconciliation is required");
        }
        java.util.List<ProviderPayment> payments = new java.util.ArrayList<>();
        for (JsonNode item : items) {
            payments.add(new ProviderPayment(item.path("id").asText(),
                    item.path("order_id").asText(), item.path("status").asText(),
                    item.path("amount").asLong(), item.path("currency").asText()));
        }
        return java.util.List.copyOf(payments);
    }

    public ProviderRefund refund(String paymentId, long amountMinor, String idempotencyKey, String receipt, String currency) {
        JsonNode j = auth(client.post().uri("/payments/{id}/refund", paymentId)
                .header("X-Refund-Idempotency", idempotencyKey)
                .body(Map.of("amount", amountMinor, "receipt", receipt)))
                .retrieve().onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new IllegalStateException("Payment refund request failed: HTTP " + res.getStatusCode());
                }).body(JsonNode.class);
        if (j == null || !j.isObject()) {
            throw new IllegalStateException("Payment provider returned an empty refund response");
        }
        return new ProviderRefund(j.path("id").asText(""), j.path("status").asText(""),
                j.path("payment_id").asText(""), j.path("amount").asLong(-1),
                j.path("currency").asText(""), j.path("receipt").asText(""));
    }

    public java.util.List<ProviderRefund> fetchRefundsForPayment(String paymentId) {
        JsonNode root = auth(client.get().uri("/payments/{id}/refunds?count=100&skip=0", paymentId))
                .retrieve().body(JsonNode.class);
        if (root == null || !root.path("items").isArray()) {
            throw new IllegalStateException("Payment provider returned an invalid refund collection");
        }
        JsonNode items = root.path("items");
        if (items.size() >= 100) {
            throw new IllegalStateException("Provider returned a full refund page; manual paginated reconciliation is required");
        }
        java.util.List<ProviderRefund> refunds = new java.util.ArrayList<>();
        for (JsonNode item : items) {
            refunds.add(new ProviderRefund(item.path("id").asText(), item.path("status").asText(),
                    item.path("payment_id").asText(), item.path("amount").asLong(),
                    item.path("currency").asText(), item.path("receipt").asText("")));
        }
        return java.util.List.copyOf(refunds);
    }

    public ProviderRefund fetchRefund(String refundId) {
        JsonNode j = auth(client.get().uri("/refunds/{id}", refundId)).retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new IllegalStateException("Payment provider refund lookup failed: HTTP " + res.getStatusCode());
                }).body(JsonNode.class);
        if (j == null || !j.isObject()) {
            throw new IllegalStateException("Payment provider returned an empty refund lookup response");
        }
        return new ProviderRefund(j.path("id").asText(""), j.path("status").asText(""),
                j.path("payment_id").asText(""), j.path("amount").asLong(-1),
                j.path("currency").asText(""), j.path("receipt").asText(""));
    }

    public boolean verifyWebhookSignature(String raw, String signature) {
        return SignatureSupport.equal(SignatureSupport.hmac(webhookSecret, raw), signature);
    }

    public String keyId() { return keyId; }
}
