package com.shopsphere.payment.repo;

import com.shopsphere.payment.domain.PaymentReconciliationAudit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentReconciliationAuditRepository
        extends JpaRepository<PaymentReconciliationAudit, String> {
    java.util.List<PaymentReconciliationAudit> findByOrderIdOrderByCreatedAtAsc(String orderId);
}
