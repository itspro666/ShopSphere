package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.EventEnvelope;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEvent;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

@Component
public class PaymentEventListener {
    private final ObjectMapper mapper;
    private final ProcessedEventRepository processed;
    private final PaymentRepository payments;
    private final OutboxService outbox;
    private final PaymentProvider provider;
    private final OrderEmailNotifier notifier;

    public PaymentEventListener(ObjectMapper mapper, ProcessedEventRepository processed,
                                PaymentRepository payments, OutboxService outbox,
                                PaymentProvider provider, OrderEmailNotifier notifier) {
        this.mapper = mapper;
        this.processed = processed;
        this.payments = payments;
        this.outbox = outbox;
        this.provider = provider;
        this.notifier = notifier;
    }

    @KafkaListener(topics = KafkaTopics.ORDER_EVENTS, groupId = "payment-service-events-v1")
    @Transactional
    public void onOrderEvent(String raw) throws Exception {
        EventEnvelope event = mapper.readValue(raw, EventEnvelope.class);
        if (processed.existsById(event.eventId())) return;

        switch (event.type()) {
            case "PaymentRequested" -> create(event);
            case "RefundRequested" -> refundLatePayment(event);
            case "OrderConfirmed", "OrderCancelled" -> notifyOrder(event);
            default -> { }
        }
        processed.save(new ProcessedEvent(event.eventId()));
    }

    private void notifyOrder(EventEnvelope event) {
        String email = event.payload().path("userEmail").asText("");
        if (email.isBlank()) return;
        String order = event.payload().path("orderId").asText(event.aggregateId());
        boolean confirmed = "OrderConfirmed".equals(event.type());
        String subject = "Order " + order + (confirmed ? " confirmed" : " cancelled");
        String detail = "Order " + order + " status: " + (confirmed ? "confirmed" : "cancelled")
                + ". " + event.payload().path("reason").asText("");
        notifier.notify(email, subject, detail);
    }

    private void create(EventEnvelope event) {
        String orderId = event.aggregateId();
        if (payments.findByOrderId(orderId).isPresent()) return;
        JsonNode payload = event.payload();
        String method = payload.path("paymentMethod").asText();
        PaymentRecord payment = new PaymentRecord(orderId, payload.path("userId").asText(),
                payload.path("userEmail").asText(), method,
                new java.math.BigDecimal(payload.path("amount").asText()),
                payload.path("currency").asText("INR"));
        payments.save(payment);

        if ("COD".equals(method)) {
            payment.codPending();
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentAuthorized", orderId,
                    Map.of("orderId", orderId, "status", "COD_PENDING"));
            return;
        }

        try {
            PaymentProvider.ProviderOrder created =
                    provider.createOrder(orderId, payment.getAmount(), payment.getCurrency());
            payment.providerOrder(created.id());
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentInitiated", orderId,
                    Map.of("orderId", orderId, "providerOrderId", created.id(), "keyId", provider.keyId(),
                            "amount", payment.getAmount().toPlainString(), "currency", payment.getCurrency()));
        } catch (Exception ex) {
            payment.failed();
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentFailed", orderId,
                    Map.of("orderId", orderId, "reason", "Payment provider could not create checkout order"));
        }
    }

    private void refundLatePayment(EventEnvelope event) {
        String orderId = event.payload().path("orderId").asText(event.aggregateId());
        PaymentRecord payment = payments.findLockedByOrderId(orderId)
                .orElseThrow(() -> new IllegalStateException("Refund requested before payment record exists"));

        if ("SUBMITTED".equals(payment.getRefundStatus()) || "PROCESSED".equals(payment.getRefundStatus())) {
            return;
        }
        if (!"CAPTURED".equals(payment.getStatus()) || payment.getProviderPaymentId() == null) {
            throw new IllegalStateException("Late-payment refund requested for a payment that is not captured");
        }

        // Stable across Kafka redelivery and process restarts. Razorpay requires the
        // same key and identical amount when retrying an uncertain refund request.
        String idempotencyKey = UUID.nameUUIDFromBytes(
                ("shopsphere-late-refund:" + orderId).getBytes(StandardCharsets.UTF_8)).toString();
        payment.beginRefund(idempotencyKey);

        long amountMinor = payment.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        PaymentProvider.ProviderRefund refund = provider.refund(
                payment.getProviderPaymentId(), amountMinor, idempotencyKey, "lr-" + orderId);

        if (refund.id() == null || refund.id().isBlank()
                || !payment.getProviderPaymentId().equals(refund.paymentId())
                || refund.amount() != amountMinor) {
            throw new IllegalStateException("Payment provider returned a mismatched refund response");
        }

        String refundStatus = refund.status() == null ? "" : refund.status().toLowerCase();
        if ("processed".equals(refundStatus)) {
            payment.refundSubmitted(refund.id());
            payment.refundProcessed(refund.id());
        } else if ("pending".equals(refundStatus)) {
            payment.refundSubmitted(refund.id());
        } else if ("failed".equals(refundStatus)) {
            payment.refundSubmitted(refund.id());
            payment.refundFailed(refund.id());
        } else {
            throw new IllegalStateException("Payment provider returned an unsupported refund status");
        }

        outbox.publishLater(KafkaTopics.PAYMENT_EVENTS,
                "processed".equals(refundStatus) ? "RefundProcessed"
                        : "failed".equals(refundStatus) ? "RefundFailed" : "RefundSubmitted",
                orderId, Map.of("orderId", orderId, "paymentId", payment.getId(),
                        "providerRefundId", refund.id(), "status", refundStatus,
                        "amount", payment.getAmount().toPlainString(),
                        "currency", payment.getCurrency()));
    }
}
