package com.shopsphere.payment.config;

import com.shopsphere.common.security.JwtAuthenticationFilter;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = com.shopsphere.payment.api.PaymentController.class,
        properties = "app.payment.provider=razorpay"
)
@ContextConfiguration(classes = {com.shopsphere.payment.api.PaymentController.class, SecurityConfig.class, JwtAuthenticationFilter.class})
class PaymentAdminSecurityTest {
    @Autowired private MockMvc mvc;
    @MockBean private JwtTokenService tokens;
    @MockBean private PaymentService payments;

    @Test
    void paymentReconciliationAuditRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/admin/payments/order-1/reconciliation-audit"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReadPaymentReconciliationAudit() throws Exception {
        mvc.perform(get("/api/admin/payments/order-1/reconciliation-audit"))
                .andExpect(status().isForbidden());
    }

    @Test
    void refundReconciliationRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/admin/payments/refunds/order-1/reconcile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotRetryAdministrativeRefund() throws Exception {
        mvc.perform(post("/api/admin/payments/refunds/order-1/retry"))
                .andExpect(status().isForbidden());
    }

    @Test
    void razorpayWebhookRemainsPublicAtHttpLayer() throws Exception {
        mvc.perform(post("/api/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", "0".repeat(64))
                        .header("x-razorpay-event-id", "event-1")
                        .content("{}"))
                .andExpect(status().isOk());
        verify(payments).webhook("{}", "0".repeat(64), "event-1");
    }

    @Test
    void paymentVerificationRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/payments/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotListAdministrativeRefundCases() throws Exception {
        mvc.perform(get("/api/admin/payments/refunds"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReadRefundAudit() throws Exception {
        mvc.perform(get("/api/admin/payments/refunds/order-1/audit"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReconcilePayment() throws Exception {
        mvc.perform(post("/api/admin/payments/order-1/reconcile"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotResumeAdministrativeRefund() throws Exception {
        mvc.perform(post("/api/admin/payments/refunds/order-1/resume"))
                .andExpect(status().isForbidden());
    }


    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachProtectedRefundCaseListing() throws Exception {
        when(payments.refundCases()).thenReturn(java.util.List.of());
        mvc.perform(get("/api/admin/payments/refunds"))
                .andExpect(status().isOk());
        verify(payments).refundCases();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachProtectedPaymentReconciliationAndRefundOperations() throws Exception {
        when(payments.paymentReconciliationAudit("order-1")).thenReturn(java.util.List.of());
        when(payments.reconcilePayment("order-1")).thenReturn(
                new com.shopsphere.payment.service.PaymentReconciliationService.PaymentReconciliationResult(
                        "order-1", "PENDING", null, false, "No captured payment found."));
        when(payments.refundAudit("order-1")).thenReturn(java.util.List.of());
        when(payments.reconcileRefund("order-1")).thenReturn(
                new com.shopsphere.payment.api.PaymentDtos.RefundCase(
                        "order-1", "payment-1", "PENDING", null, "125.50", "INR", null));
        when(payments.retryRefund("order-1")).thenReturn(java.util.Map.of("status", "REFUND_RETRY_SUBMITTED"));
        when(payments.resumeRefund("order-1")).thenReturn(
                java.util.Map.of("status", "REFUND_RETRY_SUBMITTED_WITH_EXISTING_KEY"));

        mvc.perform(get("/api/admin/payments/order-1/reconciliation-audit")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/payments/order-1/reconcile")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/payments/refunds/order-1/audit")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/payments/refunds/order-1/reconcile")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/payments/refunds/order-1/retry")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/payments/refunds/order-1/resume")).andExpect(status().isOk());

        verify(payments).paymentReconciliationAudit("order-1");
        verify(payments).reconcilePayment("order-1");
        verify(payments).refundAudit("order-1");
        verify(payments).reconcileRefund("order-1");
        verify(payments).retryRefund("order-1");
        verify(payments).resumeRefund("order-1");
    }


    @Test
    void everyAdministrativePaymentRouteRejectsAnonymousRequestsBeforeServiceInvocation() throws Exception {
        var requests = java.util.List.of(
                get("/api/admin/payments/order-1/reconciliation-audit"),
                post("/api/admin/payments/order-1/reconcile"),
                get("/api/admin/payments/refunds"),
                get("/api/admin/payments/refunds/order-1/audit"),
                post("/api/admin/payments/refunds/order-1/reconcile"),
                post("/api/admin/payments/refunds/order-1/retry"),
                post("/api/admin/payments/refunds/order-1/resume")
        );

        for (var request : requests) {
            mvc.perform(request).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(payments);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void everyAdministrativePaymentRouteRejectsCustomersBeforeServiceInvocation() throws Exception {
        var requests = java.util.List.of(
                get("/api/admin/payments/order-1/reconciliation-audit"),
                post("/api/admin/payments/order-1/reconcile"),
                get("/api/admin/payments/refunds"),
                get("/api/admin/payments/refunds/order-1/audit"),
                post("/api/admin/payments/refunds/order-1/reconcile"),
                post("/api/admin/payments/refunds/order-1/retry"),
                post("/api/admin/payments/refunds/order-1/resume")
        );

        for (var request : requests) {
            mvc.perform(request).andExpect(status().isForbidden());
        }
        verifyNoInteractions(payments);
    }


    @Test
    void nonHealthActuatorEndpointsAreNotAnonymous() throws Exception {
        mvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(payments);
    }

}
