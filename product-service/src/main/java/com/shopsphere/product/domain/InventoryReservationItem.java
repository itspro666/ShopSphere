package com.shopsphere.product.domain;
import jakarta.persistence.*;
@Entity @Table(name="inventory_reservation_items")
public class InventoryReservationItem {
 @Id @Column(length=36) private String id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="reservation_id",nullable=false) private InventoryReservation reservation;
 @Column(name="product_id",nullable=false,length=36) private String productId;
 @Column(nullable=false) private int quantity;
 protected InventoryReservationItem(){}
 InventoryReservationItem(InventoryReservation r,String productId,int quantity){this.id=java.util.UUID.randomUUID().toString();this.reservation=r;this.productId=productId;this.quantity=quantity;}
 public String getProductId(){return productId;}public int getQuantity(){return quantity;}
}
