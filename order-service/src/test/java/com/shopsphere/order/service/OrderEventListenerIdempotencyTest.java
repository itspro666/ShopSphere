package com.shopsphere.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.order.repo.OrderRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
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
                    "orderId": "order-1",
                    "paymentId": "payment-1"
                  }
                }
                """);

        verify(processed).claim(eventId);
        verifyNoInteractions(orders, outbox);
    }

    @Test
    void missingOrderAggregateFailsInsteadOfCommittingAnEventClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        String eventId = "33333333-3333-4333-8333-333333333333";
        when(processed.claim(eventId)).thenReturn(1);
        when(orders.findLockedById("order-missing")).thenReturn(Optional.empty());

        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, outbox);

        assertThrows(IllegalStateException.class, () -> listener.payment("""
                {
                  "eventId": "33333333-3333-4333-8333-333333333333",
                  "type": "PaymentSucceeded",
                  "aggregateId": "order-missing",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-missing",
                    "paymentId": "payment-missing"
                  }
                }
                """));

        verify(processed).claim(eventId);
        verify(orders).findLockedById("order-missing");
        verifyNoInteractions(outbox);
    }

    @Test
    void invalidEnvelopeIsRejectedBeforeEventClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, outbox);

        assertThrows(IllegalArgumentException.class, () -> listener.payment("""
                {
                  "eventId": "44444444-4444-4444-8444-444444444444",
                  "type": "PaymentSucceeded",
                  "aggregateId": "",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {}
                }
                """));

        verifyNoInteractions(processed, orders, outbox);
    }
}
