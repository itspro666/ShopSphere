package com.shopsphere.product.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.EventEnvelope;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.product.domain.InventoryReservation;
import com.shopsphere.product.domain.Product;
import com.shopsphere.product.repo.InventoryReservationRepository;
import com.shopsphere.product.repo.ProductRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Component
public class InventoryEventListener {
    private static final Set<String> ORDER_EVENT_TYPES = Set.of(
            "OrderPlaced", "OrderConfirmed", "OrderCancelled");
    private final ObjectMapper mapper;
    private final ProcessedEventRepository processed;
    private final ProductRepository products;
    private final InventoryReservationRepository reservations;
    private final OutboxService outbox;
    private final CatalogCacheInvalidator cacheInvalidator;

    public InventoryEventListener(ObjectMapper mapper, ProcessedEventRepository processed,
                                  ProductRepository products, InventoryReservationRepository reservations,
                                  OutboxService outbox, CatalogCacheInvalidator cacheInvalidator) {
        this.mapper = mapper;
        this.processed = processed;
        this.products = products;
        this.reservations = reservations;
        this.outbox = outbox;
        this.cacheInvalidator = cacheInvalidator;
    }

    @KafkaListener(topics = KafkaTopics.ORDER_EVENTS, groupId = "product-inventory-v1")
    @Transactional
    public void onOrderEvent(String raw) throws Exception {
        EventEnvelope event = mapper.readValue(raw, EventEnvelope.class);
        validateEnvelope(event);
        if (!ORDER_EVENT_TYPES.contains(event.type())) {
            throw new IllegalArgumentException("Unsupported event type on order-events topic: " + event.type());
        }
        validateAggregateReference(event);
        // Claim atomically in this transaction before applying inventory changes.
        // A competing delivery blocks on the processed-event primary key and observes
        // zero rows after the first transaction commits.
        if (processed.claim(event.eventId()) == 0) return;

        switch (event.type()) {
            case "OrderPlaced" -> reserve(event);
            case "OrderConfirmed" -> finish(event, false);
            case "OrderCancelled" -> finish(event, true);
            default -> throw new IllegalArgumentException("Unsupported order event type: " + event.type());
        }
    }

    private void validateEnvelope(EventEnvelope event) {
        if (event == null || event.eventId() == null || event.eventId().isBlank()
                || event.eventId().length() > 36 || event.aggregateId() == null
                || event.aggregateId().isBlank() || event.aggregateId().length() > 100
                || event.type() == null || event.type().isBlank() || event.type().length() > 80
                || event.payload() == null || !event.payload().isObject()) {
            throw new IllegalArgumentException("Order event envelope is missing a valid ID, type, aggregate, or object payload");
        }
        event.requireSupportedSchemaVersion();
    }

    private void validateAggregateReference(EventEnvelope event) {
        if (!"OrderPlaced".equals(event.type())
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
    }

    private void reserve(EventEnvelope event) {
        String orderId = event.aggregateId();
        if (reservations.findByOrderId(orderId).isPresent()) return;

        JsonNode items = event.payload().path("items");
        Map<String, Integer> requestedQuantities = new TreeMap<>();
        String failure = null;
        if (!items.isArray() || items.isEmpty() || items.size() > 20) {
            failure = "Order must contain between 1 and 20 inventory lines";
        } else {
            for (JsonNode item : items) {
                String productId = item.path("productId").asText("").trim();
                int quantity = item.path("quantity").asInt(0);
                // Match the producer's bounded order contract before issuing any
                // catalogue lookup. Duplicate product lines are still aggregated
                // below for compatibility with older order payloads.
                if (productId.isBlank() || productId.length() > 36
                        || quantity < 1 || quantity > 25) {
                    failure = "Order contains an invalid product ID or quantity";
                    break;
                }
                try {
                    requestedQuantities.merge(productId, quantity, Math::addExact);
                } catch (ArithmeticException overflow) {
                    failure = "Requested quantity is too large for product: " + productId;
                    break;
                }
            }
        }

        List<Product> lockedProducts = new ArrayList<>();
        List<Integer> quantities = new ArrayList<>();
        if (failure == null) {
            for (Map.Entry<String, Integer> requested : requestedQuantities.entrySet()) {
                String productId = requested.getKey();
                int quantity = requested.getValue();
                Product product = products.findLockedById(productId).orElse(null);
                if (product == null || !product.isActive() || product.getAvailableStock() < quantity) {
                    failure = "Product unavailable or insufficient stock: " + productId;
                    break;
                }
                lockedProducts.add(product);
                quantities.add(quantity);
            }
        }

        if (failure != null) {
            outbox.publishLater(KafkaTopics.INVENTORY_EVENTS, "InventoryRejected", orderId,
                    Map.of("orderId", orderId, "reason", failure));
            return;
        }

        long ttlSeconds = Math.max(60L, Math.min(3600L, reservationTtlSeconds));
        InventoryReservation reservation = new InventoryReservation(orderId,
                java.time.Instant.now().plusSeconds(ttlSeconds));
        for (int i = 0; i < lockedProducts.size(); i++) {
            Product product = lockedProducts.get(i);
            int quantity = quantities.get(i);
            product.reserve(quantity);
            reservation.addItem(product, quantity);
        }
        reservations.save(reservation);
        cacheInvalidator.invalidateAfterCommit();
        outbox.publishLater(KafkaTopics.INVENTORY_EVENTS, "InventoryReserved", orderId,
                Map.of("orderId", orderId, "expiresAt", reservation.getExpiresAt().toString()));
    }

    @org.springframework.beans.factory.annotation.Value("${app.inventory.reservation-ttl-seconds:900}")
    private long reservationTtlSeconds;

    private void finish(EventEnvelope event, boolean release) {
        InventoryReservation reservation = reservations.findLockedByOrderId(event.aggregateId()).orElse(null);
        // A cancellation after InventoryRejected legitimately has no reservation.
        // Confirmation, however, is only valid after InventoryReserved and must not
        // silently confirm an order whose stock reservation is missing.
        if (reservation == null) {
            if (release) return;
            throw new IllegalStateException("Cannot confirm order without an inventory reservation: " + event.aggregateId());
        }

        String status = reservation.getStatus();
        if (InventoryReservation.CONFIRMED.equals(status)) {
            if (release) {
                throw new IllegalStateException("Cannot release inventory after its reservation was confirmed");
            }
            return;
        }
        if (InventoryReservation.RELEASED.equals(status)) {
            if (release) return;
            throw new IllegalStateException("Cannot confirm an inventory reservation that was already released");
        }
        if (!InventoryReservation.RESERVED.equals(status)
                && !InventoryReservation.EXPIRY_PENDING.equals(status)) {
            throw new IllegalStateException("Inventory reservation has an unsupported state: " + status);
        }

        if (release) {
            var orderedItems = reservation.getItems().stream()
                    .sorted(Comparator.comparing(item -> item.getProductId())).toList();
            for (var item : orderedItems) {
                Product product = products.findLockedById(item.getProductId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Cannot release reservation: product no longer exists: " + item.getProductId()));
                product.release(item.getQuantity());
            }
            reservation.release();
            cacheInvalidator.invalidateAfterCommit();
        } else {
            reservation.confirm();
        }
    }
}
