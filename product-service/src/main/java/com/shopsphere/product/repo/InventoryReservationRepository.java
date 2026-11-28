package com.shopsphere.product.repo;

import com.shopsphere.product.domain.InventoryReservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, String> {
    Optional<InventoryReservation> findByOrderId(String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from InventoryReservation r where r.orderId = :orderId")
    Optional<InventoryReservation> findLockedByOrderId(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from InventoryReservation r where r.status = 'RESERVED' " +
            "and r.expiresAt <= :now order by r.expiresAt asc")
    List<InventoryReservation> findExpiredReservations(@Param("now") Instant now, Pageable pageable);

    @Query("select count(i) from InventoryReservation r join r.items i " +
            "where i.productId = :productId and r.status in ('RESERVED', 'EXPIRY_PENDING')")
    long countOpenReservationItemsForProduct(@Param("productId") String productId);
}
