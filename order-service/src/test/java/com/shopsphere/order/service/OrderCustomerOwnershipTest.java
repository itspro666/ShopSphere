package com.shopsphere.order.service;

import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.order.api.OrderDtos.CancelOrderRequest;
import com.shopsphere.order.domain.CustomerOrder;
import com.shopsphere.order.repo.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderCustomerOwnershipTest {
    @Mock OrderRepository orders;
    @Mock ProductClient products;
    @Mock UserClient users;
    @Mock OutboxService outbox;
    @Mock CartService cart;
    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders, products, users, outbox, cart);
        authenticateCustomer();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void orderDetailLookupIsScopedToAuthenticatedCustomer() {
        CustomerOrder order = orderFor("customer-1");
        when(orders.findByIdAndUserId("order-1", "customer-1")).thenReturn(Optional.of(order));

        var result = service.get("order-1");

        assertEquals("customer-1", result.userId());
        verify(orders).findByIdAndUserId("order-1", "customer-1");
        verify(orders, never()).findById("order-1");
    }

    @Test
    void orderDetailDoesNotRevealAnotherCustomersOrder() {
        when(orders.findByIdAndUserId("order-1", "customer-1")).thenReturn(Optional.empty());

        assertThrows(java.util.NoSuchElementException.class, () -> service.get("order-1"));

        verify(orders).findByIdAndUserId("order-1", "customer-1");
        verifyNoInteractions(outbox);
    }

    @Test
    void customerCannotCancelAnotherCustomersOrderOrPublishCancellationEvent() {
        when(orders.findLockedById("order-1")).thenReturn(Optional.of(orderFor("customer-2")));

        assertThrows(java.util.NoSuchElementException.class,
                () -> service.cancel("order-1", new CancelOrderRequest("Changed my mind")));

        verify(orders).findLockedById("order-1");
        verifyNoInteractions(outbox);
    }

    @Test
    void customerCancellationPublishesEventOnlyForTheirOwnCodOrder() {
        CustomerOrder order = orderFor("customer-1");
        when(orders.findLockedById("order-1")).thenReturn(Optional.of(order));

        var result = service.cancel("order-1", new CancelOrderRequest("Changed my mind"));

        assertEquals("CANCELLED", result.status());
        assertEquals("Changed my mind", result.cancellationReason());
        verify(outbox).publishLater(
                eq(com.shopsphere.common.events.KafkaTopics.ORDER_EVENTS),
                eq("OrderCancelled"),
                eq(order.getId()),
                argThat(payload -> payload instanceof java.util.Map<?, ?> event
                        && "customer-1@example.com".equals(event.get("userEmail"))
                        && "Changed my mind".equals(event.get("reason"))
                        && "CUSTOMER".equals(event.get("source")))
        );
    }

    private CustomerOrder orderFor(String userId) {
        return new CustomerOrder(userId, userId + "@example.com", "COD",
                new BigDecimal("125.00"), "idempotency-" + userId);
    }

    private void authenticateCustomer() {
        JwtPrincipal principal = new JwtPrincipal("customer-1", "customer-1@example.com", true, Set.of("CUSTOMER"));
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
