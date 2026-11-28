package com.shopsphere.order.api;

import com.shopsphere.order.api.OrderDtos.ItemRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CartSnapshotRequestValidationTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsAnEmptySnapshotSoTheLastCartItemCanBeRemovedOnTheServer() {
        CartController.CartSnapshotRequest request = new CartController.CartSnapshotRequest(List.of());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void rejectsNullSnapshotItems() {
        CartController.CartSnapshotRequest request = new CartController.CartSnapshotRequest(null);

        assertEquals(1, validator.validate(request).size());
    }

    @Test
    void rejectsMoreThanTwentyDistinctItems() {
        List<ItemRequest> items = java.util.stream.IntStream.range(0, 21)
                .mapToObj(index -> new ItemRequest("product-" + index, 1))
                .toList();
        CartController.CartSnapshotRequest request = new CartController.CartSnapshotRequest(items);

        assertEquals(1, validator.validate(request).size());
    }

    @Test
    void validatesEachItemWithinTheSnapshot() {
        CartController.CartSnapshotRequest request = new CartController.CartSnapshotRequest(
                List.of(new ItemRequest("", 0))
        );

        assertTrue(validator.validate(request).size() >= 2);
    }
}
