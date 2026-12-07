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
        PaymentProvider provider = mock(PaymentProvider.class);
        OutboxService outbox = mock(OutboxService.class);
        RefundReconciliationAuditRepository audit = mock(RefundReconciliationAuditRepository.class);
        RefundExecutionService service = new RefundExecutionService(
                payments, provider, outbox, audit, mock(PlatformTransactionManager.class));
        return new Fixture(payment, provider, outbox, audit, service);
    }

    private record Fixture(PaymentRecord payment, PaymentProvider provider, OutboxService outbox,
                           RefundReconciliationAuditRepository audit, RefundExecutionService service) {}
}
