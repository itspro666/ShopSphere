package com.shopsphere.order.service;

import com.shopsphere.order.api.OrderDtos.AddressRequest;
import com.shopsphere.order.domain.CustomerOrder;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class OrderCheckoutReplayTest {

    private AddressRequest address(String line1) {
        return new AddressRequest("Faijan", line1, null, "Bengaluru", "Karnataka",
                "560001", "India", null);
    }

    private CustomerOrder deliveryOrder() {
        return new CustomerOrder("user-1", "customer@example.com", "RAZORPAY",
                new BigDecimal("125.00"), "checkout-key", address("10 Main Road"),
                "+919999999999", "fingerprint", 12L);
    }

    @Test
    void acceptsSameCheckoutOptionsAfterCartWasCleared() {
        assertTrue(OrderService.matchesCheckoutOptions(
                deliveryOrder(), "razorpay", true, address("10 Main Road")));
    }

    @Test
    void rejectsChangedPaymentMethodAfterCartWasCleared() {
        assertFalse(OrderService.matchesCheckoutOptions(
                deliveryOrder(), "COD", true, address("10 Main Road")));
    }

    @Test
    void rejectsChangedDeliveryAddressAfterCartWasCleared() {
        assertFalse(OrderService.matchesCheckoutOptions(
                deliveryOrder(), "RAZORPAY", true, address("11 Main Road")));
    }

    @Test
    void rejectsMissingDeliveryAddressForPreviouslyDeliveredOrder() {
        assertFalse(OrderService.matchesCheckoutOptions(
                deliveryOrder(), "RAZORPAY", true, null));
    }

    @Test
    void acceptsPickupReplayOnlyWhenBothAddressesAreAbsent() {
        CustomerOrder pickup = new CustomerOrder("user-1", "customer@example.com", "COD",
                new BigDecimal("50.00"), "checkout-key");
        assertTrue(OrderService.matchesCheckoutOptions(pickup, "COD", false, null));
        assertFalse(OrderService.matchesCheckoutOptions(pickup, "COD", true, address("10 Main Road")));
    }
}
