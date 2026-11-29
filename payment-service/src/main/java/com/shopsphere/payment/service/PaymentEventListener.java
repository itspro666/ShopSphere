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

import java.util.Map;

@Component
public class PaymentEventListener {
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
        if (!claim(event)) return;

        switch (event.type()) {
            case "PaymentRequested" -> create(event);
            case "RefundRequested" -> refunds.executeLatePaymentRefund(
                    event.payload().path("orderId").asText(event.aggregateId()));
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
    }

    private boolean claim(EventEnvelope event) {
        return processed.claim(event.eventId()) == 1;
    }

    private void notifyOrder(EventEnvelope event) {
        String email = event.payload().path("userEmail").asText("");
        if (email.isBlank()) return;
        String order = event.payload().path("orderId").asText(event.aggregateId());
        boolean confirmed = "OrderConfirmed".equals(event.type());
        String subject = "Order " + order + (confirmed ? " confirmed" : " cancelled");
        String detail = "Order " + order + " status: " + (confirmed ? "confirmed" : "cancelled")
                + ". " + event.payload().path("reason").asText("");
        notifications.enqueue(email, subject, detail);
    }

    private void create(EventEnvelope event) {
        String orderId = event.aggregateId();
        if (refunds.paymentExists(orderId)) return;
        JsonNode payload = event.payload();
        String method = payload.path("paymentMethod").asText();
        PaymentRecord payment = new PaymentRecord(orderId, payload.path("userId").asText(),
                payload.path("userEmail").asText(), method,
                new java.math.BigDecimal(payload.path("amount").asText()),
                payload.path("currency").asText("INR"));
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
