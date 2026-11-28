package com.shopsphere.order.domain;
import jakarta.persistence.*;import java.math.BigDecimal;
@Entity @Table(name="order_items") public class OrderLine {
 @Id @Column(length=36) private String id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="order_id",nullable=false) private CustomerOrder order;
 @Column(name="product_id",nullable=false,length=36) private String productId;
 @Column(name="product_name",nullable=false,length=160) private String productName;
 @Column(nullable=false) private int quantity;
 @Column(name="unit_price",nullable=false,precision=12,scale=2) private BigDecimal unitPrice;
 protected OrderLine(){}
 OrderLine(CustomerOrder order,String productId,String name,int qty,BigDecimal price){this.id=java.util.UUID.randomUUID().toString();this.order=order;this.productId=productId;this.productName=name;this.quantity=qty;this.unitPrice=price;}
 public String getProductId(){return productId;}public String getProductName(){return productName;}public int getQuantity(){return quantity;}public BigDecimal getUnitPrice(){return unitPrice;}
}
