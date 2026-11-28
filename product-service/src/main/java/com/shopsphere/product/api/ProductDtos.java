package com.shopsphere.product.api;
import jakarta.validation.constraints.*;import java.math.BigDecimal;
public final class ProductDtos {
 private ProductDtos(){}
 public record CreateProduct(@NotBlank @Size(max=60) String sku,@NotBlank @Size(max=160) String name,@Size(max=2000) String description,@NotBlank @Size(max=80) String category,@NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal price,@Min(0) @Max(1000000) int stock,@Size(max=2048) String imageUrl){}
 public record ProductView(String id,String sku,String name,String description,String category,BigDecimal price,int availableStock,String imageUrl){}
}
