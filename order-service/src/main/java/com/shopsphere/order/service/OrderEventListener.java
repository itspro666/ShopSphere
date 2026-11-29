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

@Component
public class OrderEventListener {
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
        handle(mapper.readValue(raw, EventEnvelope.class));
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_EVENTS, groupId = "order-payment-events-v1")
    @Transactional
    public void payment(String raw) throws Exception {
        handle(mapper.readValue(raw, EventEnvelope.class));
    }

    private void handle(EventEnvelope event) {
        validateEnvelope(event);
        if (!claim(event)) return;

        // Do not commit the processed-event claim when its aggregate is absent.
        // Throwing rolls the claim back with this transaction so Kafka retry/DLT
        // handling can preserve the event for investigation instead of losing it.
        CustomerOrder order = orders.findLockedById(event.aggregateId())
                .orElseThrow(() -> new IllegalStateException(
                        "Order aggregate not found for event " + event.eventId()));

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
            // Payment won the race. Tell Product Service to finalize the reservation.
            publishConfirmation(order);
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
