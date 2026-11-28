package com.shopsphere.order.api;

import com.shopsphere.order.api.OrderDtos.ItemRequest;
import com.shopsphere.order.service.CartService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cart")
public class CartController {
    private final CartService cart;

    public CartController(CartService cart) {
        this.cart = cart;
    }

    public record CartSnapshotRequest(
            @NotNull @Size(max = 20) List<@Valid ItemRequest> items
    ) {}

    @GetMapping
    public Map<String, Integer> get() {
        return cart.get();
    }

    @PostMapping("/items")
    public Map<String, Integer> add(@Valid @RequestBody ItemRequest item) {
        return cart.add(item);
    }

    /** Replaces the authenticated account cart atomically, including an empty snapshot. */
    @PutMapping("/snapshot")
    public Map<String, Integer> replaceSnapshot(@Valid @RequestBody CartSnapshotRequest request) {
        return cart.replaceSnapshot(request.items());
    }

    @DeleteMapping("/items/{productId}")
    public Map<String, Integer> remove(@PathVariable String productId) {
        return cart.remove(productId);
    }
}
