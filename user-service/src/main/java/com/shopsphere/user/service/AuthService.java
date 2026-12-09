package com.shopsphere.user.service;

import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.user.api.AuthDtos.*;
import com.shopsphere.user.domain.*;
import com.shopsphere.user.repo.*;
import com.shopsphere.common.security.JwtTokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AuthService {
    private final UserRepository users;
    private final PendingRegistrationRepository pending;
    private final PasswordEncoder encoder;
    private final OtpService otp;
    private final JwtTokenService tokens;
    private final AdminMfaService adminMfa;
    private final String dummyPasswordHash;

    public AuthService(UserRepository users, PendingRegistrationRepository pending,
                       PasswordEncoder encoder, OtpService otp, JwtTokenService tokens,
                       AdminMfaService adminMfa) {
        this.users = users;
        this.pending = pending;
        this.encoder = encoder;
        this.otp = otp;
        this.tokens = tokens;
        this.adminMfa = adminMfa;
        // Perform the same BCrypt work for unknown accounts as for known accounts.
        // The random value is never used for authentication and its hash is process-local.
        this.dummyPasswordHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public String requestRegistration(RegisterRequest request) {
        String email = norm(request.email());
        if (users.existsByEmail(email)) {
            // Keep registration responses uniform to avoid disclosing whether an email is registered.
            return "If the address can be registered, a verification code will be sent.";
        }
        pending.save(new PendingRegistration(email, request.name().trim(),
                encoder.encode(request.password()), blankToNull(request.phone())));
        otp.sendEmail(email, "EMAIL_VERIFICATION");
        return "If the address can be registered, a verification code will be sent.";
    }

    @Transactional
    public AuthResponse verifyRegistration(VerifyEmailRequest request) {
        String email = norm(request.email());
        if (!otp.verify(email, "EMAIL_VERIFICATION", request.otp())) {
            throw new IllegalArgumentException("Invalid or expired code");
        }
        PendingRegistration registration = pending.findById(email)
                .orElseThrow(() -> new IllegalArgumentException("Registration request expired; start again"));
        if (users.existsByEmail(email)) {
            throw new IllegalArgumentException("Account already exists");
        }
        UserAccount user = users.save(new UserAccount(UUID.randomUUID().toString(),
                registration.getName(), email, registration.getPasswordHash(), registration.getPhone()));
        pending.delete(registration);
        return token(user, false);
    }

    @Transactional
    public LoginResult login(LoginRequest request) {
        UserAccount user = users.findByEmailForUpdate(norm(request.email())).orElse(null);
        if (user == null) {
            // Avoid a fast path for unknown emails that would make account discovery
            // possible through response-time differences.
            encoder.matches(request.password(), dummyPasswordHash);
            throw new IllegalArgumentException("Invalid email or password");
        }
        if (!encoder.matches(request.password(), user.getPasswordHash())
                || !user.isEnabled() || !user.isEmailVerified()) {
            throw new IllegalArgumentException("Invalid email or password");
        }

        if ("ADMIN".equals(user.getRole())) {
            boolean enrolled = adminMfa.isEnabled(user.getId());
            String ticket = adminMfa.issueLoginTicket(user, !enrolled);
            String status = enrolled ? "ADMIN_MFA_REQUIRED" : "ADMIN_MFA_ENROLLMENT_REQUIRED";
            return LoginResult.adminMfaRequired(status, ticket, 300);
        }
        return LoginResult.authenticated(token(user, false));
    }

    @Transactional
    public String requestPasswordReset(String email) {
        String normalized = norm(email);
        users.findByEmail(normalized).ifPresent(user -> {
            try {
                otp.sendEmail(normalized, "PASSWORD_RESET");
            } catch (OtpCooldownException cooldown) {
                // Keep account-existence responses uniform.
            }
        });
        return "If the account exists, a password reset code has been sent.";
    }

    @Transactional
    public void resetPassword(ForgotResetRequest request) {
        String email = norm(request.email());
        if (!otp.verify(email, "PASSWORD_RESET", request.otp())) {
            throw new IllegalArgumentException("Invalid or expired code");
        }
        UserAccount user = users.findByEmailForUpdate(email)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired code"));
        user.setPasswordHash(encoder.encode(request.newPassword()));
        // Increment before commit: if Redis is unavailable the DB transaction rolls back.
        // If the DB commit subsequently fails, forcing a re-login is safe.
        tokens.revokeAllSessions(user.getId());
    }

    @Transactional
    public String requestPhoneOtp(String phone) {
        var principal = CurrentUser.require();
        UserAccount user = users.findById(principal.userId()).orElseThrow();
        user.setPhone(phone);
        otp.sendSms(phone, "PHONE_VERIFICATION");
        return "Phone verification code sent.";
    }

    @Transactional
    public AuthResponse verifyPhone(String code) {
        var principal = CurrentUser.require();
        UserAccount user = users.findById(principal.userId()).orElseThrow();
        if (user.getPhone() == null) throw new IllegalStateException("Add a phone number first");
        if (!otp.verify(user.getPhone(), "PHONE_VERIFICATION", code)) {
            throw new IllegalArgumentException("Invalid or expired code");
        }
        user.verifyPhone();
        return token(user, principal.adminMfaAuthenticated());
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        var principal = CurrentUser.require();
        UserAccount user = users.findByIdForUpdate(principal.userId()).orElseThrow();
        if (!encoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
        user.setPasswordHash(encoder.encode(request.newPassword()));
        tokens.revokeAllSessions(user.getId());
    }

    private AuthResponse token(UserAccount user, boolean adminMfaAuthenticated) {
        if ("ADMIN".equals(user.getRole()) && !adminMfaAuthenticated) {
            throw new IllegalStateException("Administrator sessions require completed MFA");
        }
        String token = tokens.issue(user.getId(), user.getEmail(),
                user.isPhoneVerified(), List.of(user.getRole()), adminMfaAuthenticated);
        return new AuthResponse(token, "Bearer", tokens.getExpirySeconds(),
                user.getId(), user.getEmail(), user.isPhoneVerified(), user.getRole());
    }

    private String norm(String email) {
        return email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
