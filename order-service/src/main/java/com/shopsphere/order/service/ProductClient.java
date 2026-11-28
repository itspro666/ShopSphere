package com.shopsphere.order.service;
import com.shopsphere.order.api.OrderDtos.ProductView;import org.springframework.beans.factory.annotation.Value;import org.springframework.stereotype.Component;import org.springframework.web.client.RestClient;
@Component public class ProductClient {
 private final RestClient client;
 public ProductClient(@Value("${app.services.product-url:http://localhost:8082}") String url){client=RestClient.builder().baseUrl(url).build();}
 public ProductView get(String id){ProductView p=client.get().uri("/api/products/{id}",id).retrieve().body(ProductView.class);if(p==null)throw new IllegalStateException("Product service returned no product");return p;}
}
