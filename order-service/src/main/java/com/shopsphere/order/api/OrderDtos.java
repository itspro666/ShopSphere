package com.shopsphere.order.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

public final class OrderDtos {
    private OrderDtos() {}

    public record ItemRequest(
            @NotBlank @Size(max = 36) String productId,
            @Min(1) @Max(25) int quantity
    ) {
        public ItemRequest {
            if (productId != null) productId = productId.trim();
        }
    }

    /** India-only delivery address contract for the current INR storefront. */
    public record AddressRequest(
            @NotBlank @Size(max = 100) String recipientName,
            @NotBlank @Size(max = 180) String addressLine1,
            @Size(max = 180) String addressLine2,
            @NotBlank @Size(max = 80) String city,
            @NotBlank @Size(max = 80) String state,
            @NotBlank @Pattern(regexp = "[0-9]{6}") String postalCode,
            @NotBlank @Pattern(regexp = "(?i)India") String country,
            @Size(max = 180) String landmark
    ) {
        public AddressRequest {
            recipientName = trim(recipientName);
            addressLine1 = trim(addressLine1);
            addressLine2 = trimToNull(addressLine2);
            city = trim(city);
            state = trim(state);
            postalCode = trim(postalCode);
            country = trim(country);
            landmark = trimToNull(landmark);
        }
    }

    public record CreateOrderRequest(
            @NotEmpty @Size(max = 20) List<@Valid ItemRequest> items,
            @NotBlank @Pattern(regexp = "RAZORPAY|COD") String paymentMethod,
            @NotNull Boolean delivery,
            @Valid AddressRequest deliveryAddress
    ) {
        public CreateOrderRequest {
            if (paymentMethod != null) paymentMethod = paymentMethod.trim().toUpperCase(Locale.ROOT);
            if (items != null) items = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(items));
        }
    }

    public record CancelOrderRequest(
            @NotBlank @Size(min = 3, max = 300) String reason
    ) {
        public CancelOrderRequest {
            if (reason != null) reason = reason.trim();
        }
    }

    public record ItemView(String productId, String productName, int quantity, BigDecimal unitPrice) {}

    /** Phone is sourced from the verified user profile, never from the browser request. */
    public record AddressView(
            String recipientName,
            String phone,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String country,
            String landmark
    ) {}

    public record OrderView(
            String id,
            String userId,
            String userEmail,
            String status,
            String paymentMethod,
            BigDecimal totalAmount,
            String currency,
            String providerOrderId,
            String paymentKeyId,
            String failureReason,
            String cancellationReason,
            Instant cancelledAt,
            Instant createdAt,
            List<ItemView> items,
            AddressView deliveryAddress
    ) {}

    public record OrderHistoryPage(
            List<OrderView> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean last
    ) {}

    public record ProductView(
            String id,
            String sku,
            String name,
            String description,
            String category,
            BigDecimal price,
            int availableStock,
            String imageUrl
    ) {}

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }
}
