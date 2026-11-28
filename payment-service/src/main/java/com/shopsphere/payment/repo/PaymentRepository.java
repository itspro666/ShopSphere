package com.shopsphere.payment.repo;

import com.shopsphere.payment.domain.PaymentRecord;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.Collection;
import java.util.List;

public interface PaymentRepository extends JpaRepository<PaymentRecord, String> {

    Optional<PaymentRecord> findByOrderId(String orderId);

    List<PaymentRecord> findTop100ByRefundStatusInOrderByCreatedAtDesc(Collection<String> statuses);

    Optional<PaymentRecord> findByOrderIdAndUserId(String orderId, String userId);

    Optional<PaymentRecord> findByProviderOrderId(String providerOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentRecord p where p.orderId = :orderId")
    Optional<PaymentRecord> findLockedByOrderId(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentRecord p where p.orderId = :orderId and p.userId = :userId")
    Optional<PaymentRecord> findLockedByOrderIdAndUserId(
            @Param("orderId") String orderId,
            @Param("userId") String userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentRecord p where p.providerPaymentId = :providerPaymentId")
    Optional<PaymentRecord> findLockedByProviderPaymentId(@Param("providerPaymentId") String providerPaymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentRecord p where p.providerOrderId = :providerOrderId")
    Optional<PaymentRecord> findLockedByProviderOrderId(@Param("providerOrderId") String providerOrderId);
}
