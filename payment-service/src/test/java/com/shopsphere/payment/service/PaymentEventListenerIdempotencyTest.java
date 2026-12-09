package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.EventEnvelope;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.domain.PaymentRecord;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class PaymentEventListenerIdempotencyTest {

    @Test
    void unsupportedSchemaVersionIsRejectedBeforeClaimOrSideEffects() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "schemaVersion": 2,
                  "eventId": "88888888-8888-4888-8888-888888888888",
                  "type": "PaymentRequested",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "userId": "user-1",
                    "userEmail": "customer@example.com",
                    "amount": "100.00",
                    "currency": "INR",
                    "paymentMethod": "RAZORPAY"
                  }
                }
                """));

        verifyNoInteractions(processed, refunds, outbox, provider, notifications);
    }

    @Test
    void legacyEventWithoutSchemaVersionDefaultsToVersionOne() throws Exception {
        EventEnvelope event = new ObjectMapper().findAndRegisterModules().readValue("""
                {
                  "eventId": "99999999-9999-4999-8999-999999999999",
                  "type": "PaymentRequested",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1" }
                }
                """, EventEnvelope.class);

        assertEquals(EventEnvelope.CURRENT_SCHEMA_VERSION, event.schemaVersion());
    }

    @Test
    void duplicateEventClaimSkipsAllPaymentAndNotificationEffects() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        String eventId = "11111111-1111-4111-8111-111111111111";
        when(processed.claim(eventId)).thenReturn(0);

        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        listener.onOrderEvent("""
                {
                  "eventId": "11111111-1111-4111-8111-111111111111",
                  "type": "PaymentRequested",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "userId": "user-1",
                    "userEmail": "customer@example.com",
                    "amount": "100.00",
                    "currency": "INR",
                    "paymentMethod": "RAZORPAY"
                  }
                }
                """);

        verify(processed).claim(eventId);
        verifyNoInteractions(refunds, outbox, provider, notifications);
    }

    @Test
    void paymentRequestWithMismatchedAggregateIsRejectedBeforePaymentCreation() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "22222222-2222-4222-8222-222222222222",
                  "type": "PaymentRequested",
                  "aggregateId": "order-real",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-other",
                    "userId": "user-1",
                    "userEmail": "customer@example.com",
                    "amount": "100.00",
                    "currency": "INR",
                    "paymentMethod": "RAZORPAY"
                  }
                }
                """));

        verifyNoInteractions(processed, refunds, outbox, provider, notifications);
    }

    @Test
    void paymentRequestRejectsUnsupportedCurrencyAndExcessiveAmount() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        when(processed.claim(anyString())).thenReturn(1);

        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "33333333-3333-4333-8333-333333333333",
                  "type": "PaymentRequested",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "userId": "user-1",
                    "userEmail": "customer@example.com",
                    "amount": "10000000000.00",
                    "currency": "USD",
                    "paymentMethod": "RAZORPAY"
                  }
                }
                """));

        verify(refunds, never()).savePayment(any(PaymentRecord.class));
        verifyNoInteractions(outbox, provider, notifications);
    }

    @Test
    void refundRequestWithMismatchedAggregateIsRejectedBeforeEventClaimOrRefund() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);

        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "44444444-4444-4444-8444-444444444444",
                  "type": "RefundRequested",
                  "aggregateId": "order-real",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-other",
                    "reason": "Late payment after cancellation"
                  }
                }
                """));

        verifyNoInteractions(processed, refunds, outbox, provider, notifications);
    }

    @Test
    void refundRequestUsesOnlyTheValidatedAggregateOrderId() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        when(processed.claim("55555555-5555-4555-8555-555555555555")).thenReturn(1);

        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        listener.onOrderEvent("""
                {
                  "eventId": "55555555-5555-4555-8555-555555555555",
                  "type": "RefundRequested",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "reason": "Late payment after cancellation"
                  }
                }
                """);

        verify(refunds).executeLatePaymentRefund("order-1");
    }

    @Test
    void orderNotificationWithoutCustomerEmailIsRejectedBeforeClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "66666666-6666-4666-8666-666666666666",
                  "type": "OrderConfirmed",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1", "userEmail": "" }
                }
                """));

        verifyNoInteractions(processed, refunds, outbox, provider, notifications);
    }

    @Test
    void validOrderNotificationIsQueuedForValidatedAggregate() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        when(processed.claim("77777777-7777-4777-8777-777777777777")).thenReturn(1);
        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        listener.onOrderEvent("""
                {
                  "eventId": "77777777-7777-4777-8777-777777777777",
                  "type": "OrderConfirmed",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "userEmail": "customer@example.com"
                  }
                }
                """);

        verify(notifications).enqueue(eq("customer@example.com"),
                eq("Order order-1 confirmed"), contains("confirmed"));
    }


    @Test
    void unknownOrderTopicEventIsRejectedBeforeClaimOrSideEffects() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        assertThrows(IllegalArgumentException.class, () -> listener.onOrderEvent("""
                {
                  "eventId": "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                  "type": "UnexpectedPaymentInstruction",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1" }
                }
                """));

        verifyNoInteractions(processed, refunds, outbox, provider, notifications);
    }

    @Test
    void orderPlacedEventIsIgnoredUntilInventoryRequestsPayment() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        RefundExecutionService refunds = mock(RefundExecutionService.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        NotificationOutboxService notifications = mock(NotificationOutboxService.class);
        PaymentEventListener listener = new PaymentEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, refunds, outbox, provider, notifications);

        listener.onOrderEvent("""
                {
                  "eventId": "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
                  "type": "OrderPlaced",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1" }
                }
                """);

        verifyNoInteractions(processed, refunds, outbox, provider, notifications);
    }


}
