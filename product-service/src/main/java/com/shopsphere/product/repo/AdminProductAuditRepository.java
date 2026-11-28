package com.shopsphere.product.repo;

import com.shopsphere.product.domain.AdminProductAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminProductAuditRepository extends JpaRepository<AdminProductAudit, String> {
    Page<AdminProductAudit> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
