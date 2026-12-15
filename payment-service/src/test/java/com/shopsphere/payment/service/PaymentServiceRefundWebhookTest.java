package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentRepository;
import com.shopsphere.payment.repo.RefundReconciliationAuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentServiceRefundWebhookTest {

    private static final String ORDER_ID = "order-123";
    private static final String PROVIDER_PAYMENT_ID = "pay-123";
    private static final String REFUND_ID = "rfnd-123";
    private static final String IDEMPOTENCY_KEY = "refund-key-123456";
    private static final String RECEIPT = "r-" + IDEMPOTENCY_KEY;

    @Test
    void duplicateWebhookDeliverySkipsBusinessProcessingWhenAtomicClaimAlreadyExists() throws Exception {
        Fixture fixture = fixture(false);
        when(fixture.processedEvents().claim(anyString())).thenReturn(0);

        fixture.service().webhook(payload("refund.created", "pending", RECEIPT),
                "valid-signature", "event-duplicate");

        verify(fixture.processedEvents()).claim(anyString());
        verify(fixture.servicePayments(), never()).findLockedByProviderPaymentId(anyString());
        assertEquals("PENDING", fixture.payment().getRefundStatus());
    }

    @Test
    void pendingAttemptAdoptsRefundOnlyWhenWebhookReceiptMatches() throws Exception {
        Fixture fixture = fixture(false);

        fixture.service().webhook(payload("refund.created", "pending", RECEIPT),
                "valid-signature", "event-1");

        assertEquals("SUBMITTED", fixture.payment().getRefundStatus());
        assertEquals(REFUND_ID, fixture.payment().getRefundProviderId());
        verify(fixture.processedEvents(), times(2)).claim(anyString());
    }

    @Test
    void pendingAttemptRejectsWebhookWithMissingReceipt() {
        Fixture fixture = fixture(false);

        assertThrows(IllegalArgumentException.class, () -> fixture.service().webhook(
                payload("refund.created", "pending", null), "valid-signature", "event-2"));

        assertEquals("PENDING", fixture.payment().getRefundStatus());
        assertNull(fixture.payment().getRefundProviderId());
        verify(fixture.processedEvents(), times(2)).claim(anyString());
    }

    @Test
    void pendingAttemptRejectsWebhookWithReceiptFromAnotherAttempt() {
        Fixture fixture = fixture(false);

        assertThrows(IllegalArgumentException.class, () -> fixture.service().webhook(
                payload("refund.created", "pending", "r-some-other-attempt"),
                "valid-signature", "event-3"));

        assertEquals("PENDING", fixture.payment().getRefundStatus());
        assertNull(fixture.payment().getRefundProviderId());
        // The atomic claim precedes receipt validation; the surrounding DB transaction rolls it back on rejection.
        verify(fixture.processedEvents(), times(2)).claim(anyString());
    }

    @Test
    void recordedRefundIdAllowsWebhookWithoutReceiptButRejectsConflictingReceipt() throws Exception {
        Fixture accepted = fixture(true);
        accepted.service().webhook(payload("refund.processed", "processed", null),
                "valid-signature", "event-4");

        assertEquals("PROCESSED", accepted.payment().getRefundStatus());

        Fixture rejected = fixture(true);
        assertThrows(IllegalArgumentException.class, () -> rejected.service().webhook(
                payload("refund.processed", "processed", "r-another-attempt"),
                "valid-signature", "event-5"));
        assertEquals("SUBMITTED", rejected.payment().getRefundStatus());
    }


    @Test
    void refundWebhookRejectsMismatchedAmountAndCurrency() {
        Fixture amountMismatch = fixture(true);
        assertThrows(IllegalArgumentException.class, () -> amountMismatch.service().webhook(
                payloadWithDetails("refund.processed", "processed", null, 12549, "INR"),
                "valid-signature", "event-amount-mismatch"));
        assertEquals("SUBMITTED", amountMismatch.payment().getRefundStatus());

        Fixture currencyMismatch = fixture(true);
        assertThrows(IllegalArgumentException.class, () -> currencyMismatch.service().webhook(
                payloadWithDetails("refund.processed", "processed", null, 12550, "USD"),
                "valid-signature", "event-currency-mismatch"));
        assertEquals("SUBMITTED", currencyMismatch.payment().getRefundStatus());
    }

    @Test
    void refundWebhookRejectsEventWhenProviderStatusDoesNotMatchEventType() {
        Fixture fixture = fixture(true);
        assertThrows(IllegalArgumentException.class, () -> fixture.service().webhook(
                payload("refund.failed", "processed", null),
                "valid-signature", "event-failed-wrong-status"));
        assertEquals("SUBMITTED", fixture.payment().getRefundStatus());
    }

    @Test
    void delayedRefundFailedWebhookCannotDowngradeProcessedRefund() throws Exception {
        Fixture fixture = fixture(true);
        fixture.service().webhook(payload("refund.processed", "processed", null),
                "valid-signature", "event-refund-processed");
        fixture.service().webhook(payload("refund.failed", "failed", null),
                "valid-signature", "event-refund-failed-late");
        assertEquals("PROCESSED", fixture.payment().getRefundStatus());
    }

    private Fixture fixture(boolean providerIdAlreadyRecorded) {
        PaymentRecord payment = new PaymentRecord(ORDER_ID, "user-123", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder("provider-order-123");
        payment.captured(PROVIDER_PAYMENT_ID);
        payment.beginRefund(IDEMPOTENCY_KEY);
        if (providerIdAlreadyRecorded) {
            payment.refundSubmitted(REFUND_ID);
        }

        PaymentRepository payments = mock(PaymentRepository.class);
        when(payments.findLockedByProviderPaymentId(PROVIDER_PAYMENT_ID))
                .thenReturn(Optional.of(payment));

        PaymentProvider provider = mock(PaymentProvider.class);
        when(provider.verifyWebhookSignature(anyString(), anyString())).thenReturn(true);

        ProcessedEventRepository processedEvents = mock(ProcessedEventRepository.class);
        when(processedEvents.claim(anyString())).thenReturn(1);
        RefundReconciliationAuditRepository refundAudit = mock(RefundReconciliationAuditRepository.class);
        RefundExecutionService refundExecution = mock(RefundExecutionService.class);
        PaymentReconciliationService paymentReconciliation = mock(PaymentReconciliationService.class);

        PaymentService service = new PaymentService(payments, provider, mock(OutboxService.class),
                new ObjectMapper(), processedEvents, refundAudit, refundExecution,
                paymentReconciliation, mock(PlatformTransactionManager.class), "razorpay", false, "development");

        return new Fixture(payment, service, processedEvents, payments);
    }

    private String payload(String event, String status, String receipt) {
        return payloadWithDetails(event, status, receipt, 12550, "INR");
    }

    private String payloadWithDetails(String event, String status, String receipt,
                                      long amount, String currency) {
        String receiptJson = receipt == null ? "null" : "\"" + receipt + "\"";
        return """
                {
                  "event": "%s",
                  "payload": {
                    "refund": {
                      "entity": {
                        "id": "%s",
                        "payment_id": "%s",
                        "amount": %d,
                        "currency": "%s",
                        "status": "%s",
                        "receipt": %s
                      }
                    }
                  }
                }
                """.formatted(event, REFUND_ID, PROVIDER_PAYMENT_ID, amount, currency, status, receiptJson);
    }

    private record Fixture(PaymentRecord payment, PaymentService service,
                           ProcessedEventRepository processedEvents, PaymentRepository servicePayments) {}
}
