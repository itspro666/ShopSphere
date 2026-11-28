package com.shopsphere.product.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "inventory_reservations", uniqueConstraints =
        @UniqueConstraint(name = "uk_inventory_reservation_order", columnNames = "order_id"))
public class InventoryReservation {
    public static final String RESERVED = "RESERVED";
    public static final String EXPIRY_PENDING = "EXPIRY_PENDING";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String RELEASED = "RELEASED";

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "order_id", nullable = false, length = 36)
    private String orderId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<InventoryReservationItem> items = new ArrayList<>();

    protected InventoryReservation() { }

    public InventoryReservation(String orderId, Instant expiresAt) {
        if (orderId == null || orderId.isBlank()) throw new IllegalArgumentException("Order ID is required");
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            throw new IllegalArgumentException("Reservation expiry must be in the future");
        }
        this.id = UUID.randomUUID().toString();
        this.orderId = orderId;
        this.status = RESERVED;
        this.createdAt = Instant.now();
        this.expiresAt = expiresAt;
    }

    /** Compatibility constructor for existing internal callers and tests. */
    public InventoryReservation(String orderId) {
        this(orderId, Instant.now().plusSeconds(15 * 60));
    }

    public void addItem(Product product, int quantity) {
        if (!RESERVED.equals(status)) throw new IllegalStateException("Reservation is not open");
        items.add(new InventoryReservationItem(this, product.getId(), quantity));
    }

    public void markExpiryPending() {
        if (RESERVED.equals(status)) status = EXPIRY_PENDING;
    }

    public void confirm() {
        if (RESERVED.equals(status) || EXPIRY_PENDING.equals(status)) status = CONFIRMED;
    }

    public void release() {
        if (RESERVED.equals(status) || EXPIRY_PENDING.equals(status)) status = RELEASED;
    }

    public List<InventoryReservationItem> getItems() { return items; }
    public String getOrderId() { return orderId; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
}
