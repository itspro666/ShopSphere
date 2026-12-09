package com.shopsphere.product.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.product.domain.InventoryReservation;
import com.shopsphere.product.repo.InventoryReservationRepository;
import com.shopsphere.product.repo.ProductRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class InventoryEventListenerIdempotencyTest {

    @Test
    void duplicateOrderPlacedClaimSkipsInventoryReservationEffects() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        InventoryReservationRepository reservations = mock(InventoryReservationRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        CatalogCacheInvalidator cacheInvalidator = mock(CatalogCacheInvalidator.class);
        String eventId = "33333333-3333-4333-8333-333333333333";
        when(processed.claim(eventId)).thenReturn(0);

        InventoryEventListener listener = new InventoryEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, products,
                reservations, outbox, cacheInvalidator);

        listener.onOrderEvent("""
                {
                  "eventId": "33333333-3333-4333-8333-333333333333",
                  "type": "OrderPlaced",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "items": [{"productId": "product-1", "quantity": 2}]
                  }
                }
                """);

        verify(processed).claim(eventId);
        verifyNoInteractions(products, reservations, outbox, cacheInvalidator);
    }

    @Test
    void invalidInventoryLineIsRejectedBeforeCatalogueLookup() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        InventoryReservationRepository reservations = mock(InventoryReservationRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        CatalogCacheInvalidator cacheInvalidator = mock(CatalogCacheInvalidator.class);
        String eventId = "44444444-4444-4444-8444-444444444444";
        when(processed.claim(eventId)).thenReturn(1);

        InventoryEventListener listener = new InventoryEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, products,
                reservations, outbox, cacheInvalidator);

        listener.onOrderEvent("""
                {
                  "eventId": "44444444-4444-4444-8444-444444444444",
                  "type": "OrderPlaced",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "items": [{"productId": "product-1", "quantity": 26}]
                  }
                }
                """);

        verify(processed).claim(eventId);
        // Existing-reservation idempotency is checked before payload validation;
        // invalid lines must still be rejected before any catalogue lookup.
        verify(reservations).findByOrderId("order-1");
        verify(outbox).publishLater(eq(com.shopsphere.common.events.KafkaTopics.INVENTORY_EVENTS),
                eq("InventoryRejected"), eq("order-1"), any());
        verifyNoInteractions(products, cacheInvalidator);
    }

    @Test
    void confirmationWithoutReservationFailsInsteadOfCommittingClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        InventoryReservationRepository reservations = mock(InventoryReservationRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        CatalogCacheInvalidator cacheInvalidator = mock(CatalogCacheInvalidator.class);
        String eventId = "55555555-5555-4555-8555-555555555555";
        when(processed.claim(eventId)).thenReturn(1);
        when(reservations.findLockedByOrderId("order-missing")).thenReturn(Optional.empty());

        InventoryEventListener listener = new InventoryEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, products,
                reservations, outbox, cacheInvalidator);

        assertThrows(IllegalStateException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "55555555-5555-4555-8555-555555555555",
                  "type": "OrderConfirmed",
                  "aggregateId": "order-missing",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {"orderId": "order-missing"}
                }
                """));

        verify(processed).claim(eventId);
        verify(reservations).findLockedByOrderId("order-missing");
        verifyNoInteractions(products, outbox, cacheInvalidator);
    }

    @Test
    void confirmationCannotReuseAReleasedReservation() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        InventoryReservationRepository reservations = mock(InventoryReservationRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        CatalogCacheInvalidator cacheInvalidator = mock(CatalogCacheInvalidator.class);
        String eventId = "66666666-6666-4666-8666-666666666666";
        InventoryReservation released = new InventoryReservation("order-1", Instant.now().plusSeconds(600));
        released.release();
        when(processed.claim(eventId)).thenReturn(1);
        when(reservations.findLockedByOrderId("order-1")).thenReturn(Optional.of(released));

        InventoryEventListener listener = new InventoryEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, products,
                reservations, outbox, cacheInvalidator);

        assertThrows(IllegalStateException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "66666666-6666-4666-8666-666666666666",
                  "type": "OrderConfirmed",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {"orderId": "order-1"}
                }
                """));

        verify(processed).claim(eventId);
        verify(reservations).findLockedByOrderId("order-1");
        verifyNoInteractions(products, outbox, cacheInvalidator);
    }

    @Test
    void orderPlacedWithMismatchedAggregateReferenceIsRejectedBeforeClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        InventoryReservationRepository reservations = mock(InventoryReservationRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        CatalogCacheInvalidator cacheInvalidator = mock(CatalogCacheInvalidator.class);
        InventoryEventListener listener = new InventoryEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, products,
                reservations, outbox, cacheInvalidator);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "77777777-7777-4777-8777-777777777777",
                  "type": "OrderPlaced",
                  "aggregateId": "order-real",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-other",
                    "items": [{"productId": "product-1", "quantity": 1}]
                  }
                }
                """));

        verifyNoInteractions(processed, products, reservations, outbox, cacheInvalidator);
    }


    @Test
    void paymentEventOnOrderTopicIsRejectedBeforeInventoryClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        InventoryReservationRepository reservations = mock(InventoryReservationRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        CatalogCacheInvalidator cacheInvalidator = mock(CatalogCacheInvalidator.class);
        InventoryEventListener listener = new InventoryEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, products,
                reservations, outbox, cacheInvalidator);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "88888888-8888-4888-8888-888888888888",
                  "type": "PaymentSucceeded",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1", "paymentId": "payment-1" }
                }
                """));

        verifyNoInteractions(processed, products, reservations, outbox, cacheInvalidator);
    }

    @Test
    void unknownOrderEventIsRejectedBeforeInventoryClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        InventoryReservationRepository reservations = mock(InventoryReservationRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        CatalogCacheInvalidator cacheInvalidator = mock(CatalogCacheInvalidator.class);
        InventoryEventListener listener = new InventoryEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, products,
                reservations, outbox, cacheInvalidator);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "99999999-9999-4999-8999-999999999999",
                  "type": "UnexpectedOrderCommand",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1" }
                }
                """));

        verifyNoInteractions(processed, products, reservations, outbox, cacheInvalidator);
    }


}
