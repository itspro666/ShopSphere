package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.payment.api.PaymentDtos.MockCompleteRequest;
import com.shopsphere.payment.api.PaymentDtos.VerifyRequest;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository repo;
    private final PaymentProvider provider;
    private final OutboxService outbox;
    private final ObjectMapper mapper;
    private final String mode;
    private final boolean mockEnabled;

    public PaymentService(
            PaymentRepository repo,
            PaymentProvider provider,
            OutboxService outbox,
            ObjectMapper mapper,
            @Value("${app.payment.provider:mock}") String mode,
            @Value("${app.payment.mock-enabled:false}") boolean mockEnabled
    ) {
        this.repo = repo;
        this.provider = provider;
        this.outbox = outbox;
        this.mapper = mapper;
        this.mode = mode;
        this.mockEnabled = mockEnabled;
    }

    @Transactional
    public Map<String, Object> verify(VerifyRequest request) {
        var user = CurrentUser.require();
        PaymentRecord payment = repo.findLockedByOrderIdAndUserId(request.orderId(), user.userId())
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));

        if (!"RAZORPAY".equals(payment.getMethod())
                || !request.razorpayOrderId().equals(payment.getProviderOrderId())) {
            throw new IllegalArgumentException("Payment reference mismatch");
        }

        if (!provider.verifyCheckoutSignature(
                payment.getProviderOrderId(), request.razorpayPaymentId(), request.razorpaySignature())) {
            throw new IllegalArgumentException("Payment signature is invalid");
        }

        // A retried client request must not create a second PaymentSucceeded event.
        if ("CAPTURED".equals(payment.getStatus())) {
            if (!request.razorpayPaymentId().equals(payment.getProviderPaymentId())) {
                throw new IllegalArgumentException("Payment was already captured with a different payment reference");
            }
            return capturedResponse(payment.getOrderId(), "Payment was already verified.");
        }

        if (!"PENDING".equals(payment.getStatus())) {
            throw new IllegalStateException("Payment is not in a verifiable pending state");
        }

        PaymentProvider.ProviderPayment providerPayment = provider.fetchPayment(request.razorpayPaymentId());
        long expectedAmount = payment.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP).longValueExact();

        if (!request.razorpayPaymentId().equals(providerPayment.id())
                || !"captured".equalsIgnoreCase(providerPayment.status())
                || !payment.getProviderOrderId().equals(providerPayment.orderId())
                || providerPayment.amount() != expectedAmount
                || !payment.getCurrency().equals(providerPayment.currency())) {
            throw new IllegalArgumentException(
                    "Provider has not confirmed a matching captured payment");
        }

        payment.captured(providerPayment.id());
        outbox.publishLater(
                KafkaTopics.PAYMENT_EVENTS,
                "PaymentSucceeded",
                payment.getOrderId(),
                Map.of("orderId", payment.getOrderId(), "paymentId", payment.getId()));

        return capturedResponse(payment.getOrderId(),
                "Payment verified. Order confirmation is processed asynchronously.");
    }

    @Transactional
    public Map<String, Object> completeMock(MockCompleteRequest request) {
        if (!"mock".equalsIgnoreCase(mode) || !mockEnabled) {
            throw new IllegalStateException("Mock payment is disabled");
        }

        var user = CurrentUser.require();
        PaymentRecord payment = repo.findLockedByOrderIdAndUserId(request.orderId(), user.userId())
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));

        if (!"RAZORPAY".equals(payment.getMethod()) || !"PENDING".equals(payment.getStatus())) {
            throw new IllegalArgumentException("No pending mock payment found");
        }

        payment.captured("mock_payment_" + UUID.randomUUID());
        outbox.publishLater(
                KafkaTopics.PAYMENT_EVENTS,
                "PaymentSucceeded",
                payment.getOrderId(),
                Map.of("orderId", payment.getOrderId(), "paymentId", payment.getId(), "mock", true));

        return Map.of("status", "CAPTURED_IN_DEVELOPMENT_ONLY", "orderId", payment.getOrderId());
    }

    @Transactional
    public void webhook(String rawBody, String signature) throws Exception {
        if (!provider.verifyWebhookSignature(rawBody, signature)) {
            throw new IllegalArgumentException("Invalid webhook signature");
        }

        JsonNode root = mapper.readTree(rawBody);
        String event = root.path("event").asText();
        if (!"payment.captured".equals(event) && !"payment.failed".equals(event)) {
            return;
        }

        JsonNode entity = root.path("payload").path("payment").path("entity");
        String providerPaymentId = entity.path("id").asText();
        String providerOrderId = entity.path("order_id").asText();
        if (providerOrderId.isBlank() || providerPaymentId.isBlank()) {
            throw new IllegalArgumentException("Webhook is missing its provider payment or order reference");
        }

        PaymentRecord payment = repo.findLockedByProviderOrderId(providerOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown provider order"));

        if ("payment.captured".equals(event)) {
            long expectedAmount = payment.getAmount().movePointRight(2)
                    .setScale(0, RoundingMode.HALF_UP).longValueExact();
            if (entity.path("amount").asLong(-1) != expectedAmount
                    || !payment.getCurrency().equals(entity.path("currency").asText())
                    || !"captured".equalsIgnoreCase(entity.path("status").asText())) {
                throw new IllegalArgumentException(
                        "Webhook payment amount, currency or status does not match the order");
            }

            if ("CAPTURED".equals(payment.getStatus())) {
                if (!providerPaymentId.equals(payment.getProviderPaymentId())) {
                    throw new IllegalArgumentException("Order was already captured with a different payment reference");
                }
                return;
            }

            payment.captured(providerPaymentId);
            outbox.publishLater(
                    KafkaTopics.PAYMENT_EVENTS,
                    "PaymentSucceeded",
                    payment.getOrderId(),
                    Map.of("orderId", payment.getOrderId(), "paymentId", payment.getId(), "source", "webhook"));
        } else if (!"CAPTURED".equals(payment.getStatus()) && !"FAILED".equals(payment.getStatus())) {
            payment.failed();
            outbox.publishLater(
                    KafkaTopics.PAYMENT_EVENTS,
                    "PaymentFailed",
                    payment.getOrderId(),
                    Map.of("orderId", payment.getOrderId(),
                            "reason", "Payment provider reported a failed payment", "source", "webhook"));
        }
    }

    private Map<String, Object> capturedResponse(String orderId, String message) {
        return Map.of("status", "CAPTURED", "orderId", orderId, "message", message);
    }
}
