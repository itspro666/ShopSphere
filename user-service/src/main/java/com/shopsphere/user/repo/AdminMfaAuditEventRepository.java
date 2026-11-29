package com.shopsphere.user.repo;

import com.shopsphere.user.domain.AdminMfaAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminMfaAuditEventRepository extends JpaRepository<AdminMfaAuditEvent, Long> {
}
