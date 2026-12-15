package com.shopsphere.user.service;

import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.domain.AdminMfaCredential;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.AdminMfaAuditEventRepository;
import com.shopsphere.user.repo.AdminMfaCredentialRepository;
import com.shopsphere.user.repo.AdminMfaOperatorRecoveryRequestRepository;
import com.shopsphere.user.repo.AdminMfaRecoveryCodeRepository;
import com.shopsphere.user.repo.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminMfaRecoveryCodeRegenerationTest {

    @SuppressWarnings("unchecked")
    @Test
    void requiresFreshTotpAndRotatesRecoveryCodesOnlyAfterReplayClaim() {
        AdminMfaCredentialRepository credentials = mock(AdminMfaCredentialRepository.class);
        AdminMfaRecoveryCodeRepository recoveryCodes = mock(AdminMfaRecoveryCodeRepository.class);
        AdminMfaAuditEventRepository auditEvents = mock(AdminMfaAuditEventRepository.class);
        UserRepository users = mock(UserRepository.class);
        AdminMfaSecretCryptography cryptography = mock(AdminMfaSecretCryptography.class);
        AdminTotpService totp = mock(AdminTotpService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        AdminMfaReplayGuard replayGuard = mock(AdminMfaReplayGuard.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenReturn(null);

        UserAccount user = new UserAccount("admin-1", "Admin", "admin@example.com", "hash", null);
        user.promoteToAdmin();
        AdminMfaCredential credential = new AdminMfaCredential(user.getId());
        credential.activate("ciphertext", "nonce", 1, 100L);
        when(users.findByIdForUpdate("admin-1")).thenReturn(Optional.of(user));
        when(credentials.findByUserIdForUpdate("admin-1")).thenReturn(Optional.of(credential));
        when(cryptography.decrypt("admin-1", "active", "ciphertext", "nonce", 1)).thenReturn("secret");
        when(cryptography.needsRotation(1)).thenReturn(false);
        when(totp.verify("secret", "123456", 100L)).thenReturn(OptionalLong.of(101L));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");

        JwtPrincipal principal = mock(JwtPrincipal.class);
        when(principal.roles()).thenReturn(java.util.Set.of("ADMIN"));
        when(principal.adminMfaAuthenticated()).thenReturn(true);
        when(principal.userId()).thenReturn("admin-1");

        AdminMfaService service = new AdminMfaService(credentials, recoveryCodes,
                mock(AdminMfaOperatorRecoveryRequestRepository.class), auditEvents, users,
                cryptography, totp, passwordEncoder, redis, replayGuard, tokens);

        try (MockedStatic<CurrentUser> currentUser = mockStatic(CurrentUser.class)) {
            currentUser.when(CurrentUser::require).thenReturn(principal);

            assertEquals(10, service.regenerateRecoveryCodes("123456").recoveryCodes().size());

            verify(replayGuard).claim("admin-1", 101L);
            verify(credentials).save(credential);
            assertEquals(101L, credential.getLastAcceptedTimeStep());
            verify(recoveryCodes).deleteAllForUser("admin-1");
            verify(recoveryCodes).saveAll(argThat(codes -> ((List<?>) codes).size() == 10));
            verify(auditEvents).save(any());
        }
    }

    @SuppressWarnings("unchecked")
    @Test
    void rejectsInvalidTotpWithoutReplacingExistingRecoveryCodes() {
        AdminMfaCredentialRepository credentials = mock(AdminMfaCredentialRepository.class);
        AdminMfaRecoveryCodeRepository recoveryCodes = mock(AdminMfaRecoveryCodeRepository.class);
        UserRepository users = mock(UserRepository.class);
        AdminMfaSecretCryptography cryptography = mock(AdminMfaSecretCryptography.class);
        AdminTotpService totp = mock(AdminTotpService.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenReturn(null);
        when(redis.execute(any(), anyList(), anyString())).thenReturn(1L);

        UserAccount user = new UserAccount("admin-1", "Admin", "admin@example.com", "hash", null);
        user.promoteToAdmin();
        AdminMfaCredential credential = new AdminMfaCredential(user.getId());
        credential.activate("ciphertext", "nonce", 1, 100L);
        when(users.findByIdForUpdate("admin-1")).thenReturn(Optional.of(user));
        when(credentials.findByUserIdForUpdate("admin-1")).thenReturn(Optional.of(credential));
        when(cryptography.decrypt("admin-1", "active", "ciphertext", "nonce", 1)).thenReturn("secret");
        when(totp.verify("secret", "000000", 100L)).thenReturn(OptionalLong.empty());

        JwtPrincipal principal = mock(JwtPrincipal.class);
        when(principal.roles()).thenReturn(java.util.Set.of("ADMIN"));
        when(principal.adminMfaAuthenticated()).thenReturn(true);
        when(principal.userId()).thenReturn("admin-1");

        AdminMfaService service = new AdminMfaService(credentials, recoveryCodes,
                mock(AdminMfaOperatorRecoveryRequestRepository.class),
                mock(AdminMfaAuditEventRepository.class), users, cryptography, totp,
                mock(PasswordEncoder.class), redis, mock(AdminMfaReplayGuard.class),
                mock(JwtTokenService.class));

        try (MockedStatic<CurrentUser> currentUser = mockStatic(CurrentUser.class)) {
            currentUser.when(CurrentUser::require).thenReturn(principal);

            ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                    () -> service.regenerateRecoveryCodes("000000"));
            assertEquals(401, failure.getStatusCode().value());
            verify(recoveryCodes, never()).deleteAllForUser(anyString());
            verify(recoveryCodes, never()).saveAll(anyList());
        }
    }
}
