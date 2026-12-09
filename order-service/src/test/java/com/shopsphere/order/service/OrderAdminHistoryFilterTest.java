package com.shopsphere.order.service;

import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.order.api.OrderDtos.OrderHistoryPage;
import com.shopsphere.order.repo.OrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderAdminHistoryFilterTest {

    @Test
    void normalizesFiltersAndCapsPageSizeBeforeQuerying() {
        OrderRepository repository = mock(OrderRepository.class);
        when(repository.findAdminOrders("CONFIRMED", "RAZORPAY", PageRequest.of(2, 50)))
                .thenReturn(Page.empty(PageRequest.of(2, 50)));
        OrderService service = new OrderService(
                repository,
                mock(ProductClient.class),
                mock(UserClient.class),
                mock(OutboxService.class),
                mock(CartService.class)
        );

        OrderHistoryPage result = service.adminHistory(2, 500, " confirmed ", "razorpay");

        assertEquals(2, result.page());
        assertEquals(50, result.size());
        verify(repository).findAdminOrders("CONFIRMED", "RAZORPAY", PageRequest.of(2, 50));
    }

    @Test
    void blankFiltersAreTreatedAsUnfiltered() {
        OrderRepository repository = mock(OrderRepository.class);
        when(repository.findAdminOrders(null, null, PageRequest.of(0, 20)))
                .thenReturn(Page.empty(PageRequest.of(0, 20)));
        OrderService service = new OrderService(
                repository,
                mock(ProductClient.class),
                mock(UserClient.class),
                mock(OutboxService.class),
                mock(CartService.class)
        );

        service.adminHistory(0, 20, " ", null);

        verify(repository).findAdminOrders(null, null, PageRequest.of(0, 20));
    }

    @Test
    void rejectsUnknownStatusAndPaymentMethodFilters() {
        OrderService service = new OrderService(
                mock(OrderRepository.class),
                mock(ProductClient.class),
                mock(UserClient.class),
                mock(OutboxService.class),
                mock(CartService.class)
        );

        assertThrows(IllegalArgumentException.class, () -> service.adminHistory(0, 20, "REFUNDED", null));
        assertThrows(IllegalArgumentException.class, () -> service.adminHistory(0, 20, null, "BANK_TRANSFER"));
    }
}
