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

    @Test
    void orderLookupIsScopedToAuthenticatedCustomerAndHidesForeignOrder() {
        var repository = org.mockito.Mockito.mock(com.shopsphere.order.repo.OrderRepository.class);
        var products = org.mockito.Mockito.mock(ProductClient.class);
        var users = org.mockito.Mockito.mock(UserClient.class);
        var outbox = org.mockito.Mockito.mock(com.shopsphere.common.outbox.OutboxService.class);
        var cart = org.mockito.Mockito.mock(CartService.class);
        var service = new OrderService(repository, products, users, outbox, cart);
        var principal = new com.shopsphere.common.security.JwtPrincipal(
                "customer-current", "current@example.com", true, java.util.Set.of("CUSTOMER"));
        var authentication = new org.springframework.security.authentication
                .UsernamePasswordAuthenticationToken(principal, null, java.util.List.of());
        var previous = org.springframework.security.core.context.SecurityContextHolder.getContext();
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
        try {
            org.mockito.Mockito.when(repository.findByIdAndUserId("order-owned-by-someone-else", "customer-current"))
                    .thenReturn(java.util.Optional.empty());

            assertThrows(java.util.NoSuchElementException.class,
                    () -> service.get("order-owned-by-someone-else"));

            org.mockito.Mockito.verify(repository)
                    .findByIdAndUserId("order-owned-by-someone-else", "customer-current");
            org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
                    .findById("order-owned-by-someone-else");
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
            if (previous.getAuthentication() != null) {
                org.springframework.security.core.context.SecurityContextHolder.setContext(previous);
            }
        }
    }


    @Test
    void customerCannotCancelAnotherCustomersOrder() {
        var repository = org.mockito.Mockito.mock(com.shopsphere.order.repo.OrderRepository.class);
        var products = org.mockito.Mockito.mock(ProductClient.class);
        var users = org.mockito.Mockito.mock(UserClient.class);
        var outbox = org.mockito.Mockito.mock(com.shopsphere.common.outbox.OutboxService.class);
        var cart = org.mockito.Mockito.mock(CartService.class);
        var service = new OrderService(repository, products, users, outbox, cart);
        var foreignOrder = new CustomerOrder("different-customer", "other@example.com", "COD",
                new BigDecimal("50.00"), "foreign-key");
        org.mockito.Mockito.when(repository.findLockedById(foreignOrder.getId()))
                .thenReturn(java.util.Optional.of(foreignOrder));
        setAuthenticatedCustomer("customer-current");

        try {
            assertThrows(java.util.NoSuchElementException.class, () -> service.cancel(
                    foreignOrder.getId(),
                    new com.shopsphere.order.api.OrderDtos.CancelOrderRequest("Changed my mind")));

            org.mockito.Mockito.verify(repository).findLockedById(foreignOrder.getId());
            org.mockito.Mockito.verifyNoInteractions(outbox);
            assertEquals("PENDING_INVENTORY", foreignOrder.getStatus());
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

    @Test
    void orderHistoryQueryIsAlwaysScopedToAuthenticatedCustomer() {
        var repository = org.mockito.Mockito.mock(com.shopsphere.order.repo.OrderRepository.class);
        var products = org.mockito.Mockito.mock(ProductClient.class);
        var users = org.mockito.Mockito.mock(UserClient.class);
        var outbox = org.mockito.Mockito.mock(com.shopsphere.common.outbox.OutboxService.class);
        var cart = org.mockito.Mockito.mock(CartService.class);
        var service = new OrderService(repository, products, users, outbox, cart);
        setAuthenticatedCustomer("customer-current");
        try {
            org.mockito.Mockito.when(repository.findAllByUserIdOrderByCreatedAtDescIdDesc(
                    org.mockito.ArgumentMatchers.eq("customer-current"),
                    org.mockito.ArgumentMatchers.any(org.springframework.data.domain.Pageable.class)))
                    .thenReturn(org.springframework.data.domain.Page.empty(
                            org.springframework.data.domain.PageRequest.of(0, 20)));

            var result = service.history(0, 20);

            assertEquals(0, result.totalElements());
            org.mockito.Mockito.verify(repository).findAllByUserIdOrderByCreatedAtDescIdDesc(
                    "customer-current", org.springframework.data.domain.PageRequest.of(0, 20));
            org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
                    .findAll(org.mockito.ArgumentMatchers.any(org.springframework.data.domain.Pageable.class));
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

    private void setAuthenticatedCustomer(String userId) {
        var principal = new com.shopsphere.common.security.JwtPrincipal(
                userId, "customer@example.com", true, java.util.Set.of("CUSTOMER"));
        var authentication = new org.springframework.security.authentication
                .UsernamePasswordAuthenticationToken(principal, null, java.util.List.of());
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
    }

}
