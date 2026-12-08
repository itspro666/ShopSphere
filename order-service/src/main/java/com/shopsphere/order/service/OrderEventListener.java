package com.shopsphere.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.EventEnvelope;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.order.domain.CustomerOrder;
import com.shopsphere.order.repo.OrderRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;

@Component
public class OrderEventListener {
    private static final Set<String> INVENTORY_EVENT_TYPES = Set.of(
            "InventoryReserved", "InventoryRejected", "InventoryReservationExpired");
    private static final Set<String> PAYMENT_EVENT_TYPES = Set.of(
            "PaymentInitiated", "PaymentAuthorized", "PaymentSucceeded", "PaymentFailed");
    private final ObjectMapper mapper;
    private final ProcessedEventRepository processed;
    private final OrderRepository orders;
    private final OutboxService outbox;

    public OrderEventListener(ObjectMapper mapper, ProcessedEventRepository processed,
                              OrderRepository orders, OutboxService outbox) {
        this.mapper = mapper;
        this.processed = processed;
        this.orders = orders;
        this.outbox = outbox;
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_EVENTS, groupId = "order-inventory-events-v1")
    @Transactional
    public void inventory(String raw) throws Exception {
        handle(mapper.readValue(raw, EventEnvelope.class), INVENTORY_EVENT_TYPES);
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_EVENTS, groupId = "order-payment-events-v1")
    @Transactional
    public void payment(String raw) throws Exception {
        handle(mapper.readValue(raw, EventEnvelope.class), PAYMENT_EVENT_TYPES);
    }

    private void handle(EventEnvelope event, Set<String> allowedTypes) {
        validateEnvelope(event);
        if (!allowedTypes.contains(event.type())) {
            throw new IllegalArgumentException("Unsupported event type for this Kafka topic: " + event.type());
        }
        validateEventPayload(event);
        if (!claim(event)) return;

        // Do not commit the processed-event claim when its aggregate is absent.
        // Throwing rolls the claim back with this transaction so Kafka retry/DLT
        // handling can preserve the event for investigation instead of losing it.
        CustomerOrder order = orders.findLockedById(event.aggregateId())
                .orElseThrow(() -> new IllegalStateException(
                        "Order aggregate not found for event " + event.eventId()));
        validatePaymentMethodForEvent(event, order);

        switch (event.type()) {
            case "InventoryReserved" -> {
                if ("PENDING_INVENTORY".equals(order.getStatus())) {
                    order.paymentPending();
                    outbox.publishLater(KafkaTopics.ORDER_EVENTS, "PaymentRequested", order.getId(),
                            Map.of("orderId", order.getId(), "userId", order.getUserId(),
                                    "userEmail", order.getUserEmail(), "amount", order.getTotalAmount(),
                                    "currency", order.getCurrency(), "paymentMethod", order.getPaymentMethod()));
                }
            }
            case "InventoryRejected" -> {
                if ("PENDING_INVENTORY".equals(order.getStatus())) {
                    String reason = event.payload().path("reason").asText("Inventory unavailable");
                    order.cancel(reason);
                    publishCancellation(order, reason);
                }
            }
            case "InventoryReservationExpired" -> handleReservationExpiry(order);
            case "PaymentInitiated" -> {
                validatePaymentInitiatedAgainstOrder(event, order);
                if ("PAYMENT_PENDING".equals(order.getStatus())) {
                    order.awaitingPayment(event.payload().path("providerOrderId").asText(),
                            event.payload().path("keyId").asText());
                }
            }
            case "PaymentAuthorized" -> {
                if ("PAYMENT_PENDING".equals(order.getStatus())) {
                    order.codConfirmed();
                    publishConfirmation(order);
                }
            }
            case "PaymentSucceeded" -> {
                if ("PAYMENT_PENDING".equals(order.getStatus()) ||
                        "AWAITING_PAYMENT".equals(order.getStatus())) {
                    order.confirm();
                    publishConfirmation(order);
                }
                // A late success must never resurrect a cancelled order. Request a
                // durable payment-side compensation instead; the payment consumer
                // performs the provider refund with a stable idempotency key.
                else if ("CANCELLED".equals(order.getStatus())) {
                    outbox.publishLater(KafkaTopics.ORDER_EVENTS, "RefundRequested", order.getId(),
                            Map.of("orderId", order.getId(),
                                    "reason", "Payment was captured after the order was cancelled"));
                }
            }
            case "PaymentFailed" -> {
                if ("PAYMENT_PENDING".equals(order.getStatus()) ||
                        "AWAITING_PAYMENT".equals(order.getStatus())) {
                    String reason = event.payload().path("reason").asText("Payment failed");
                    order.cancel(reason);
                    publishCancellation(order, reason);
                }
            }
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

    private void validateEventPayload(EventEnvelope event) {
        switch (event.type()) {
            case "InventoryReserved", "InventoryRejected", "InventoryReservationExpired",
                    "PaymentInitiated", "PaymentAuthorized", "PaymentSucceeded", "PaymentFailed" -> {
                String payloadOrderId = event.payload().path("orderId").asText("");
                if (payloadOrderId.isBlank() || payloadOrderId.length() > 36
                        || !event.aggregateId().equals(payloadOrderId)) {
                    throw new IllegalArgumentException(
                            "Order event aggregate ID must exactly match its payload orderId");
                }
            }
            default -> throw new IllegalArgumentException("Unsupported order event type: " + event.type());
        }

        if ("PaymentInitiated".equals(event.type())) {
            String providerOrderId = event.payload().path("providerOrderId").asText("");
            String keyId = event.payload().path("keyId").asText("");
            String currency = event.payload().path("currency").asText("");
            String amount = event.payload().path("amount").asText("");
            if (providerOrderId.isBlank() || providerOrderId.length() > 100
                    || keyId.isBlank() || keyId.length() > 100
                    || !"INR".equals(currency) || amount.isBlank()) {
                throw new IllegalArgumentException("PaymentInitiated event is missing valid checkout references");
            }
            try {
                java.math.BigDecimal parsed = new java.math.BigDecimal(amount);
                if (parsed.signum() <= 0 || parsed.scale() > 2
                        || parsed.compareTo(new java.math.BigDecimal("9999999999.99")) > 0) {
                    throw new IllegalArgumentException("PaymentInitiated amount is outside the supported range");
                }
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("PaymentInitiated amount is invalid", exception);
            }
        } else if ("PaymentSucceeded".equals(event.type())) {
            String paymentId = event.payload().path("paymentId").asText("");
            if (paymentId.isBlank() || paymentId.length() > 36) {
                throw new IllegalArgumentException("PaymentSucceeded event requires a valid payment ID");
            }
        }
    }

    private void validatePaymentMethodForEvent(EventEnvelope event, CustomerOrder order) {
        if ("PaymentAuthorized".equals(event.type())
                && !"COD".equals(order.getPaymentMethod())) {
            throw new IllegalArgumentException("PaymentAuthorized is valid only for COD orders");
        }
        if (("PaymentInitiated".equals(event.type())
                || "PaymentSucceeded".equals(event.type())
                || "PaymentFailed".equals(event.type()))
                && !"RAZORPAY".equals(order.getPaymentMethod())) {
            throw new IllegalArgumentException("Online payment events are valid only for Razorpay orders");
        }
    }

    private void validatePaymentInitiatedAgainstOrder(EventEnvelope event, CustomerOrder order) {
        java.math.BigDecimal eventAmount = new java.math.BigDecimal(
                event.payload().path("amount").asText());
        String eventCurrency = event.payload().path("currency").asText();
        if (eventAmount.compareTo(order.getTotalAmount()) != 0
                || !order.getCurrency().equals(eventCurrency)
                || !"RAZORPAY".equals(order.getPaymentMethod())) {
            throw new IllegalArgumentException(
                    "PaymentInitiated amount, currency, or method does not match the order");
        }
    }

    private boolean claim(EventEnvelope event) {
        return processed.claim(event.eventId()) == 1;
    }

    private void handleReservationExpiry(CustomerOrder order) {
        String status = order.getStatus();
        if ("PAYMENT_PENDING".equals(status) || "AWAITING_PAYMENT".equals(status)) {
            String reason = "Payment window expired";
            order.cancel(reason);
            publishCancellation(order, reason);
        } else if ("CONFIRMED".equals(status)) {
            // Payment won the race. Its transaction already emitted the canonical
            // OrderConfirmed event; publishing another one here could duplicate
            // downstream notification and other confirmation side effects.
            // Product Service will finalize the reservation from that original event.
        } else if ("CANCELLED".equals(status)) {
            // Ensure Product Service receives the release command even if an earlier
            // cancellation event was delayed or failed independently.
            publishCancellation(order, order.getFailureReason() == null ? "Order cancelled" : order.getFailureReason());
        }
    }

    private void publishConfirmation(CustomerOrder order) {
        outbox.publishLater(KafkaTopics.ORDER_EVENTS, "OrderConfirmed", order.getId(),
                Map.of("orderId", order.getId(), "userEmail", order.getUserEmail(),
                        "totalAmount", order.getTotalAmount().toPlainString(),
                        "paymentMethod", order.getPaymentMethod()));
    }

    private void publishCancellation(CustomerOrder order, String reason) {
        outbox.publishLater(KafkaTopics.ORDER_EVENTS, "OrderCancelled", order.getId(),
                Map.of("orderId", order.getId(), "userEmail", order.getUserEmail(), "reason", reason));
    }
}
