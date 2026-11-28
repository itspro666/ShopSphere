package com.shopsphere.order.service;

import com.shopsphere.order.api.OrderDtos.AddressRequest;
import com.shopsphere.order.api.OrderDtos.CreateOrderRequest;
import com.shopsphere.order.api.OrderDtos.ItemRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class IdempotencyFingerprintTest {
    @Test
    void ignoresCartItemOrdering() {
        CreateOrderRequest first = new CreateOrderRequest(
                List.of(new ItemRequest("product-b", 2), new ItemRequest("product-a", 1)),
                "COD", false, null
        );
        CreateOrderRequest reordered = new CreateOrderRequest(
                List.of(new ItemRequest("product-a", 1), new ItemRequest("product-b", 2)),
                "COD", false, null
        );

        assertEquals(IdempotencyFingerprint.from(first), IdempotencyFingerprint.from(reordered));
    }

    @Test
    void changesWhenOrderMeaningChanges() {
        CreateOrderRequest first = new CreateOrderRequest(
                List.of(new ItemRequest("product-a", 1)), "COD", false, null
        );
        CreateOrderRequest changedQuantity = new CreateOrderRequest(
                List.of(new ItemRequest("product-a", 2)), "COD", false, null
        );
        CreateOrderRequest changedPayment = new CreateOrderRequest(
                List.of(new ItemRequest("product-a", 1)), "RAZORPAY", false, null
        );

        assertNotEquals(IdempotencyFingerprint.from(first), IdempotencyFingerprint.from(changedQuantity));
        assertNotEquals(IdempotencyFingerprint.from(first), IdempotencyFingerprint.from(changedPayment));
    }

    @Test
    void includesDeliveryAddressInFingerprint() {
        AddressRequest firstAddress = new AddressRequest(
                "Customer", "1 Main Street", null, "Bengaluru", "Karnataka", "560001", "India", null
        );
        AddressRequest secondAddress = new AddressRequest(
                "Customer", "2 Main Street", null, "Bengaluru", "Karnataka", "560001", "India", null
        );
        CreateOrderRequest first = new CreateOrderRequest(
                List.of(new ItemRequest("product-a", 1)), "COD", true, firstAddress
        );
        CreateOrderRequest changedAddress = new CreateOrderRequest(
                List.of(new ItemRequest("product-a", 1)), "COD", true, secondAddress
        );

        assertNotEquals(IdempotencyFingerprint.from(first), IdempotencyFingerprint.from(changedAddress));
    }
}
