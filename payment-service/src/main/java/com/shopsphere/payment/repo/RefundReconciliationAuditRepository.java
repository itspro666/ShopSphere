package com.shopsphere.payment.repo;

import com.shopsphere.payment.domain.RefundReconciliationAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RefundReconciliationAuditRepository
        extends JpaRepository<RefundReconciliationAudit, String> {
    boolean existsByPaymentIdAndResultingRefundId(String paymentId, String resultingRefundId);
    List<RefundReconciliationAudit> findByOrderIdOrderByCreatedAtAsc(String orderId);
}
