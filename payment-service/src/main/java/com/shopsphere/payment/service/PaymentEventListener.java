package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.EventEnvelope;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.domain.PaymentRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

@Component
public class PaymentEventListener {
    private static final Set<String> ORDER_TOPIC_EVENT_TYPES = Set.of(
            "OrderPlaced", "PaymentRequested", "RefundRequested", "OrderConfirmed", "OrderCancelled");
    private final ObjectMapper mapper;
    private final ProcessedEventRepository processed;
    private final RefundExecutionService refunds;
    private final OutboxService outbox;
    private final PaymentProvider provider;
    private final NotificationOutboxService notifications;

    public PaymentEventListener(ObjectMapper mapper, ProcessedEventRepository processed,
                                RefundExecutionService refunds, OutboxService outbox,
                                PaymentProvider provider, NotificationOutboxService notifications) {
        this.mapper = mapper;
        this.processed = processed;
        this.refunds = refunds;
        this.outbox = outbox;
        this.provider = provider;
        this.notifications = notifications;
    }

    @KafkaListener(topics = KafkaTopics.ORDER_EVENTS, groupId = "payment-service-events-v1")
    @Transactional
    public void onOrderEvent(String raw) throws Exception {
        EventEnvelope event = mapper.readValue(raw, EventEnvelope.class);
        validateEnvelope(event);
        if (!ORDER_TOPIC_EVENT_TYPES.contains(event.type())) {
            throw new IllegalArgumentException("Unsupported event type on order-events topic: " + event.type());
        }
        // OrderPlaced is a valid order-domain event, but payment processing starts
        // only after inventory has been reserved and PaymentRequested is emitted.
        if ("OrderPlaced".equals(event.type())) return;
        validateAggregateReference(event);
        if (!claim(event)) return;

        switch (event.type()) {
            case "PaymentRequested" -> create(event);
            case "RefundRequested" -> refunds.executeLatePaymentRefund(event.aggregateId());
            case "OrderConfirmed", "OrderCancelled" -> notifyOrder(event);
            default -> { }
        }
    }

    private void validateEnvelope(EventEnvelope event) {
        if (event == null || event.eventId() == null || event.eventId().isBlank()
                || event.eventId().length() > 36 || event.aggregateId() == null
                || event.aggregateId().isBlank() || event.aggregateId().length() > 100
                || event.type() == null || event.type().isBlank() || event.type().length() > 80
                || event.payload() == null || !event.payload().isObject()) {
            throw new IllegalArgumentException("Event envelope is missing a valid ID, type, aggregate, or object payload");
        }
        event.requireSupportedSchemaVersion();
    }

    private void validateAggregateReference(EventEnvelope event) {
        if (!"PaymentRequested".equals(event.type())
                && !"RefundRequested".equals(event.type())
                && !"OrderConfirmed".equals(event.type())
                && !"OrderCancelled".equals(event.type())) {
            return;
        }
        String payloadOrderId = event.payload().path("orderId").asText("");
        if (payloadOrderId.isBlank() || payloadOrderId.length() > 36
                || !event.aggregateId().equals(payloadOrderId)) {
            throw new IllegalArgumentException(
                    "Order event aggregate ID must exactly match its payload orderId");
        }
        if ("OrderConfirmed".equals(event.type()) || "OrderCancelled".equals(event.type())) {
            String email = event.payload().path("userEmail").asText("");
            if (email.isBlank() || email.length() > 190) {
                throw new IllegalArgumentException("Order notification event requires a valid customer email");
            }
        }
    }

    private boolean claim(EventEnvelope event) {
        return processed.claim(event.eventId()) == 1;
    }

    private void notifyOrder(EventEnvelope event) {
        String email = event.payload().path("userEmail").asText("");
        if (email.isBlank()) throw new IllegalArgumentException("Order notification email is missing");
        String order = event.aggregateId();
        boolean confirmed = "OrderConfirmed".equals(event.type());
        String subject = "Order " + order + (confirmed ? " confirmed" : " cancelled");
        String detail = "Order " + order + " status: " + (confirmed ? "confirmed" : "cancelled")
                + ". " + event.payload().path("reason").asText("");
        notifications.enqueue(email, subject, detail);
    }

    private void create(EventEnvelope event) {
        String orderId = event.aggregateId();
        JsonNode payload = event.payload();
        String payloadOrderId = payload.path("orderId").asText("");
        String userId = payload.path("userId").asText("");
        String userEmail = payload.path("userEmail").asText("");
        String method = payload.path("paymentMethod").asText("");
        String currency = payload.path("currency").asText("");
        String amountText = payload.path("amount").asText("");

        if (!orderId.equals(payloadOrderId) || userId.isBlank() || userId.length() > 36
                || userEmail.isBlank() || userEmail.length() > 190
                || !("COD".equals(method) || "RAZORPAY".equals(method))
                || !"INR".equals(currency)) {
            throw new IllegalArgumentException("PaymentRequested event contains invalid order, customer, method, or currency details");
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(amountText);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("PaymentRequested event contains an invalid amount", exception);
        }
        if (amount.signum() <= 0 || amount.compareTo(new BigDecimal("9999999999.99")) > 0
                || amount.scale() > 2) {
            throw new IllegalArgumentException("PaymentRequested amount is outside the supported range");
        }

        if (refunds.paymentExists(orderId)) return;
        PaymentRecord payment = new PaymentRecord(orderId, userId, userEmail, method, amount, currency);
        refunds.savePayment(payment);

        if ("COD".equals(method)) {
            payment.codPending();
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentAuthorized", orderId,
                    Map.of("orderId", orderId, "status", "COD_PENDING"));
            return;
        }

        // Persist a durable checkout command. Provider I/O is performed by a
        // separate consumer outside this listener's database transaction.
        outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentCheckoutRequested", orderId,
                Map.of("orderId", orderId));
    }
}
