package com.shopsphere.payment.api;

import com.shopsphere.payment.api.PaymentDtos.RefundCase;
import com.shopsphere.payment.service.PaymentService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Restricted operational endpoints for investigating and reconciling provider refunds.
 * No endpoint here creates a new refund attempt.
 */
@RestController
@RequestMapping("/api/admin/refunds")
@PreAuthorize("hasRole('ADMIN')")
public class AdminRefundController {
    private final PaymentService payments;

    public AdminRefundController(PaymentService payments) {
        this.payments = payments;
    }

    @GetMapping
    public List<RefundCase> cases() {
        return payments.refundCases();
    }

    @PostMapping("/{orderId}/reconcile")
    public RefundCase reconcile(@PathVariable String orderId) {
        return payments.reconcileRefund(orderId);
    }
}
