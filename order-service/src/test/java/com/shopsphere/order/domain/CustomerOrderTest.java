package com.shopsphere.order.domain;

import com.shopsphere.order.api.OrderDtos.AddressRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CustomerOrderTest {
    @Test
    void startsPendingInventoryAndCanConfirm() {
        CustomerOrder order = new CustomerOrder("user", "a@example.com", "COD",
                new BigDecimal("10.00"), "idem-1");

        assertEquals("PENDING_INVENTORY", order.getStatus());
        order.confirm();
        assertEquals("CONFIRMED", order.getStatus());
    }

    @Test
    void cancellationPreservesReason() {
        CustomerOrder order = new CustomerOrder("user", "a@example.com", "RAZORPAY",
                new BigDecimal("100.00"), "idem-2");

        order.cancel("payment failed");

        assertEquals("CANCELLED", order.getStatus());
        assertEquals("payment failed", order.getFailureReason());
    }

    @Test
    void snapshotsVerifiedPhoneAndDeliveryAddressAtOrderCreation() {
        AddressRequest address = new AddressRequest(
                " Customer ", " 12 MG Road ", null, " Bengaluru ", " Karnataka ",
                "560001", "India", " Near Metro "
        );
        CustomerOrder order = new CustomerOrder("user", "a@example.com", "COD",
                new BigDecimal("359.00"), "idem-3", address, "+919876543210", "a".repeat(64), 7L);

        assertEquals("Customer", order.getDeliveryAddress().recipientName());
        assertEquals("+919876543210", order.getDeliveryAddress().phone());
        assertEquals("12 MG Road", order.getDeliveryAddress().addressLine1());
        assertEquals("Near Metro", order.getDeliveryAddress().landmark());
        assertNull(order.getDeliveryAddress().addressLine2());
        assertEquals("a".repeat(64), order.getRequestFingerprint());
        assertEquals(7L, order.getCartRevision());
    }

    @Test
    void customerCanCancelCodOrderBeforeConfirmationAndCancellationIsAuditable() {
        CustomerOrder order = new CustomerOrder("user", "a@example.com", "COD",
                new BigDecimal("100.00"), "idem-cancel-1");

        order.cancelByCustomer("Changed my mind");

        assertEquals("CANCELLED", order.getStatus());
        assertEquals("Changed my mind", order.getCancellationReason());
        assertNotNull(order.getCancelledAt());
    }

    @Test
    void customerCannotCancelOnlinePaymentOrder() {
        CustomerOrder order = new CustomerOrder("user", "a@example.com", "RAZORPAY",
                new BigDecimal("100.00"), "idem-cancel-2");

        assertThrows(IllegalStateException.class, () -> order.cancelByCustomer("Changed my mind"));
        assertEquals("PENDING_INVENTORY", order.getStatus());
    }

    @Test
    void customerCannotCancelConfirmedCodOrder() {
        CustomerOrder order = new CustomerOrder("user", "a@example.com", "COD",
                new BigDecimal("100.00"), "idem-cancel-3");
        order.confirm();

        assertThrows(IllegalStateException.class, () -> order.cancelByCustomer("Changed my mind"));
        assertEquals("CONFIRMED", order.getStatus());
    }
}
