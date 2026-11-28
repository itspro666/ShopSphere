package com.shopsphere.product.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "product_admin_audit")
public class AdminProductAudit {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "product_id", nullable = false, length = 36)
    private String productId;

    @Column(nullable = false, length = 60)
    private String sku;

    @Column(name = "product_name", nullable = false, length = 160)
    private String productName;

    @Column(name = "product_description", length = 2000)
    private String productDescription;

    @Column(name = "product_category", nullable = false, length = 80)
    private String productCategory;

    @Column(name = "product_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal productPrice;

    @Column(name = "available_stock", nullable = false)
    private int availableStock;

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    @Column(name = "action_type", nullable = false, length = 32)
    private String action;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "actor_user_id", nullable = false, length = 36)
    private String actorUserId;

    @Column(name = "actor_email", nullable = false, length = 190)
    private String actorEmail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AdminProductAudit() { }

    public AdminProductAudit(Product product, String action, String reason,
                             String actorUserId, String actorEmail) {
        this.id = UUID.randomUUID().toString();
        this.productId = product.getId();
        this.sku = product.getSku();
        this.productName = product.getName();
        this.productDescription = product.getDescription();
        this.productCategory = product.getCategory();
        this.productPrice = product.getPrice();
        this.availableStock = product.getAvailableStock();
        this.imageUrl = product.getImageUrl();
        this.action = action;
        this.reason = reason;
        this.actorUserId = actorUserId;
        this.actorEmail = actorEmail;
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getProductId() { return productId; }
    public String getSku() { return sku; }
    public String getProductName() { return productName; }
    public String getProductDescription() { return productDescription; }
    public String getProductCategory() { return productCategory; }
    public BigDecimal getProductPrice() { return productPrice; }
    public int getAvailableStock() { return availableStock; }
    public String getImageUrl() { return imageUrl; }
    public String getAction() { return action; }
    public String getReason() { return reason; }
    public String getActorUserId() { return actorUserId; }
    public String getActorEmail() { return actorEmail; }
    public Instant getCreatedAt() { return createdAt; }
}
