package com.shopsphere.product.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.product.repo.InventoryReservationRepository;
import com.shopsphere.product.repo.ProductRepository;
import org.junit.jupiter.api.Test;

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
}
