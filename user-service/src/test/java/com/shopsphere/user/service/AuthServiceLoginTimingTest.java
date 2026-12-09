package com.shopsphere.user.service;

import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.service.OtpService;
import com.shopsphere.user.repo.PendingRegistrationRepository;
import com.shopsphere.user.repo.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AuthServiceLoginTimingTest {

    @Test
    void unknownAccountStillPerformsPasswordHashVerification() {
        UserRepository users = mock(UserRepository.class);
        PendingRegistrationRepository pending = mock(PendingRegistrationRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        OtpService otp = mock(OtpService.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        AdminMfaService adminMfa = mock(AdminMfaService.class);
        when(encoder.encode(anyString())).thenReturn("process-local-dummy-hash");
        when(users.findByEmailForUpdate("missing@example.com")).thenReturn(Optional.empty());

        AuthService service = new AuthService(users, pending, encoder, otp, tokens, adminMfa);

        assertThrows(IllegalArgumentException.class, () -> service.login(
                new com.shopsphere.user.api.AuthDtos.LoginRequest(
                        "missing@example.com", "attempted-password")));

        verify(encoder).matches("attempted-password", "process-local-dummy-hash");
        verifyNoInteractions(tokens, adminMfa);
    }
}
