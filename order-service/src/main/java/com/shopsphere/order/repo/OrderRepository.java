package com.shopsphere.order.repo;

import com.shopsphere.order.domain.CustomerOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<CustomerOrder, String> {
    Optional<CustomerOrder> findByUserIdAndIdempotencyKey(String userId, String key);

    Optional<CustomerOrder> findByIdAndUserId(String id, String userId);

    Page<CustomerOrder> findAllByUserIdOrderByCreatedAtDescIdDesc(String userId, Pageable pageable);

    @Query("""
            select o from CustomerOrder o
            where (:status is null or o.status = :status)
              and (:paymentMethod is null or o.paymentMethod = :paymentMethod)
            order by o.createdAt desc, o.id desc
            """)
    Page<CustomerOrder> findAdminOrders(
            @Param("status") String status,
            @Param("paymentMethod") String paymentMethod,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> findLockedById(@Param("id") String id);
}
