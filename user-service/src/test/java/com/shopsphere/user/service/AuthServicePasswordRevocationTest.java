package com.shopsphere.user.service;

import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.api.AuthDtos.ChangePasswordRequest;
import com.shopsphere.user.api.AuthDtos.ForgotResetRequest;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.PendingRegistrationRepository;
import com.shopsphere.user.repo.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServicePasswordRevocationTest {
    private static final String USER_ID = "customer-1";
    private static final String EMAIL = "customer@example.com";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void changePasswordRequiresCurrentPasswordAndRevokesAllSessions() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        OtpService otp = mock(OtpService.class);
        UserAccount user = user();
        when(users.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
        when(encoder.matches("old-password", "old-hash")).thenReturn(true);
        when(encoder.encode("NewPassword1!")).thenReturn("new-hash");
        authenticate();

        AuthService service = service(users, encoder, tokens, otp);
        service.changePassword(new ChangePasswordRequest("old-password", "NewPassword1!"));

        assertEquals("new-hash", user.getPasswordHash());
        verify(tokens).revokeAllSessions(USER_ID);
        verify(users).findByIdForUpdate(USER_ID);
    }

    @Test
    void incorrectCurrentPasswordDoesNotChangePasswordOrRevokeSessions() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        UserAccount user = user();
        when(users.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
        when(encoder.matches("wrong-password", "old-hash")).thenReturn(false);
        authenticate();

        AuthService service = service(users, encoder, tokens, mock(OtpService.class));
        assertThrows(IllegalArgumentException.class, () ->
                service.changePassword(new ChangePasswordRequest("wrong-password", "NewPassword1!")));

        assertEquals("old-hash", user.getPasswordHash());
        verify(tokens, never()).revokeAllSessions(anyString());
        verify(encoder, never()).encode(anyString());
    }

    @Test
    void passwordResetConsumesOtpChangesHashAndRevokesAllSessions() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        OtpService otp = mock(OtpService.class);
        UserAccount user = user();
        when(otp.verify(EMAIL, "PASSWORD_RESET", "123456")).thenReturn(true);
        when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(user));
        when(encoder.encode("NewPassword1!")).thenReturn("reset-hash");

        AuthService service = service(users, encoder, tokens, otp);
        service.resetPassword(new ForgotResetRequest(EMAIL, "123456", "NewPassword1!"));

        assertEquals("reset-hash", user.getPasswordHash());
        verify(otp).verify(EMAIL, "PASSWORD_RESET", "123456");
        verify(tokens).revokeAllSessions(USER_ID);
    }

    @Test
    void invalidPasswordResetCodeCannotChangePasswordOrRevokeSessions() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        OtpService otp = mock(OtpService.class);
        when(otp.verify(EMAIL, "PASSWORD_RESET", "123456")).thenReturn(false);

        AuthService service = service(users, encoder, tokens, otp);
        assertThrows(IllegalArgumentException.class, () ->
                service.resetPassword(new ForgotResetRequest(EMAIL, "123456", "NewPassword1!")));

        verify(users, never()).findByEmailForUpdate(anyString());
        verify(tokens, never()).revokeAllSessions(anyString());
        verify(encoder, never()).encode(anyString());
    }

    private static AuthService service(UserRepository users, PasswordEncoder encoder,
                                       JwtTokenService tokens, OtpService otp) {
        when(encoder.encode(anyString())).thenReturn("dummy-hash");
        return new AuthService(users, mock(PendingRegistrationRepository.class),
                encoder, otp, tokens, mock(AdminMfaService.class));
    }

    private static UserAccount user() {
        return new UserAccount(USER_ID, "Customer", EMAIL, "old-hash", null);
    }

    private static void authenticate() {
        JwtPrincipal principal = new JwtPrincipal(USER_ID, EMAIL, false, Set.of("CUSTOMER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Set.of()));
    }
}
