package com.shopsphere.order.api;

import com.shopsphere.order.api.OrderDtos.AddressRequest;
import com.shopsphere.order.api.OrderDtos.CreateOrderRequest;
import com.shopsphere.order.api.OrderDtos.CancelOrderRequest;
import com.shopsphere.order.api.OrderDtos.OrderHistoryPage;
import com.shopsphere.order.api.OrderDtos.OrderView;
import com.shopsphere.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    public record CheckoutRequest(
            @NotBlank @Pattern(regexp = "RAZORPAY|COD") String paymentMethod,
            @NotNull Boolean delivery,
            @Valid AddressRequest deliveryAddress
    ) {
        public CheckoutRequest {
            if (paymentMethod != null) paymentMethod = paymentMethod.trim().toUpperCase(java.util.Locale.ROOT);
        }
    }

    @PostMapping
    public OrderView create(
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader("Authorization") String authorization,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        return service.create(request, key, authorization);
    }

    @PostMapping("/checkout")
    public OrderView checkout(
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader("Authorization") String authorization,
            @Valid @RequestBody CheckoutRequest request
    ) {
        return service.checkout(request.paymentMethod(), request.delivery(), request.deliveryAddress(), key, authorization);
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public OrderHistoryPage adminHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentMethod
    ) {
        return service.adminHistory(page, size, status, paymentMethod);
    }

    @GetMapping
    public OrderHistoryPage history(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return service.history(page, size);
    }

    @PostMapping("/{id}/cancel")
    public OrderView cancel(
            @PathVariable String id,
            @Valid @RequestBody CancelOrderRequest request
    ) {
        return service.cancel(id, request);
    }

    @GetMapping("/{id}")
    public OrderView get(@PathVariable String id) {
        return service.get(id);
    }
}
