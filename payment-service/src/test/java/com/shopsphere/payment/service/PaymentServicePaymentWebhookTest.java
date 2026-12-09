package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentRepository;
import com.shopsphere.payment.repo.RefundReconciliationAuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentServicePaymentWebhookTest {

    private static final String ORDER_ID = "order-123";
    private static final String PROVIDER_ORDER_ID = "provider-order-123";
    private static final String PROVIDER_PAYMENT_ID = "pay-123";

    @Test
    void failedPaymentWebhookRequiresMatchingAmountCurrencyAndStatus() throws Exception {
        Fixture fixture = fixture();

        fixture.service().webhook(payload("failed", 12550, "INR"),
                "valid-signature", "event-failed-1");

        assertEquals("FAILED", fixture.payment().getStatus());
        verify(fixture.outbox()).publishLater(eq(KafkaTopics.PAYMENT_EVENTS), eq("PaymentFailed"),
                eq(ORDER_ID), anyMap());
    }

    @Test
    void failedPaymentWebhookRejectsMismatchedAmount() {
        assertRejected(payload("failed", 12549, "INR"), "event-failed-2");
    }

    @Test
    void failedPaymentWebhookRejectsMismatchedCurrency() {
        assertRejected(payload("failed", 12550, "USD"), "event-failed-3");
    }

    @Test
    void failedPaymentWebhookRejectsUnexpectedProviderStatus() {
        assertRejected(payload("captured", 12550, "INR"), "event-failed-4");
    }

    private void assertRejected(String body, String eventId) {
        Fixture fixture = fixture();
        assertThrows(IllegalArgumentException.class,
                () -> fixture.service().webhook(body, "valid-signature", eventId));
        assertEquals("PENDING", fixture.payment().getStatus());
        verify(fixture.outbox(), never()).publishLater(anyString(), anyString(), anyString(), anyMap());
    }

    @Test
    void capturedPaymentWebhookConfirmsPendingPaymentAndPublishesSuccess() throws Exception {
        Fixture fixture = fixture();

        fixture.service().webhook(capturedPayload(12550, "INR"),
                "valid-signature", "event-captured-1");

        assertEquals("CAPTURED", fixture.payment().getStatus());
        assertEquals(PROVIDER_PAYMENT_ID, fixture.payment().getProviderPaymentId());
        verify(fixture.outbox()).publishLater(eq(KafkaTopics.PAYMENT_EVENTS), eq("PaymentSucceeded"),
                eq(ORDER_ID), anyMap());
    }

    @Test
    void capturedWebhookRecoversPaymentAfterOutOfOrderFailure() throws Exception {
        Fixture fixture = fixture();
        fixture.payment().failed();

        fixture.service().webhook(capturedPayload(12550, "INR"),
                "valid-signature", "event-captured-after-failure");

        assertEquals("CAPTURED", fixture.payment().getStatus());
        assertEquals(PROVIDER_PAYMENT_ID, fixture.payment().getProviderPaymentId());
        verify(fixture.outbox()).publishLater(eq(KafkaTopics.PAYMENT_EVENTS), eq("PaymentSucceeded"),
                eq(ORDER_ID), anyMap());
    }

    @Test
    void delayedFailedWebhookCannotDowngradeCapturedPayment() throws Exception {
        Fixture fixture = fixture();
        fixture.payment().captured(PROVIDER_PAYMENT_ID);

        fixture.service().webhook(payload("failed", 12550, "INR"),
                "valid-signature", "event-failed-after-capture");

        assertEquals("CAPTURED", fixture.payment().getStatus());
        assertEquals(PROVIDER_PAYMENT_ID, fixture.payment().getProviderPaymentId());
        verify(fixture.outbox(), never()).publishLater(eq(KafkaTopics.PAYMENT_EVENTS),
                eq("PaymentFailed"), eq(ORDER_ID), anyMap());
    }

    @Test
    void productionEnvironmentRejectsMockProviderConfiguration() {
        assertThrows(IllegalStateException.class, () -> new PaymentService(
                mock(PaymentRepository.class), mock(PaymentProvider.class), mock(OutboxService.class),
                new ObjectMapper(), mock(ProcessedEventRepository.class),
                mock(RefundReconciliationAuditRepository.class), mock(RefundExecutionService.class),
                mock(PaymentReconciliationService.class), mock(PlatformTransactionManager.class),
                "mock", true, "production"));
    }


    @Test
    void duplicateProviderEventIsIgnoredBeforeAnyPaymentMutation() throws Exception {
        Fixture fixture = fixture();
        when(fixture.processedEvents().claim(anyString())).thenReturn(0);

        fixture.service().webhook(capturedPayload(12550, "INR"),
                "valid-signature", "event-duplicate-1");

        assertEquals("PENDING", fixture.payment().getStatus());
        verify(fixture.outbox(), never()).publishLater(anyString(), anyString(), anyString(), anyMap());
        verify(fixture.processedEvents()).claim(anyString());
        verify(fixture.payments(), never()).findLockedByProviderOrderId(anyString());
    }

    @Test
    void invalidWebhookSignatureIsRejectedBeforeEventClaim() {
        Fixture fixture = fixture();
        when(fixture.provider().verifyWebhookSignature(anyString(), anyString())).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> fixture.service().webhook(
                capturedPayload(12550, "INR"), "invalid-signature", "event-invalid-signature"));

        verify(fixture.processedEvents(), never()).claim(anyString());
        assertEquals("PENDING", fixture.payment().getStatus());
    }

    @Test
    void missingProviderEventIdIsRejectedBeforeEventClaim() {
        Fixture fixture = fixture();

        assertThrows(IllegalArgumentException.class, () -> fixture.service().webhook(
                capturedPayload(12550, "INR"), "valid-signature", " "));

        verify(fixture.processedEvents(), never()).claim(anyString());
        assertEquals("PENDING", fixture.payment().getStatus());
    }

    @Test
    void sameSignedBodyIsIgnoredWhenProviderEventIdHeaderChanges() throws Exception {
        Fixture fixture = fixture();
        when(fixture.processedEvents().claim(anyString())).thenReturn(1, 1, 1, 0);

        String body = capturedPayload(12550, "INR");
        fixture.service().webhook(body, "valid-signature", "event-body-replay-1");
        fixture.service().webhook(body, "valid-signature", "event-body-replay-2");

        assertEquals("CAPTURED", fixture.payment().getStatus());
        org.mockito.ArgumentCaptor<String> claimIds =
                org.mockito.ArgumentCaptor.forClass(String.class);
        verify(fixture.processedEvents(), times(4)).claim(claimIds.capture());
        var claimedIds = claimIds.getAllValues();
        assertNotEquals(claimedIds.get(0), claimedIds.get(1),
                "provider event ID and signed-body fingerprint use separate namespaces");
        assertNotEquals(claimedIds.get(0), claimedIds.get(2),
                "different provider event IDs must remain distinct");
        assertEquals(claimedIds.get(1), claimedIds.get(3),
                "the exact signed body must map to the same fingerprint despite a changed event-ID header");
        assertTrue(claimedIds.get(1).matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
        verify(fixture.outbox(), times(1)).publishLater(eq(KafkaTopics.PAYMENT_EVENTS),
                eq("PaymentSucceeded"), eq(ORDER_ID), anyMap());
    }

    @Test
    void malformedProviderEventIdIsRejectedBeforeEventClaim() {
        Fixture fixture = fixture();

        assertThrows(IllegalArgumentException.class, () -> fixture.service().webhook(
                capturedPayload(12550, "INR"), "valid-signature", "event id with spaces"));

        verify(fixture.processedEvents(), never()).claim(anyString());
        assertEquals("PENDING", fixture.payment().getStatus());
    }

    @Test
    void oversizedProviderEventIdIsRejectedBeforeEventClaim() {
        Fixture fixture = fixture();

        assertThrows(IllegalArgumentException.class, () -> fixture.service().webhook(
                capturedPayload(12550, "INR"), "valid-signature", "e".repeat(129)));

        verify(fixture.processedEvents(), never()).claim(anyString());
        assertEquals("PENDING", fixture.payment().getStatus());
    }


    @Test
    void reusedProviderEventIdCannotApplyDifferentWebhookBody() throws Exception {
        Fixture fixture = fixture();
        when(fixture.processedEvents().claim(anyString())).thenReturn(1, 1, 0);

        fixture.service().webhook(capturedPayload(12550, "INR"),
                "valid-signature", "provider-event-reused");
        fixture.service().webhook(payload("failed", 12550, "INR"),
                "valid-signature", "provider-event-reused");

        assertEquals("CAPTURED", fixture.payment().getStatus(),
                "the second body must not downgrade the payment under a reused provider event ID");
        verify(fixture.processedEvents(), times(3)).claim(anyString());
        verify(fixture.outbox(), times(1)).publishLater(eq(KafkaTopics.PAYMENT_EVENTS),
                eq("PaymentSucceeded"), eq(ORDER_ID), anyMap());
        verify(fixture.outbox(), never()).publishLater(eq(KafkaTopics.PAYMENT_EVENTS),
                eq("PaymentFailed"), eq(ORDER_ID), anyMap());
    }


    @Test
    void unsupportedProviderEventIsAcknowledgedWithoutConsumingDeduplicationKeys() throws Exception {
        Fixture fixture = fixture();
        String body = """
                { "event": "order.paid", "payload": {} }
                """;

        fixture.service().webhook(body, "valid-signature", "unsupported-event-1");

        verify(fixture.processedEvents(), never()).claim(anyString());
        verify(fixture.payments(), never()).findLockedByProviderOrderId(anyString());
        verify(fixture.outbox(), never()).publishLater(anyString(), anyString(), anyString(), anyMap());
        assertEquals("PENDING", fixture.payment().getStatus());
    }

    @Test
    void malformedSignedBodyIsRejectedBeforeDeduplicationClaims() {
        Fixture fixture = fixture();

        assertThrows(Exception.class, () -> fixture.service().webhook(
                "{not-json", "valid-signature", "malformed-event-1"));

        verify(fixture.processedEvents(), never()).claim(anyString());
        assertEquals("PENDING", fixture.payment().getStatus());
    }

    private Fixture fixture() {
        PaymentRecord payment = new PaymentRecord(ORDER_ID, "user-123", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder(PROVIDER_ORDER_ID);

        PaymentRepository payments = mock(PaymentRepository.class);
        when(payments.findLockedByProviderOrderId(PROVIDER_ORDER_ID))
                .thenReturn(Optional.of(payment));

        PaymentProvider provider = mock(PaymentProvider.class);
        when(provider.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        ProcessedEventRepository processedEvents = mock(ProcessedEventRepository.class);
        when(processedEvents.claim(anyString())).thenReturn(1);
        OutboxService outbox = mock(OutboxService.class);

        PaymentService service = new PaymentService(payments, provider, outbox,
                new ObjectMapper(), processedEvents, mock(RefundReconciliationAuditRepository.class),
                mock(RefundExecutionService.class), mock(PaymentReconciliationService.class),
                mock(PlatformTransactionManager.class), "razorpay", false, "development");
        return new Fixture(payment, service, outbox, processedEvents, payments, provider);
    }

    private String capturedPayload(long amount, String currency) {
        return """
                {
                  "event": "payment.captured",
                  "payload": {
                    "payment": {
                      "entity": {
                        "id": "%s",
                        "order_id": "%s",
                        "amount": %d,
                        "currency": "%s",
                        "status": "captured"
                      }
                    }
                  }
                }
                """.formatted(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID, amount, currency);
    }

    private String payload(String status, long amount, String currency) {
        return """
                {
                  "event": "payment.failed",
                  "payload": {
                    "payment": {
                      "entity": {
                        "id": "%s",
                        "order_id": "%s",
                        "amount": %d,
                        "currency": "%s",
                        "status": "%s"
                      }
                    }
                  }
                }
                """.formatted(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID, amount, currency, status);
    }

    private record Fixture(PaymentRecord payment, PaymentService service, OutboxService outbox,
                          ProcessedEventRepository processedEvents, PaymentRepository payments,
                          PaymentProvider provider) { }
}
