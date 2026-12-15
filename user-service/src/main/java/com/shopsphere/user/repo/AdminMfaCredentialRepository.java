package com.shopsphere.user.repo;

import com.shopsphere.user.domain.AdminMfaCredential;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AdminMfaCredentialRepository extends JpaRepository<AdminMfaCredential, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select credential from AdminMfaCredential credential where credential.userId = :userId")
    Optional<AdminMfaCredential> findByUserIdForUpdate(@Param("userId") String userId);
}
