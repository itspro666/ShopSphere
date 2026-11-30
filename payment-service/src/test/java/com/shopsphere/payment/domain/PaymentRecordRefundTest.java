package com.shopsphere.payment.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class PaymentRecordRefundTest {

    private PaymentRecord capturedPayment() {
        PaymentRecord payment = new PaymentRecord(
                "order-123", "user-123", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder("provider-order-123");
        payment.captured("provider-payment-123");
        return payment;
    }

    @Test
    void authoritativeCaptureCanRecoverPaymentAfterOutOfOrderFailure() {
        PaymentRecord payment = new PaymentRecord(
                "order-123", "user-123", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder("provider-order-123");
        payment.failed();

        payment.captured("provider-payment-123");

        assertEquals("CAPTURED", payment.getStatus());
        assertEquals("provider-payment-123", payment.getProviderPaymentId());
    }

    @Test
    void refundMustStartOnlyForCapturedPayment() {
        PaymentRecord payment = new PaymentRecord(
                "order-123", "user-123", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");

        assertThrows(IllegalStateException.class, () -> payment.beginRefund("refund-key-123"));
    }

    @Test
    void refundTransitionsFromPendingToSubmittedToProcessed() {
        PaymentRecord payment = capturedPayment();

        payment.beginRefund("refund-key-123");
        assertEquals("PENDING", payment.getRefundStatus());

        payment.refundSubmitted("refund-provider-123");
        assertEquals("SUBMITTED", payment.getRefundStatus());

        payment.refundProcessed("refund-provider-123");
        assertEquals("PROCESSED", payment.getRefundStatus());
    }

    @Test
    void refundFailureIsRecordedAndCannotBeSilentlyRetriedWithSameOperation() {
        PaymentRecord payment = capturedPayment();

        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");
        payment.refundFailed("refund-provider-123");

        assertEquals("FAILED", payment.getRefundStatus());
        assertThrows(IllegalStateException.class, () -> payment.beginRefund("refund-key-123"));
    }

    @Test
    void duplicateSubmissionIsIdempotentForSameRefundId() {
        PaymentRecord payment = capturedPayment();

        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");
        payment.refundSubmitted("refund-provider-123");

        assertEquals("SUBMITTED", payment.getRefundStatus());
        assertEquals("refund-provider-123", payment.getRefundProviderId());
    }

    @Test
    void outOfOrderCreatedWebhookCannotDowngradeProcessedRefund() {
        PaymentRecord payment = capturedPayment();

        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");
        payment.refundProcessed("refund-provider-123");
        payment.refundSubmitted("refund-provider-123");

        assertEquals("PROCESSED", payment.getRefundStatus());
    }

    @Test
    void providerReconciliationCanConfirmProcessedRefund() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");

        payment.reconcileRefund("refund-provider-123", "processed");

        assertEquals("PROCESSED", payment.getRefundStatus());
    }

    @Test
    void providerReconciliationDoesNotDowngradeProcessedRefund() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");
        payment.refundProcessed("refund-provider-123");

        payment.reconcileRefund("refund-provider-123", "pending");
        payment.reconcileRefund("refund-provider-123", "failed");

        assertEquals("PROCESSED", payment.getRefundStatus());
    }

    @Test
    void providerReconciliationRejectsUnknownStatus() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");

        assertThrows(IllegalArgumentException.class,
                () -> payment.reconcileRefund("refund-provider-123", "unknown"));
    }

    @Test
    void explicitRetryRequiresConfirmedFailureAndUsesNewIdempotencyKey() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");
        payment.refundFailed("refund-provider-123");

        payment.beginExplicitRefundRetry("refund-key-456");

        assertEquals("PENDING", payment.getRefundStatus());
        assertNull(payment.getRefundProviderId());
        assertEquals("refund-key-456", payment.getRefundIdempotencyKey());
    }

    @Test
    void explicitRetryCannotBeStartedWhileRefundOutcomeIsUncertain() {
        PaymentRecord payment = capturedPayment();
        payment.beginRefund("refund-key-123");

        assertThrows(IllegalStateException.class,
                () -> payment.beginExplicitRefundRetry("refund-key-456"));
    }

    @Test
    void mismatchedRefundIdIsRejected() {
        PaymentRecord payment = capturedPayment();

        payment.beginRefund("refund-key-123");
        payment.refundSubmitted("refund-provider-123");

        assertThrows(IllegalArgumentException.class,
                () -> payment.refundProcessed("another-refund"));
    }
}
