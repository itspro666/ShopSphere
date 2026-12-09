package com.shopsphere.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.order.repo.OrderRepository;
import com.shopsphere.order.domain.CustomerOrder;

import java.math.BigDecimal;
import java.util.Optional;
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

    @Test
    void paymentInitiatedWithAmountDifferentFromOrderIsRejected() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        String eventId = "44444444-4444-4444-8444-444444444444";
        when(processed.claim(eventId)).thenReturn(1);
        CustomerOrder order = new CustomerOrder("user-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.00"), "checkout-key");
        order.paymentPending();
        when(orders.findLockedById("order-1")).thenReturn(Optional.of(order));
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, outbox);

        assertThrows(IllegalArgumentException.class, () -> listener.payment("""
                {
                  "eventId": "44444444-4444-4444-8444-444444444444",
                  "type": "PaymentInitiated",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "providerOrderId": "provider-order-1",
                    "keyId": "public-key",
                    "amount": "126.00",
                    "currency": "INR"
                  }
                }
                """));

        verify(processed).claim(eventId);
        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_PENDING", order.getStatus());
        verifyNoInteractions(outbox);
    }

    @Test
    void paymentInitiatedWithMatchingOrderAmountIsAcceptedForPendingPayment() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        String eventId = "55555555-5555-4555-8555-555555555555";
        when(processed.claim(eventId)).thenReturn(1);
        CustomerOrder order = new CustomerOrder("user-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.00"), "checkout-key");
        order.paymentPending();
        when(orders.findLockedById("order-1")).thenReturn(Optional.of(order));
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, outbox);

        listener.payment("""
                {
                  "eventId": "55555555-5555-4555-8555-555555555555",
                  "type": "PaymentInitiated",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "providerOrderId": "provider-order-1",
                    "keyId": "public-key",
                    "amount": "125.00",
                    "currency": "INR"
                  }
                }
                """);

        org.junit.jupiter.api.Assertions.assertEquals("AWAITING_PAYMENT", order.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals("provider-order-1", order.getProviderOrderId());
    }


    @Test
    void paymentSucceededCannotConfirmCodOrder() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        String eventId = "66666666-6666-4666-8666-666666666666";
        when(processed.claim(eventId)).thenReturn(1);
        CustomerOrder order = new CustomerOrder("user-1", "customer@example.com",
                "COD", new BigDecimal("125.00"), "checkout-key");
        order.paymentPending();
        when(orders.findLockedById("order-1")).thenReturn(Optional.of(order));
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, mock(OutboxService.class));

        assertThrows(IllegalArgumentException.class, () -> listener.payment("""
                {
                  "eventId": "66666666-6666-4666-8666-666666666666",
                  "type": "PaymentSucceeded",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": {
                    "orderId": "order-1",
                    "paymentId": "77777777-7777-4777-8777-777777777777"
                  }
                }
                """));

        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_PENDING", order.getStatus());
    }

    @Test
    void paymentAuthorizedCannotConfirmRazorpayOrder() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        String eventId = "88888888-8888-4888-8888-888888888888";
        when(processed.claim(eventId)).thenReturn(1);
        CustomerOrder order = new CustomerOrder("user-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.00"), "checkout-key");
        order.paymentPending();
        when(orders.findLockedById("order-1")).thenReturn(Optional.of(order));
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, mock(OutboxService.class));

        assertThrows(IllegalArgumentException.class, () -> listener.payment("""
                {
                  "eventId": "88888888-8888-4888-8888-888888888888",
                  "type": "PaymentAuthorized",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1" }
                }
                """));

        org.junit.jupiter.api.Assertions.assertEquals("PAYMENT_PENDING", order.getStatus());
    }


    @Test
    void reservationExpiryDoesNotRepublishConfirmationForAlreadyConfirmedOrder() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        String eventId = "99999999-9999-4999-8999-999999999999";
        when(processed.claim(eventId)).thenReturn(1);
        CustomerOrder order = new CustomerOrder("user-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.00"), "checkout-key");
        order.paymentPending();
        order.awaitingPayment("provider-order-1", "public-key");
        order.confirm();
        when(orders.findLockedById("order-1")).thenReturn(Optional.of(order));
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, outbox);

        listener.inventory("""
                {
                  "eventId": "99999999-9999-4999-8999-999999999999",
                  "type": "InventoryReservationExpired",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1", "expiredAt": "2026-11-29T10:00:00Z" }
                }
                """);

        org.junit.jupiter.api.Assertions.assertEquals("CONFIRMED", order.getStatus());
        verify(processed).claim(eventId);
        verify(orders).findLockedById("order-1");
        verifyNoInteractions(outbox);
    }

    @Test
    void lateCapturedPaymentForCancelledOrderRequestsRefundWithoutResurrectingOrder() throws Exception {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderRepository orders = mock(OrderRepository.class);
        OutboxService outbox = mock(OutboxService.class);
        String eventId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
        when(processed.claim(eventId)).thenReturn(1);
        CustomerOrder order = new CustomerOrder("user-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.00"), "checkout-key");
        order.cancel("Customer cancelled before payment confirmation");
        when(orders.findLockedById(order.getId())).thenReturn(Optional.of(order));
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed, orders, outbox);

        listener.payment("""
                {
                  "eventId": "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                  "type": "PaymentSucceeded",
                  "aggregateId": "%s",
                  "occurredAt": "2026-12-07T10:00:00Z",
                  "payload": {
                    "orderId": "%s",
                    "paymentId": "payment-1"
                  }
                }
                """.formatted(order.getId(), order.getId()));

        org.junit.jupiter.api.Assertions.assertEquals("CANCELLED", order.getStatus());
        verify(outbox).publishLater(
                org.mockito.ArgumentMatchers.eq(com.shopsphere.common.events.KafkaTopics.ORDER_EVENTS),
                org.mockito.ArgumentMatchers.eq("RefundRequested"),
                org.mockito.ArgumentMatchers.eq(order.getId()),
                org.mockito.ArgumentMatchers.argThat(payload -> {
                    java.util.Map<?, ?> eventPayload = (java.util.Map<?, ?>) payload;
                    return order.getId().equals(eventPayload.get("orderId"))
                            && String.valueOf(eventPayload.get("reason")).contains("cancelled");
                }));
    }


    @Test
    void paymentEventOnInventoryTopicIsRejectedBeforeClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed,
                mock(OrderRepository.class), mock(OutboxService.class));

        assertThrows(IllegalArgumentException.class, () -> listener.inventory("""
                {
                  "eventId": "88888888-8888-4888-8888-888888888888",
                  "type": "PaymentSucceeded",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1", "paymentId": "payment-1" }
                }
                """));

        verifyNoInteractions(processed);
    }

    @Test
    void inventoryEventOnPaymentTopicIsRejectedBeforeClaim() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        OrderEventListener listener = new OrderEventListener(
                new ObjectMapper().findAndRegisterModules(), processed,
                mock(OrderRepository.class), mock(OutboxService.class));

        assertThrows(IllegalArgumentException.class, () -> listener.payment("""
                {
                  "eventId": "99999999-9999-4999-8999-999999999999",
                  "type": "InventoryReserved",
                  "aggregateId": "order-1",
                  "occurredAt": "2026-11-29T10:00:00Z",
                  "payload": { "orderId": "order-1" }
                }
                """));

        verifyNoInteractions(processed);
    }

}
