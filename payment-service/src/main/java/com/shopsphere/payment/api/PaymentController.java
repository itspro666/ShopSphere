package com.shopsphere.payment.api;

import com.shopsphere.payment.api.PaymentDtos.*;
import com.shopsphere.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Map;
import java.util.List;

@RestController
public class PaymentController {
    private static final int MAX_RAZORPAY_WEBHOOK_BODY_BYTES = 256 * 1024;
    private final PaymentService service;
    private final String mode;

    public PaymentController(PaymentService service,
                             @Value("${app.payment.provider}") String mode) {
        this.service = service;
        this.mode = mode;
    }

    @PostMapping("/api/payments/verify")
    public Map<String, Object> verify(@Valid @RequestBody VerifyRequest request) {
        return service.verify(request);
    }

    @PostMapping("/api/payments/mock/complete")
    public Map<String, Object> mock(@Valid @RequestBody MockCompleteRequest request) {
        return service.completeMock(request);
    }

    @PostMapping(value = "/api/webhooks/razorpay", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> webhook(
            @RequestBody String body,
            @RequestHeader("X-Razorpay-Signature") String signature,
            @RequestHeader("x-razorpay-event-id") String eventId) throws Exception {
        if (body == null || body.isEmpty()
                || body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_RAZORPAY_WEBHOOK_BODY_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "Razorpay webhook payload is empty or exceeds the 256 KiB limit");
        }
        if (signature == null || !signature.matches("[0-9a-f]{64}")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Razorpay webhook signature");
        }
        service.webhook(body, signature, eventId);
        return Map.of("status", "accepted");
    }

    @GetMapping("/api/admin/payments/{orderId}/reconciliation-audit")
    @PreAuthorize("hasRole('ADMIN')")
    public List<PaymentReconciliationAuditEntry> paymentReconciliationAudit(@PathVariable String orderId) {
        return service.paymentReconciliationAudit(orderId);
    }

    @PostMapping("/api/admin/payments/{orderId}/reconcile")
    @PreAuthorize("hasRole('ADMIN')")
    public com.shopsphere.payment.service.PaymentReconciliationService.PaymentReconciliationResult reconcilePayment(
            @PathVariable String orderId) {
        return service.reconcilePayment(orderId);
    }

    @GetMapping("/api/admin/payments/refunds")
    @PreAuthorize("hasRole('ADMIN')")
    public List<RefundCase> refundCases() {
        return service.refundCases();
    }

    @GetMapping("/api/admin/payments/refunds/{orderId}/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public List<RefundAuditEntry> refundAudit(@PathVariable String orderId) {
        return service.refundAudit(orderId);
    }

    @PostMapping("/api/admin/payments/refunds/{orderId}/reconcile")
    @PreAuthorize("hasRole('ADMIN')")
    public RefundCase reconcileRefund(@PathVariable String orderId) {
        return service.reconcileRefund(orderId);
    }

    @PostMapping("/api/admin/payments/refunds/{orderId}/retry")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> retryRefund(@PathVariable String orderId) {
        return service.retryRefund(orderId);
    }

    @PostMapping("/api/admin/payments/refunds/{orderId}/resume")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> resumeRefund(@PathVariable String orderId) {
        return service.resumeRefund(orderId);
    }

    @GetMapping("/api/payments/mode")
    public Map<String, String> mode() {
        return Map.of("provider", mode,
                "warning", "Mock mode is a development simulation, not a real charge.");
    }
}
