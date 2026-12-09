package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.payment.api.PaymentDtos.VerifyRequest;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentRepository;
import com.shopsphere.payment.repo.RefundReconciliationAuditRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentServiceVerificationOwnershipTest {
    private static final String ORDER_ID = "order-owned";
    private static final String USER_ID = "customer-1";
    private static final String PROVIDER_ORDER_ID = "provider-order-owned";
    private static final String PROVIDER_PAYMENT_ID = "provider-payment-owned";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void customerCannotVerifyAnotherCustomersPayment() {
        Fixture f = fixture();
        authenticate("customer-2");
        when(f.payments.findByOrderIdAndUserId(ORDER_ID, "customer-2"))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> f.service.verify(request()));

        verify(f.payments).findByOrderIdAndUserId(ORDER_ID, "customer-2");
        verify(f.provider, never()).verifyCheckoutSignature(anyString(), anyString(), anyString());
        verify(f.provider, never()).fetchPayment(anyString());
        verify(f.payments, never()).findLockedByOrderIdAndUserId(anyString(), anyString());
        verifyNoInteractions(f.outbox);
    }

    @Test
    void ownerCanVerifyOnlyMatchingCapturedProviderPayment() {
        Fixture f = fixture();
        authenticate(USER_ID);
        when(f.payments.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(f.payment));
        when(f.provider.verifyCheckoutSignature(PROVIDER_ORDER_ID, PROVIDER_PAYMENT_ID, "signature"))
                .thenReturn(true);
        when(f.provider.fetchPayment(PROVIDER_PAYMENT_ID)).thenReturn(
                new PaymentProvider.ProviderPayment(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID,
                        "captured", 12550, "INR"));
        when(f.payments.findLockedByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(f.payment));

        var result = f.service.verify(request());

        assertEquals("CAPTURED", f.payment.getStatus());
        assertEquals(PROVIDER_PAYMENT_ID, f.payment.getProviderPaymentId());
        assertEquals(ORDER_ID, result.get("orderId"));
        verify(f.outbox).publishLater(eq(KafkaTopics.PAYMENT_EVENTS),
                eq("PaymentSucceeded"), eq(ORDER_ID), anyMap());
    }

    @Test
    void providerAmountMismatchCannotCapturePayment() {
        Fixture f = fixture();
        authenticate(USER_ID);
        when(f.payments.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(f.payment));
        when(f.provider.verifyCheckoutSignature(PROVIDER_ORDER_ID, PROVIDER_PAYMENT_ID, "signature"))
                .thenReturn(true);
        when(f.provider.fetchPayment(PROVIDER_PAYMENT_ID)).thenReturn(
                new PaymentProvider.ProviderPayment(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID,
                        "captured", 12549, "INR"));

        assertThrows(IllegalArgumentException.class, () -> f.service.verify(request()));

        assertEquals("PENDING", f.payment.getStatus());
        verify(f.payments, never()).findLockedByOrderIdAndUserId(anyString(), anyString());
        verifyNoInteractions(f.outbox);
    }

    @Test
    void invalidCheckoutSignatureCannotTriggerProviderLookupOrCapture() {
        Fixture f = fixture();
        authenticate(USER_ID);
        when(f.payments.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(f.payment));
        when(f.provider.verifyCheckoutSignature(PROVIDER_ORDER_ID, PROVIDER_PAYMENT_ID, "signature"))
                .thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> f.service.verify(request()));

        assertEquals("PENDING", f.payment.getStatus());
        verify(f.provider, never()).fetchPayment(anyString());
        verify(f.payments, never()).findLockedByOrderIdAndUserId(anyString(), anyString());
        verifyNoInteractions(f.outbox);
    }

    @Test
    void providerOrderMismatchCannotCapturePayment() {
        Fixture f = fixture();
        authenticate(USER_ID);
        when(f.payments.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(f.payment));
        when(f.provider.verifyCheckoutSignature(PROVIDER_ORDER_ID, PROVIDER_PAYMENT_ID, "signature"))
                .thenReturn(true);
        when(f.provider.fetchPayment(PROVIDER_PAYMENT_ID)).thenReturn(
                new PaymentProvider.ProviderPayment(PROVIDER_PAYMENT_ID, "different-provider-order",
                        "captured", 12550, "INR"));

        assertThrows(IllegalArgumentException.class, () -> f.service.verify(request()));

        assertEquals("PENDING", f.payment.getStatus());
        verify(f.payments, never()).findLockedByOrderIdAndUserId(anyString(), anyString());
        verifyNoInteractions(f.outbox);
    }

    @Test
    void providerCurrencyMismatchCannotCapturePayment() {
        Fixture f = fixture();
        authenticate(USER_ID);
        when(f.payments.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(f.payment));
        when(f.provider.verifyCheckoutSignature(PROVIDER_ORDER_ID, PROVIDER_PAYMENT_ID, "signature"))
                .thenReturn(true);
        when(f.provider.fetchPayment(PROVIDER_PAYMENT_ID)).thenReturn(
                new PaymentProvider.ProviderPayment(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID,
                        "captured", 12550, "USD"));

        assertThrows(IllegalArgumentException.class, () -> f.service.verify(request()));

        assertEquals("PENDING", f.payment.getStatus());
        verify(f.payments, never()).findLockedByOrderIdAndUserId(anyString(), anyString());
        verifyNoInteractions(f.outbox);
    }

    @Test
    void lockedPaymentSnapshotMustStillMatchAfterProviderNetworkCall() {
        Fixture f = fixture();
        authenticate(USER_ID);
        PaymentRecord changed = new PaymentRecord(ORDER_ID, USER_ID, "customer@example.com",
                "RAZORPAY", new BigDecimal("126.00"), "INR");
        changed.providerOrder(PROVIDER_ORDER_ID);

        when(f.payments.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(f.payment));
        when(f.provider.verifyCheckoutSignature(PROVIDER_ORDER_ID, PROVIDER_PAYMENT_ID, "signature"))
                .thenReturn(true);
        when(f.provider.fetchPayment(PROVIDER_PAYMENT_ID)).thenReturn(
                new PaymentProvider.ProviderPayment(PROVIDER_PAYMENT_ID, PROVIDER_ORDER_ID,
                        "captured", 12550, "INR"));
        when(f.payments.findLockedByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(changed));

        assertThrows(IllegalStateException.class, () -> f.service.verify(request()));

        assertEquals("PENDING", changed.getStatus());
        verifyNoInteractions(f.outbox);
    }

    private static void authenticate(String userId) {
        JwtPrincipal principal = new JwtPrincipal(userId, userId + "@example.com",
                false, Set.of("CUSTOMER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Set.of()));
    }

    private static VerifyRequest request() {
        return new VerifyRequest(ORDER_ID, PROVIDER_ORDER_ID, PROVIDER_PAYMENT_ID, "signature");
    }

    private static Fixture fixture() {
        PaymentRecord payment = new PaymentRecord(ORDER_ID, USER_ID, "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder(PROVIDER_ORDER_ID);
        PaymentRepository payments = mock(PaymentRepository.class);
        PaymentProvider provider = mock(PaymentProvider.class);
        OutboxService outbox = mock(OutboxService.class);
        PaymentService service = new PaymentService(payments, provider, outbox,
                new ObjectMapper(), mock(ProcessedEventRepository.class),
                mock(RefundReconciliationAuditRepository.class), mock(RefundExecutionService.class),
                mock(PaymentReconciliationService.class), mock(PlatformTransactionManager.class),
                "razorpay", false, "development");
        return new Fixture(payment, payments, provider, outbox, service);
    }

    private record Fixture(PaymentRecord payment, PaymentRepository payments,
                           PaymentProvider provider, OutboxService outbox, PaymentService service) {}
}
