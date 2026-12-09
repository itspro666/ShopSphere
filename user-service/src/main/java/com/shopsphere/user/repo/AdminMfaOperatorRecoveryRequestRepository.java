package com.shopsphere.user.repo;

import com.shopsphere.user.domain.AdminMfaOperatorRecoveryRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AdminMfaOperatorRecoveryRequestRepository
        extends JpaRepository<AdminMfaOperatorRecoveryRequest, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from AdminMfaOperatorRecoveryRequest r where r.id = :id")
    Optional<AdminMfaOperatorRecoveryRequest> findByIdForUpdate(@Param("id") String id);
    List<AdminMfaOperatorRecoveryRequest> findByStatusAndExpiresAtAfterOrderByCreatedAtAsc(String status, Instant now);
    boolean existsByTargetUserIdAndStatusAndExpiresAtAfter(String targetUserId, String status, Instant now);
}
