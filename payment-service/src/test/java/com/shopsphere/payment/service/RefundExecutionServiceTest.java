package com.shopsphere.payment.service;

import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentRepository;
import com.shopsphere.payment.repo.RefundReconciliationAuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RefundExecutionServiceTest {
    private static final String ORDER_ID = "order-late-refund";
    private static final String PROVIDER_PAYMENT_ID = "provider-payment-late-refund";

    @Test
    void latePaymentRefundUsesStableIdempotencyKeyAndPublishesProviderResult() {
        Fixture f = fixture(capturedPayment());
        String expectedKey = UUID.nameUUIDFromBytes(("shopsphere-late-refund:" + ORDER_ID)
                .getBytes(StandardCharsets.UTF_8)).toString();
        String expectedReceipt = "r-" + expectedKey;
        when(f.provider.refund(PROVIDER_PAYMENT_ID, 12550, expectedKey, expectedReceipt, "INR"))
                .thenReturn(new PaymentProvider.ProviderRefund(
                        "refund-1", "processed", PROVIDER_PAYMENT_ID, 12550, "INR", expectedReceipt));

        f.service.executeLatePaymentRefund(ORDER_ID);

        assertEquals("PROCESSED", f.payment.getRefundStatus());
        assertEquals("refund-1", f.payment.getRefundProviderId());
        assertEquals(expectedKey, f.payment.getRefundIdempotencyKey());
        verify(f.provider).refund(PROVIDER_PAYMENT_ID, 12550, expectedKey, expectedReceipt, "INR");
        verify(f.audit, times(2)).save(any());
        verify(f.outbox).publishLater(eq(KafkaTopics.PAYMENT_EVENTS), eq("RefundProcessed"),
                eq(ORDER_ID), anyMap());
    }

    @Test
    void alreadySubmittedOrProcessedLateRefundDoesNotCallProviderAgain() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("stable-existing-key");
        payment.refundSubmitted("refund-existing");
        payment.refundProcessed("refund-existing");
        Fixture f = fixture(payment);

        f.service.executeLatePaymentRefund(ORDER_ID);

        verifyNoInteractions(f.provider, f.audit, f.outbox);
        assertEquals("PROCESSED", payment.getRefundStatus());
    }

    @Test
    void mismatchedProviderRefundResponseLeavesAttemptPendingForReconciliation() {
        Fixture f = fixture(capturedPayment());
        when(f.provider.refund(anyString(), anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(new PaymentProvider.ProviderRefund(
                        "refund-wrong", "processed", "different-payment", 12550, "INR", "wrong-receipt"));

        assertThrows(IllegalStateException.class, () -> f.service.executeLatePaymentRefund(ORDER_ID));

        assertEquals("PENDING", f.payment.getRefundStatus());
        assertNull(f.payment.getRefundProviderId());
        assertNotNull(f.payment.getRefundIdempotencyKey());
        verifyNoInteractions(f.outbox);
    }

    @Test
    void latePaymentRefundRejectsPaymentThatWasNotCaptured() {
        PaymentRecord payment = new PaymentRecord(ORDER_ID, "customer-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder("provider-order");
        Fixture f = fixture(payment);

        assertThrows(IllegalStateException.class, () -> f.service.executeLatePaymentRefund(ORDER_ID));

        verifyNoInteractions(f.provider, f.audit, f.outbox);
    }

    @Test
    void resumeUncertainRefundReusesPersistedKeyAndReceipt() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("uncertain-key-123");
        Fixture f = fixture(payment);
        when(f.provider.refund(PROVIDER_PAYMENT_ID, 12550, "uncertain-key-123",
                "r-uncertain-key-123", "INR"))
                .thenReturn(new PaymentProvider.ProviderRefund("refund-resumed", "pending",
                        PROVIDER_PAYMENT_ID, 12550, "INR", "r-uncertain-key-123"));

        f.service.resumeUncertainRefund(ORDER_ID, "admin-1");

        assertEquals("uncertain-key-123", payment.getRefundIdempotencyKey());
        assertEquals("refund-resumed", payment.getRefundProviderId());
        assertEquals("SUBMITTED", payment.getRefundStatus());
        verify(f.provider).refund(PROVIDER_PAYMENT_ID, 12550, "uncertain-key-123",
                "r-uncertain-key-123", "INR");
        verify(f.outbox).publishLater(eq(KafkaTopics.PAYMENT_EVENTS), eq("RefundSubmitted"),
                eq(ORDER_ID), anyMap());
    }

    @Test
    void reconcileUncertainRefundRequiresUniqueMatchingProviderReceipt() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("uncertain-key-456");
        Fixture f = fixture(payment);
        when(f.provider.fetchRefundsForPayment(PROVIDER_PAYMENT_ID)).thenReturn(List.of(
                new PaymentProvider.ProviderRefund("refund-reconciled", "processed",
                        PROVIDER_PAYMENT_ID, 12550, "INR", "r-uncertain-key-456")));

        var result = f.service.reconcileRefund(ORDER_ID, "admin-1");

        assertEquals("PROCESSED", result.refundStatus());
        assertEquals("refund-reconciled", result.providerRefundId());
        assertEquals("PROCESSED", payment.getRefundStatus());
        verify(f.provider).fetchRefundsForPayment(PROVIDER_PAYMENT_ID);
        verify(f.audit).save(argThat(audit -> "RECONCILE".equals(audit.getAction())
                && "admin-1".equals(audit.getActorUserId())));
    }

    @Test
    void reconciliationRejectsMultipleRefundsMatchingTheSameAttemptReceipt() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("uncertain-key-789");
        Fixture f = fixture(payment);
        when(f.provider.fetchRefundsForPayment(PROVIDER_PAYMENT_ID)).thenReturn(List.of(
                new PaymentProvider.ProviderRefund("refund-one", "processed",
                        PROVIDER_PAYMENT_ID, 12550, "INR", "r-uncertain-key-789"),
                new PaymentProvider.ProviderRefund("refund-two", "processed",
                        PROVIDER_PAYMENT_ID, 12550, "INR", "r-uncertain-key-789")));

        assertThrows(IllegalStateException.class,
                () -> f.service.reconcileRefund(ORDER_ID, "admin-1"));

        assertEquals("PENDING", payment.getRefundStatus());
        assertNull(payment.getRefundProviderId());
        verify(f.payments, never()).findLockedByOrderId(anyString());
        verifyNoInteractions(f.audit, f.outbox);
    }

    @Test
    void failedRefundRetryIsRefusedUnlessProviderStillConfirmsFailure() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("previous-refund-key");
        payment.refundSubmitted("previous-refund-id");
        payment.refundFailed("previous-refund-id");
        Fixture f = fixture(payment);
        when(f.provider.fetchRefund("previous-refund-id")).thenReturn(
                new PaymentProvider.ProviderRefund("previous-refund-id", "processed",
                        PROVIDER_PAYMENT_ID, 12550, "INR", "r-previous-refund-key"));

        assertThrows(IllegalStateException.class,
                () -> f.service.retryFailedRefund(ORDER_ID, "admin-1"));

        assertEquals("FAILED", payment.getRefundStatus());
        assertEquals("previous-refund-id", payment.getRefundProviderId());
        verify(f.provider, never()).refund(anyString(), anyLong(), anyString(), anyString(), anyString());
        verifyNoInteractions(f.audit, f.outbox);
    }

    @Test
    void retryFailedRefundCreatesNewKeyOnlyAfterProviderConfirmsFailure() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("previous-refund-key");
        payment.refundSubmitted("previous-refund-id");
        payment.refundFailed("previous-refund-id");
        Fixture f = fixture(payment);
        when(f.provider.fetchRefund("previous-refund-id")).thenReturn(
                new PaymentProvider.ProviderRefund("previous-refund-id", "failed",
                        PROVIDER_PAYMENT_ID, 12550, "INR", "r-previous-refund-key"));
        when(f.provider.refund(eq(PROVIDER_PAYMENT_ID), eq(12550L), anyString(), anyString(), eq("INR")))
                .thenAnswer(invocation -> {
                    String key = invocation.getArgument(2);
                    String receipt = invocation.getArgument(3);
                    return new PaymentProvider.ProviderRefund("refund-retry", "pending",
                            PROVIDER_PAYMENT_ID, 12550, "INR", receipt);
                });

        f.service.retryFailedRefund(ORDER_ID, "admin-1");

        assertNotEquals("previous-refund-key", payment.getRefundIdempotencyKey());
        assertEquals("refund-retry", payment.getRefundProviderId());
        assertEquals("SUBMITTED", payment.getRefundStatus());
        verify(f.provider).fetchRefund("previous-refund-id");
        verify(f.provider).refund(eq(PROVIDER_PAYMENT_ID), eq(12550L),
                eq(payment.getRefundIdempotencyKey()), eq("r-" + payment.getRefundIdempotencyKey()), eq("INR"));
        verify(f.outbox).publishLater(eq(KafkaTopics.PAYMENT_EVENTS), eq("RefundSubmitted"),
                eq(ORDER_ID), anyMap());
    }

    private static PaymentRecord capturedPayment() {
        PaymentRecord payment = new PaymentRecord(ORDER_ID, "customer-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder("provider-order");
        payment.captured(PROVIDER_PAYMENT_ID);
        return payment;
    }

    private static Fixture fixture(PaymentRecord payment) {
        PaymentRepository payments = mock(PaymentRepository.class);
        when(payments.findLockedByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        when(payments.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        PaymentProvider provider = mock(PaymentProvider.class);
        OutboxService outbox = mock(OutboxService.class);
        RefundReconciliationAuditRepository audit = mock(RefundReconciliationAuditRepository.class);
        RefundExecutionService service = new RefundExecutionService(
                payments, provider, outbox, audit, mock(PlatformTransactionManager.class));
        return new Fixture(payment, payments, provider, outbox, audit, service);
    }

    private record Fixture(PaymentRecord payment, PaymentRepository payments, PaymentProvider provider, OutboxService outbox,
                           RefundReconciliationAuditRepository audit, RefundExecutionService service) {}
}
