package com.shopsphere.product.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "products", uniqueConstraints = @UniqueConstraint(name = "uk_products_sku", columnNames = "sku"))
public class Product {
    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 60)
    private String sku;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 2000)
    private String description;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "available_stock", nullable = false)
    private int availableStock;

    @Column(nullable = false)
    private boolean active;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Product() { }

    public Product(String sku, String name, String description, String category, BigDecimal price, int stock) {
        this(sku, name, description, category, price, stock, null);
    }

    public Product(String sku, String name, String description, String category,
                   BigDecimal price, int stock, String imageUrl) {
        this.id = UUID.randomUUID().toString();
        this.sku = sku;
        this.name = name;
        this.description = description;
        this.imageUrl = imageUrl;
        this.category = category;
        this.price = price;
        this.availableStock = stock;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }
    public String getCategory() { return category; }
    public BigDecimal getPrice() { return price; }
    public int getAvailableStock() { return availableStock; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }

    /** Updates catalogue attributes only. Stock changes go through inventory operations. */
    public void updateCatalogueDetails(String sku, String name, String description,
                                       String category, BigDecimal price, String imageUrl) {
        this.sku = sku;
        this.name = name;
        this.description = description;
        this.category = category;
        this.price = price;
        this.imageUrl = imageUrl;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void reserve(int quantity) {
        if (quantity <= 0 || availableStock < quantity) {
            throw new IllegalStateException("Insufficient stock for " + sku);
        }
        availableStock -= quantity;
    }

    public void release(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Released quantity must be positive");
        }
        availableStock += quantity;
    }
}
