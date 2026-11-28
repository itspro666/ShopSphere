package com.shopsphere.user.service;

import com.shopsphere.user.domain.AdminBootstrapState;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.AdminBootstrapStateRepository;
import com.shopsphere.user.repo.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBootstrapServiceTest {

    private static final String TOKEN = "initial-admin-bootstrap-token-32-chars";
    private static final String EMAIL = "admin@example.com";

    @Test
    void promotesOnlyVerifiedCustomerAndConsumesBootstrapState() throws Exception {
        UserRepository users = mock(UserRepository.class);
        AdminBootstrapStateRepository states = mock(AdminBootstrapStateRepository.class);
        UserAccount account = new UserAccount("user-1", "Store Admin", EMAIL, "bcrypt-hash", null);
        AdminBootstrapState state = new AdminBootstrapState(1);

        when(states.findByIdForUpdate(1)).thenReturn(Optional.of(state));
        when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(account));

        service(users, states).provisionInitialAdmin(" ADMIN@example.com ", TOKEN, sha256(TOKEN));

        assertEquals("ADMIN", account.getRole());
        assertTrue(state.isCompleted());
        verify(users).findByEmailForUpdate(EMAIL);
    }

    @Test
    void rejectsIncorrectBootstrapTokenBeforeDatabaseAccess() {
        UserRepository users = mock(UserRepository.class);
        AdminBootstrapStateRepository states = mock(AdminBootstrapStateRepository.class);

        assertThrows(IllegalStateException.class,
                () -> service(users, states).provisionInitialAdmin(EMAIL, TOKEN, sha256("different-token-value-000000000000")));
        verifyNoInteractions(users, states);
    }

    @Test
    void userEntityRejectsPromotionWhenEmailIsNotVerified() {
        UserAccount account = new UserAccount("user-2", "Unverified", EMAIL, "bcrypt-hash", null);
        ReflectionTestUtils.setField(account, "emailVerified", false);

        assertThrows(IllegalStateException.class, account::promoteToAdmin);
        assertEquals("CUSTOMER", account.getRole());
    }

    @Test
    void userEntityRejectsPromotionWhenAccountIsDisabled() {
        UserAccount account = new UserAccount("user-3", "Disabled", EMAIL, "bcrypt-hash", null);
        ReflectionTestUtils.setField(account, "enabled", false);

        assertThrows(IllegalStateException.class, account::promoteToAdmin);
        assertEquals("CUSTOMER", account.getRole());
    }

    @Test
    void refusesASecondProvisioningAttempt() throws Exception {
        UserRepository users = mock(UserRepository.class);
        AdminBootstrapStateRepository states = mock(AdminBootstrapStateRepository.class);
        AdminBootstrapState state = new AdminBootstrapState(1);
        UserAccount firstAdmin = new UserAccount("user-1", "Store Admin", EMAIL, "bcrypt-hash", null);
        state.completeFor(firstAdmin, java.time.Instant.now());
        when(states.findByIdForUpdate(1)).thenReturn(Optional.of(state));

        assertThrows(IllegalStateException.class,
                () -> service(users, states).provisionInitialAdmin(EMAIL, TOKEN, sha256(TOKEN)));
        verifyNoInteractions(users);
    }

    private AdminBootstrapService service(UserRepository users, AdminBootstrapStateRepository states) {
        return new AdminBootstrapService(users, states);
    }

    private String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
