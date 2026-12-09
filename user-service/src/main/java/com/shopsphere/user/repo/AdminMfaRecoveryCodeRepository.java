package com.shopsphere.user.repo;

import com.shopsphere.user.domain.AdminMfaRecoveryCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AdminMfaRecoveryCodeRepository extends JpaRepository<AdminMfaRecoveryCode, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select code from AdminMfaRecoveryCode code where code.userId = :userId and code.usedAt is null")
    List<AdminMfaRecoveryCode> findUnusedByUserIdForUpdate(@Param("userId") String userId);

    @Modifying
    @Query("delete from AdminMfaRecoveryCode code where code.userId = :userId")
    void deleteAllForUser(@Param("userId") String userId);
}
