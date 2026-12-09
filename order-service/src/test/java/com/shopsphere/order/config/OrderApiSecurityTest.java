package com.shopsphere.order.config;

import com.shopsphere.common.security.JwtAuthenticationFilter;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.order.service.CartService;
import com.shopsphere.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        com.shopsphere.order.api.OrderController.class,
        com.shopsphere.order.api.CartController.class
})
@ContextConfiguration(classes = {com.shopsphere.order.api.OrderController.class, com.shopsphere.order.api.CartController.class, SecurityConfig.class, JwtAuthenticationFilter.class})
class OrderApiSecurityTest {
    @Autowired private MockMvc mvc;
    @MockBean private JwtTokenService tokens;
    @MockBean private OrderService orders;
    @MockBean private CartService cart;

    @Test
    void orderHistoryRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
    }

    @Test
    void cartReadRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void authenticatedCustomerCanReachTheirOrderHistoryHandler() throws Exception {
        mvc.perform(get("/api/orders")).andExpect(status().isOk());
        verify(orders).history(0, 20);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void authenticatedCustomerCanReachTheirCartHandler() throws Exception {
        mvc.perform(get("/api/cart")).andExpect(status().isOk());
        verify(cart).get();
    }

    @Test
    void orderDetailRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/orders/order-1")).andExpect(status().isUnauthorized());
    }

    @Test
    void orderCancellationRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/orders/order-1/cancel")
                        .contentType("application/json")
                        .content("{\"reason\":\"Changed my mind\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void authenticatedCustomerCanReachOrderDetailHandler() throws Exception {
        mvc.perform(get("/api/orders/order-1")).andExpect(status().isOk());
        verify(orders).get("order-1");
    }




    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReachAdminOrderQueue() throws Exception {
        mvc.perform(get("/api/orders/admin")).andExpect(status().isForbidden());
        verifyNoInteractions(orders);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachAdminOrderQueueHandler() throws Exception {
        mvc.perform(get("/api/orders/admin?page=1&size=10&status=confirmed&paymentMethod=razorpay"))
                .andExpect(status().isOk());
        verify(orders).adminHistory(1, 10, "confirmed", "razorpay");
    }


}
