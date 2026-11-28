package com.shopsphere.payment.repo;

import com.shopsphere.payment.domain.RefundReconciliationAudit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundReconciliationAuditRepository
        extends JpaRepository<RefundReconciliationAudit, String> {
    boolean existsByPaymentIdAndResultingRefundId(String paymentId, String resultingRefundId);
}
