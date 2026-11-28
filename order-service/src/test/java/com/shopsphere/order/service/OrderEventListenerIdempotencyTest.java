package com.shopsphere.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.order.repo.OrderRepository;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class OrderEventListenerIdempotencyTest {

    @Test
    void duplicateEventClaimSkipsOrderLookupAndOutboxEffects() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        String eventId = "22222222-2222-4222-8222-222222222222";
        when(processed.claim(eventId)).thenReturn(0);

        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, outbox);

        listener.payment("""
                {
                  "eventId": "22222222-2222-4222-8222-222222222222",
                  "type": "PaymentSucceeded",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1"
                  }
                }
                """);

        verify(processed).claim(eventId);
        verifyNoInteractions(orders, outbox);
    }
}
