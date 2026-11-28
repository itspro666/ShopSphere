package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class PaymentEventListenerIdempotencyTest {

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
}
