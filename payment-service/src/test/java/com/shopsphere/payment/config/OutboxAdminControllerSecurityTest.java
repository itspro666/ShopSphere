package com.shopsphere.payment.config;

import com.shopsphere.common.outbox.OutboxAdminController;
import com.shopsphere.common.outbox.OutboxAdminService;
import com.shopsphere.common.security.JwtAuthenticationFilter;
import com.shopsphere.common.security.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = OutboxAdminController.class)
@ContextConfiguration(classes = {
        OutboxAdminController.class,
        SecurityConfig.class,
        JwtAuthenticationFilter.class
})
class OutboxAdminControllerSecurityTest {
    @Autowired
    private MockMvc mvc;

    @MockBean
    private JwtTokenService tokens;

    @MockBean
    private OutboxAdminService outbox;

    @Test
    void deadLetterListingRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/admin/outbox/dead"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(outbox);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotListDeadLetters() throws Exception {
        mvc.perform(get("/api/admin/outbox/dead"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(outbox);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanListDeadLetters() throws Exception {
        when(outbox.deadLetters()).thenReturn(List.of(
                new OutboxAdminService.DeadLetterSummary(
                        "event-1", "payments", "order-1", 8,
                        Instant.parse("2026-12-07T12:00:00Z"),
                        Instant.parse("2026-12-07T12:01:00Z"),
                        "MAX_ATTEMPTS_EXHAUSTED")));

        mvc.perform(get("/api/admin/outbox/dead"))
                .andExpect(status().isOk());

        verify(outbox).deadLetters();
    }

    @Test
    void replayRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/admin/outbox/event-1/replay"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(outbox);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReplayDeadLetters() throws Exception {
        mvc.perform(post("/api/admin/outbox/event-1/replay"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(outbox);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReplayDeadLetter() throws Exception {
        mvc.perform(post("/api/admin/outbox/event-1/replay"))
                .andExpect(status().isOk());

        verify(outbox).replay("event-1");
    }
}
