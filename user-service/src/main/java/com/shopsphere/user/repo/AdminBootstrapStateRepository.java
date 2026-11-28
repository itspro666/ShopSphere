package com.shopsphere.user.repo;

import com.shopsphere.user.domain.AdminBootstrapState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AdminBootstrapStateRepository extends JpaRepository<AdminBootstrapState, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select bootstrapState from AdminBootstrapState bootstrapState where bootstrapState.id = :id")
    Optional<AdminBootstrapState> findByIdForUpdate(@Param("id") Integer id);
}
