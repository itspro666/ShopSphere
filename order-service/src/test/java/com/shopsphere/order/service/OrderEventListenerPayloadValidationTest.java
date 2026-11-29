package com.shopsphere.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.order.repo.OrderRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class OrderEventListenerPayloadValidationTest {

    @Test
    void inventoryEventWithMismatchedAggregateIsRejectedBeforeClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed,
                mock(OrderRepository.class), mock(OutboxService.class));

        assertThrows(IllegalArgumentException.class, () -> listener.inventory("""
                {
                  "eventId": "11111111-1111-4111-8111-111111111111",
                  "type": "InventoryReserved",
                  "aggregateId": "order-real",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-other" }
                }
                """));

        verifyNoInteractions(processed);
    }

    @Test
    void paymentInitiatedWithoutProviderCheckoutReferencesIsRejectedBeforeClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed,
                mock(OrderRepository.class), mock(OutboxService.class));

        assertThrows(IllegalArgumentException.class, () -> listener.payment("""
                {
                  "eventId": "22222222-2222-4222-8222-222222222222",
                  "type": "PaymentInitiated",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "providerOrderId": "",
                    "keyId": "",
                    "amount": "125.00",
                    "currency": "INR"
                  }
                }
                """));

        verifyNoInteractions(processed);
    }

    @Test
    void paymentSucceededWithoutPaymentReferenceIsRejectedBeforeClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed,
                mock(OrderRepository.class), mock(OutboxService.class));

        assertThrows(IllegalArgumentException.class, () -> listener.payment("""
                {
                  "eventId": "33333333-3333-4333-8333-333333333333",
                  "type": "PaymentSucceeded",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1" }
                }
                """));

        verifyNoInteractions(processed);
    }
}
