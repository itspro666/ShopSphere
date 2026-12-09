package com.shopsphere.payment.service;

import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentReconciliationAuditRepository;
import com.shopsphere.payment.repo.PaymentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentReconciliationServiceTest {
    private static final String ORDER_ID = "order-reconcile";
    private static final String USER_ID = "admin-1";
    private static final String PROVIDER_ORDER_ID = "provider-order-reconcile";
    private static final String PROVIDER_PAYMENT_ID = "provider-payment-reconcile";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void noCapturedProviderAttemptLeavesLocalPaymentUnchanged() {
        Fixture f = fixture();

        var result = f.service.reconcile(ORDER_ID);

        assertEquals("PENDING", result.paymentStatus());
        assertFalse(result.reconciled());
        assertEquals("PENDING", f.payment.getStatus());
        verify(f.provider).fetchPaymentsForOrder(PROVIDER_ORDER_ID);
        verify(f.payments, never()).findLockedByOrderId(anyString());
        verifyNoInteractions(f.outbox, f.audit);
    }

    @Test
    void multipleCapturedProviderAttemptsRequireManualInvestigation() {
        Fixture f = fixture();
        when(f.provider.fetchPaymentsForOrder(PROVIDER_ORDER_ID)).thenReturn(List.of(
                providerPayment(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID, 12550, "INR"),
                providerPayment("provider-payment-2", PROVIDER_ORDER_ID, 12550, "INR")));

        assertThrows(IllegalStateException.class, () -> f.service.reconcile(ORDER_ID));

        assertEquals("PENDING", f.payment.getStatus());
        verify(f.payments, never()).findLockedByOrderId(anyString());
        verifyNoInteractions(f.outbox, f.audit);
    }

    @Test
    void capturedProviderAttemptWithMismatchedAmountCannotReconcile() {
        Fixture f = fixture();
        when(f.provider.fetchPaymentsForOrder(PROVIDER_ORDER_ID)).thenReturn(List.of(
                providerPayment(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID, 12549, "INR")));

        assertThrows(IllegalStateException.class, () -> f.service.reconcile(ORDER_ID));

        assertEquals("PENDING", f.payment.getStatus());
        verify(f.payments, never()).findLockedByOrderId(anyString());
        verifyNoInteractions(f.outbox, f.audit);
    }

    @Test
    void exactProviderCaptureIsReconciledWithAuditAndOutboxEvent() {
        Fixture f = fixture();
        authenticateAdmin();
        when(f.provider.fetchPaymentsForOrder(PROVIDER_ORDER_ID)).thenReturn(List.of(
                providerPayment(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID, 12550, "INR")));
        when(f.payments.findLockedByOrderId(ORDER_ID)).thenReturn(Optional.of(f.payment));

        var result = f.service.reconcile(ORDER_ID);

        assertEquals("CAPTURED", result.paymentStatus());
        assertTrue(result.reconciled());
        assertEquals(PROVIDER_PAYMENT_ID, result.providerPaymentId());
        assertEquals("CAPTURED", f.payment.getStatus());
        verify(f.audit).save(argThat(audit -> ORDER_ID.equals(audit.getOrderId())
                && USER_ID.equals(audit.getActorUserId())
                && PROVIDER_PAYMENT_ID.equals(audit.getProviderPaymentId())
                && "PENDING".equals(audit.getPreviousStatus())
                && "CAPTURED".equals(audit.getResultingStatus())));
        verify(f.outbox).publishLater(eq(KafkaTopics.PAYMENT_EVENTS), eq("PaymentSucceeded"),
                eq(ORDER_ID), anyMap());
    }

    private static PaymentProvider.ProviderPayment providerPayment(
            String id, String orderId, long amount, String currency) {
        return new PaymentProvider.ProviderPayment(id, orderId, "captured", amount, currency);
    }

    private static void authenticateAdmin() {
        JwtPrincipal principal = new JwtPrincipal(USER_ID, "admin@example.com", true, Set.of("ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Set.of()));
    }

    private static Fixture fixture() {
        PaymentRecord payment = new PaymentRecord(ORDER_ID, "customer-1", "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder(PROVIDER_ORDER_ID);
        PaymentRepository payments = mock(PaymentRepository.class);
        when(payments.findByOrderId(ORDER_ID)).thenReturn(Optional.of(payment));
        PaymentProvider provider = mock(PaymentProvider.class);
        when(provider.fetchPaymentsForOrder(PROVIDER_ORDER_ID)).thenReturn(List.of());
        OutboxService outbox = mock(OutboxService.class);
        PaymentReconciliationAuditRepository audit = mock(PaymentReconciliationAuditRepository.class);
        PaymentReconciliationService service = new PaymentReconciliationService(
                payments, provider, outbox, audit, mock(PlatformTransactionManager.class));
        return new Fixture(payment, payments, provider, outbox, audit, service);
    }

    private record Fixture(PaymentRecord payment, PaymentRepository payments,
                           PaymentProvider provider, OutboxService outbox,
                           PaymentReconciliationAuditRepository audit,
                           PaymentReconciliationService service) {}
}
