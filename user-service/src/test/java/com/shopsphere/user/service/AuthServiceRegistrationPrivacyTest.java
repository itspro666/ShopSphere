package com.shopsphere.user.service;

import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.repo.PendingRegistrationRepository;
import com.shopsphere.user.repo.UserRepository;
import com.shopsphere.user.service.OtpService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyString;

class AuthServiceRegistrationPrivacyTest {

    @Test
    void duplicateEmailUsesSameGenericResponseWithoutSendingOtp() {
        UserRepository users = mock(UserRepository.class);
        PendingRegistrationRepository pending = mock(PendingRegistrationRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        OtpService otp = mock(OtpService.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        AdminMfaService adminMfa = mock(AdminMfaService.class);
        when(users.existsByEmail("existing@example.com")).thenReturn(true);

        AuthService service = new AuthService(users, pending, encoder, otp, tokens, adminMfa);

        String response = service.requestRegistration(
                new com.shopsphere.user.api.AuthDtos.RegisterRequest(
                        "Existing", "existing@example.com", "StrongPassword1!", null));

        assertEquals("If the address can be registered, a verification code will be sent.", response);
        verifyNoInteractions(pending, otp);
        verify(encoder).encode(anyString());
    }
}
