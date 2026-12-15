package com.shopsphere.user.service;

import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.api.AuthDtos.AdminMfaCompletion;
import com.shopsphere.user.api.AuthDtos.AdminMfaEnrollmentStart;
import com.shopsphere.user.api.AuthDtos.AdminMfaRecoveryCodes;
import com.shopsphere.user.api.AuthDtos.AuthResponse;
import com.shopsphere.user.domain.AdminMfaAuditEvent;
import com.shopsphere.user.domain.AdminMfaCredential;
import com.shopsphere.user.domain.AdminMfaRecoveryCode;
import com.shopsphere.user.domain.AdminMfaOperatorRecoveryRequest;
import com.shopsphere.user.domain.UserAccount;
import com.shopsphere.user.repo.AdminMfaAuditEventRepository;
import com.shopsphere.user.repo.AdminMfaCredentialRepository;
import com.shopsphere.user.repo.AdminMfaRecoveryCodeRepository;
import com.shopsphere.user.repo.AdminMfaOperatorRecoveryRequestRepository;
import com.shopsphere.user.repo.UserRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.UUID;

@Service
public class AdminMfaService {
    private static final Duration TICKET_TTL = Duration.ofMinutes(5);
    private static final Duration PENDING_ENROLLMENT_TTL = Duration.ofMinutes(10);
    private static final int MAX_ATTEMPTS_PER_TICKET = 5;
    private static final int RECOVERY_CODE_COUNT = 10;
    private static final String TICKET_PREFIX = "shopsphere:admin-mfa:ticket:";
    private static final String TICKET_ATTEMPT_PREFIX = "shopsphere:admin-mfa:ticket-attempt:";
    private static final String ACCOUNT_FAILURE_PREFIX = "shopsphere:admin-mfa:account-failures:";
    private static final Duration ACCOUNT_FAILURE_WINDOW = Duration.ofMinutes(15);
    private static final int MAX_ACCOUNT_FAILURES = 10;
    private static final DefaultRedisScript<Long> INCREMENT_WITH_EXPIRY = new DefaultRedisScript<>(
            "local count = redis.call('INCR', KEYS[1]); " +
                    "if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; return count",
            Long.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AdminMfaCredentialRepository credentials;
    private final AdminMfaRecoveryCodeRepository recoveryCodes;
    private final AdminMfaOperatorRecoveryRequestRepository operatorRecoveryRequests;
    private final AdminMfaAuditEventRepository auditEvents;
    private final UserRepository users;
    private final AdminMfaSecretCryptography cryptography;
    private final AdminTotpService totp;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;
    private final AdminMfaReplayGuard replayGuard;
    private final JwtTokenService tokens;

    public AdminMfaService(AdminMfaCredentialRepository credentials,
                           AdminMfaRecoveryCodeRepository recoveryCodes,
                           AdminMfaOperatorRecoveryRequestRepository operatorRecoveryRequests,
                           AdminMfaAuditEventRepository auditEvents,
                           UserRepository users,
                           AdminMfaSecretCryptography cryptography,
                           AdminTotpService totp,
                           PasswordEncoder passwordEncoder,
                           StringRedisTemplate redis,
                           AdminMfaReplayGuard replayGuard,
                           JwtTokenService tokens) {
        this.credentials = credentials;
        this.recoveryCodes = recoveryCodes;
        this.operatorRecoveryRequests = operatorRecoveryRequests;
        this.auditEvents = auditEvents;
        this.users = users;
        this.cryptography = cryptography;
        this.totp = totp;
        this.passwordEncoder = passwordEncoder;
        this.redis = redis;
        this.replayGuard = replayGuard;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public boolean isEnabled(String userId) {
        return credentials.findById(userId).map(AdminMfaCredential::isEnabled).orElse(false);
    }

    @Transactional
    public String issueLoginTicket(UserAccount user, boolean enrollmentRequired) {
        UserAccount currentUser = users.findByIdForUpdate(user.getId())
                .filter(AdminMfaService::isEligibleAdmin)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Administrator account is unavailable"));
        String userId = currentUser.getId();
        String purpose = enrollmentRequired ? "ENROLL" : "CHALLENGE";
        ensureAccountNotThrottled(userId);
        if (enrollmentRequired) {
            AdminMfaCredential credential = credentials.findByUserIdForUpdate(userId)
                    .orElseGet(() -> new AdminMfaCredential(userId));
            if (!credential.isLegacySessionsRevoked()) {
                // Invalidate every pre-MFA admin JWT once, before restricted enrollment begins.
                tokens.revokeAllSessions(userId);
                credential.markLegacySessionsRevoked();
                credentials.save(credential);
                auditEvents.save(new AdminMfaAuditEvent(userId,
                        "LEGACY_ADMIN_SESSIONS_REVOKED", "MFA_ROLLOUT"));
            }
        }
        byte[] randomBytes = new byte[32];
        RANDOM.nextBytes(randomBytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        try {
            redis.opsForValue().set(ticketKey(ticket), userId + "|" + purpose, TICKET_TTL);
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA ticket service is unavailable", failure);
        }
        return ticket;
    }


    @Transactional
    public String beginAuthenticatorReplacement(String currentCode) {
        JwtPrincipal principal = CurrentUser.require();
        if (!principal.roles().contains("ADMIN") || !principal.adminMfaAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "A completed administrator MFA session is required");
        }
        ensureAccountNotThrottled(principal.userId());
        UserAccount user = users.findByIdForUpdate(principal.userId())
                .filter(AdminMfaService::isEligibleAdmin)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Administrator account is unavailable"));
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(user.getId())
                .filter(AdminMfaCredential::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Administrator authenticator is not enrolled"));
        String activeSecret = cryptography.decrypt(user.getId(), "active",
                credential.getSecretCiphertext(), credential.getSecretNonce(),
                credential.getSecretKeyVersion());
        OptionalLong acceptedStep = totp.verify(activeSecret, currentCode, credential.getLastAcceptedTimeStep());
        if (acceptedStep.isEmpty()) {
            recordAccountFailure(user.getId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Current authenticator code is invalid; replacement was not started");
        }
        claimTotpStep(user.getId(), acceptedStep.getAsLong());
        credential.acceptTimeStep(acceptedStep.getAsLong());
        if (cryptography.needsRotation(credential.getSecretKeyVersion())) {
            var rotated = cryptography.encrypt(user.getId(), "active", activeSecret);
            credential.activate(rotated.ciphertext(), rotated.nonce(), rotated.keyVersion(),
                    acceptedStep.getAsLong());
        }
        credentials.save(credential);
        String replacementTicket = createTicket(user.getId(), "REPLACE");
        auditEvents.save(new AdminMfaAuditEvent(user.getId(),
                "AUTHENTICATOR_REPLACEMENT_STARTED", "ADMIN_SETTINGS"));
        return replacementTicket;
    }

    @Transactional
    public AdminMfaEnrollmentStart startAuthenticatorReplacement(String rawTicket) {
        Ticket ticket = requireTicket(rawTicket, "REPLACE");
        countAttempt(ticket, rawTicket);
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(ticket.user().getId())
                .filter(AdminMfaCredential::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Administrator authenticator is not enrolled"));
        Instant now = Instant.now();
        boolean reusePending = credential.getPendingExpiresAt() != null
                && credential.getPendingExpiresAt().isAfter(now)
                && credential.getPendingSecretCiphertext() != null
                && credential.getPendingSecretNonce() != null;
        String secret;
        if (reusePending) {
            secret = cryptography.decrypt(ticket.user().getId(), "pending",
                    credential.getPendingSecretCiphertext(), credential.getPendingSecretNonce(),
                    credential.getPendingSecretKeyVersion());
            if (cryptography.needsRotation(credential.getPendingSecretKeyVersion())) {
                var rotated = cryptography.encrypt(ticket.user().getId(), "pending", secret);
                credential.setPendingSecret(rotated.ciphertext(), rotated.nonce(),
                        rotated.keyVersion(), credential.getPendingExpiresAt());
                credentials.save(credential);
            }
        } else {
            secret = totp.generateSecret();
            var encrypted = cryptography.encrypt(ticket.user().getId(), "pending", secret);
            Instant expiresAt = now.plus(PENDING_ENROLLMENT_TTL);
            credential.setPendingSecret(encrypted.ciphertext(), encrypted.nonce(),
                    encrypted.keyVersion(), expiresAt);
            credentials.save(credential);
            auditEvents.save(new AdminMfaAuditEvent(ticket.user().getId(),
                    "AUTHENTICATOR_REPLACEMENT_SECRET_ISSUED", "ADMIN_SETTINGS"));
        }
        String provisioningUri = totp.provisioningUri(ticket.user().getEmail(), secret);
        long expiresIn = Math.max(0L, Duration.between(Instant.now(), credential.getPendingExpiresAt()).toSeconds());
        return new AdminMfaEnrollmentStart(secret, provisioningUri,
                totp.provisioningQrSvg(provisioningUri), expiresIn);
    }

    @Transactional
    public AdminMfaCompletion confirmAuthenticatorReplacement(String rawTicket, String code) {
        Ticket ticket = requireTicket(rawTicket, "REPLACE");
        countAttempt(ticket, rawTicket);
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(ticket.user().getId())
                .filter(AdminMfaCredential::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Administrator authenticator is not enrolled"));
        if (credential.getPendingExpiresAt() == null
                || !credential.getPendingExpiresAt().isAfter(Instant.now())
                || credential.getPendingSecretCiphertext() == null
                || credential.getPendingSecretNonce() == null) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "Authenticator replacement expired; restart the replacement process");
        }
        String pendingSecret = cryptography.decrypt(ticket.user().getId(), "pending",
                credential.getPendingSecretCiphertext(), credential.getPendingSecretNonce(),
                credential.getPendingSecretKeyVersion());
        OptionalLong acceptedStep = totp.verify(pendingSecret, code, -1L);
        if (acceptedStep.isEmpty()) {
            recordFailedAttempt(ticket, rawTicket);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Invalid code for the new authenticator");
        }
        claimTotpStep(ticket.user().getId(), acceptedStep.getAsLong());
        var active = cryptography.encrypt(ticket.user().getId(), "active", pendingSecret);
        credential.activate(active.ciphertext(), active.nonce(), active.keyVersion(), acceptedStep.getAsLong());
        credentials.save(credential);
        List<String> newRecoveryCodes = replaceRecoveryCodes(ticket.user().getId());
        auditEvents.save(new AdminMfaAuditEvent(ticket.user().getId(),
                "AUTHENTICATOR_REPLACED_RECOVERY_CODES_ROTATED", "ADMIN_SETTINGS"));
        consumeTicket(rawTicket, ticket);
        return new AdminMfaCompletion(issueAdminAuth(ticket.user()), newRecoveryCodes, false);
    }

    @Transactional
    public AdminMfaEnrollmentStart startEnrollment(String rawTicket) {
        Ticket ticket = requireTicket(rawTicket, "ENROLL");
        // A ticket issued before an account-level cooldown must not bypass that cooldown.
        ensureAccountNotThrottled(ticket.user().getId());
        UserAccount user = ticket.user();
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(user.getId())
                .orElseGet(() -> new AdminMfaCredential(user.getId()));
        if (credential.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Administrator authenticator is already enrolled");
        }

        Instant now = Instant.now();
        boolean reusePending = credential.getPendingExpiresAt() != null
                && credential.getPendingExpiresAt().isAfter(now)
                && credential.getPendingSecretCiphertext() != null
                && credential.getPendingSecretNonce() != null;
        String secret;
        if (reusePending) {
            secret = cryptography.decrypt(user.getId(), "pending",
                    credential.getPendingSecretCiphertext(), credential.getPendingSecretNonce(),
                    credential.getPendingSecretKeyVersion());
            if (cryptography.needsRotation(credential.getPendingSecretKeyVersion())) {
                var rotatedPending = cryptography.encrypt(user.getId(), "pending", secret);
                credential.setPendingSecret(rotatedPending.ciphertext(), rotatedPending.nonce(),
                        rotatedPending.keyVersion(), credential.getPendingExpiresAt());
                credentials.save(credential);
            }
        } else {
            secret = totp.generateSecret();
            var encrypted = cryptography.encrypt(user.getId(), "pending", secret);
            credential.setPendingSecret(encrypted.ciphertext(), encrypted.nonce(), encrypted.keyVersion(),
                    now.plus(PENDING_ENROLLMENT_TTL));
            credentials.save(credential);
            auditEvents.save(new AdminMfaAuditEvent(user.getId(), "ENROLLMENT_STARTED", "SIGN_IN"));
        }

        long expiresIn = credential.getPendingExpiresAt() == null ? 0L
                : Math.max(0L, Duration.between(Instant.now(), credential.getPendingExpiresAt()).toSeconds());
        String provisioningUri = totp.provisioningUri(user.getEmail(), secret);
        return new AdminMfaEnrollmentStart(secret, provisioningUri,
                totp.provisioningQrSvg(provisioningUri), expiresIn);
    }

    @Transactional
    public AdminMfaCompletion confirmEnrollment(String rawTicket, String code) {
        Ticket ticket = requireTicket(rawTicket, "ENROLL");
        countAttempt(ticket, rawTicket);
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(ticket.user().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.GONE,
                        "Administrator enrollment has expired"));
        if (credential.isEnabled() || credential.getPendingExpiresAt() == null
                || !credential.getPendingExpiresAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "Administrator enrollment has expired; sign in again to restart it");
        }

        String pendingSecret = cryptography.decrypt(ticket.user().getId(), "pending",
                credential.getPendingSecretCiphertext(), credential.getPendingSecretNonce(),
                credential.getPendingSecretKeyVersion());
        OptionalLong acceptedStep = totp.verify(pendingSecret, code, credential.getLastAcceptedTimeStep());
        if (acceptedStep.isEmpty()) {
            recordFailedAttempt(ticket, rawTicket);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authenticator code");
        }

        claimTotpStep(ticket.user().getId(), acceptedStep.getAsLong());
        var activeSecret = cryptography.encrypt(ticket.user().getId(), "active", pendingSecret);
        credential.activate(activeSecret.ciphertext(), activeSecret.nonce(), activeSecret.keyVersion(), acceptedStep.getAsLong());
        credentials.save(credential);

        List<String> plainRecoveryCodes = replaceRecoveryCodes(ticket.user().getId());
        auditEvents.save(new AdminMfaAuditEvent(ticket.user().getId(), "ENROLLMENT_COMPLETED", "SIGN_IN"));
        consumeTicket(rawTicket, ticket);
        return new AdminMfaCompletion(issueAdminAuth(ticket.user()), plainRecoveryCodes, false);
    }

    @Transactional
    public AdminMfaCompletion completeChallenge(String rawTicket, String codeOrRecoveryCode) {
        Ticket ticket = requireTicket(rawTicket, "CHALLENGE");
        countAttempt(ticket, rawTicket);
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(ticket.user().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Administrator authenticator is not enrolled"));
        if (!credential.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Administrator authenticator is not enrolled");
        }

        boolean recoveryCodeUsed = false;
        if (codeOrRecoveryCode != null && codeOrRecoveryCode.matches("[0-9]{6}")) {
            String activeSecret = cryptography.decrypt(ticket.user().getId(), "active",
                    credential.getSecretCiphertext(), credential.getSecretNonce(),
                    credential.getSecretKeyVersion());
            OptionalLong acceptedStep = totp.verify(activeSecret, codeOrRecoveryCode,
                    credential.getLastAcceptedTimeStep());
            if (acceptedStep.isEmpty()) {
                recordFailedAttempt(ticket, rawTicket);
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid authenticator code");
            }
            claimTotpStep(ticket.user().getId(), acceptedStep.getAsLong());
            if (cryptography.needsRotation(credential.getSecretKeyVersion())) {
                var rotatedActive = cryptography.encrypt(ticket.user().getId(), "active", activeSecret);
                credential.activate(rotatedActive.ciphertext(), rotatedActive.nonce(),
                        rotatedActive.keyVersion(), acceptedStep.getAsLong());
                auditEvents.save(new AdminMfaAuditEvent(ticket.user().getId(),
                        "MFA_ENCRYPTION_KEY_ROTATED", "SIGN_IN"));
            } else {
                credential.acceptTimeStep(acceptedStep.getAsLong());
            }
            auditEvents.save(new AdminMfaAuditEvent(ticket.user().getId(), "TOTP_LOGIN_SUCCESS", "SIGN_IN"));
        } else {
            String normalizedCode = normalizeRecoveryCode(codeOrRecoveryCode);
            if (normalizedCode == null) {
                recordFailedAttempt(ticket, rawTicket);
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Enter a valid authenticator or recovery code");
            }
            AdminMfaRecoveryCode matched = recoveryCodes
                    .findUnusedByUserIdForUpdate(ticket.user().getId()).stream()
                    .filter(saved -> passwordEncoder.matches(normalizedCode, saved.getCodeHash()))
                    .findFirst()
                    .orElse(null);
            if (matched == null) {
                recordFailedAttempt(ticket, rawTicket);
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Invalid or already-used recovery code");
            }
            matched.consume(Instant.now());
            recoveryCodes.save(matched);
            recoveryCodeUsed = true;
            auditEvents.save(new AdminMfaAuditEvent(ticket.user().getId(),
                    "RECOVERY_CODE_LOGIN_SUCCESS", "SIGN_IN"));
        }

        credentials.save(credential);
        consumeTicket(rawTicket, ticket);
        return new AdminMfaCompletion(issueAdminAuth(ticket.user()), List.of(), recoveryCodeUsed);
    }

    @Transactional
    public AdminMfaRecoveryCodes regenerateRecoveryCodes(String currentCode) {
        JwtPrincipal principal = CurrentUser.require();
        if (!principal.roles().contains("ADMIN") || !principal.adminMfaAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "A completed administrator MFA session is required");
        }
        ensureAccountNotThrottled(principal.userId());
        UserAccount user = users.findByIdForUpdate(principal.userId()).filter(AdminMfaService::isEligibleAdmin)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator account is unavailable"));
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(user.getId())
                .filter(AdminMfaCredential::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Administrator authenticator is not enrolled"));
        String activeSecret = cryptography.decrypt(user.getId(), "active",
                credential.getSecretCiphertext(), credential.getSecretNonce(), credential.getSecretKeyVersion());
        OptionalLong acceptedStep = totp.verify(activeSecret, currentCode, credential.getLastAcceptedTimeStep());
        if (acceptedStep.isEmpty()) {
            recordAccountFailure(user.getId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Current authenticator code is invalid; recovery codes were not regenerated");
        }
        claimTotpStep(user.getId(), acceptedStep.getAsLong());
        credential.acceptTimeStep(acceptedStep.getAsLong());
        if (cryptography.needsRotation(credential.getSecretKeyVersion())) {
            var rotated = cryptography.encrypt(user.getId(), "active", activeSecret);
            credential.activate(rotated.ciphertext(), rotated.nonce(), rotated.keyVersion(),
                    acceptedStep.getAsLong());
        }
        credentials.save(credential);
        try {
            redis.delete(accountFailureKey(user.getId()));
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA account throttle is unavailable", failure);
        }
        List<String> newCodes = replaceRecoveryCodes(user.getId());
        auditEvents.save(new AdminMfaAuditEvent(user.getId(), "RECOVERY_CODES_REGENERATED", "ADMIN_SETTINGS"));
        return new AdminMfaRecoveryCodes(newCodes);
    }

    @Transactional
    public com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView createOperatorRecoveryRequest(
            String targetUserId, String caseReference, String reason, String currentCode) {
        JwtPrincipal actor = requireMfaOperator();
        if (actor.userId().equals(targetUserId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "An administrator cannot request recovery for their own account");
        UserAccount requester;
        UserAccount target;
        // Lock both account rows in a stable order so reciprocal operator requests cannot
        // deadlock by acquiring requester/target rows in opposite orders.
        if (actor.userId().compareTo(targetUserId) < 0) {
            requester = users.findByIdForUpdate(actor.userId()).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Requesting administrator is unavailable"));
            target = users.findByIdForUpdate(targetUserId).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Target administrator was not found"));
        } else {
            target = users.findByIdForUpdate(targetUserId).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Target administrator was not found"));
            requester = users.findByIdForUpdate(actor.userId()).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Requesting administrator is unavailable"));
        }
        Instant now = Instant.now();
        if (operatorRecoveryRequests.existsByTargetUserIdAndStatusAndExpiresAtAfter(target.getId(), "PENDING", now))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A pending recovery request already exists for this administrator");
        // Verify only after all rejectable business preconditions, so a duplicate request
        // does not consume a valid TOTP step by rolling back the database transaction.
        verifyOperatorTotp(requester, currentCode);
        AdminMfaOperatorRecoveryRequest request = new AdminMfaOperatorRecoveryRequest(
                UUID.randomUUID().toString(), target.getId(), requester.getId(),
                caseReference.trim(), reason.trim(), now, now.plus(Duration.ofHours(24)));
        operatorRecoveryRequests.save(request);
        auditEvents.save(new AdminMfaAuditEvent(target.getId(), "DUAL_CONTROL_RECOVERY_REQUESTED", "DUAL_CONTROL"));
        auditEvents.save(new AdminMfaAuditEvent(requester.getId(), "DUAL_CONTROL_RECOVERY_REQUESTED", "DUAL_CONTROL"));
        return toOperatorRecoveryView(request);
    }

    @Transactional(readOnly = true)
    public List<com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView> listPendingOperatorRecoveryRequests() {
        requireMfaOperator();
        return operatorRecoveryRequests.findByStatusAndExpiresAtAfterOrderByCreatedAtAsc("PENDING", Instant.now())
                .stream().map(this::toOperatorRecoveryView).toList();
    }

    @Transactional
    public com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView approveOperatorRecoveryRequest(
            String requestId, String currentCode) {
        JwtPrincipal approver = requireMfaOperator();
        // Read the target ID without a lock, then acquire both account locks in the same
        // deterministic order used by request creation. The locked request is re-read below.
        AdminMfaOperatorRecoveryRequest observed = operatorRecoveryRequests.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recovery request was not found"));
        if (!"PENDING".equals(observed.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Recovery request is no longer pending");
        Instant now = Instant.now();
        if (!observed.getExpiresAt().isAfter(now)) {
            AdminMfaOperatorRecoveryRequest expired = operatorRecoveryRequests.findByIdForUpdate(requestId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recovery request was not found"));
            if ("PENDING".equals(expired.getStatus()) && !expired.getExpiresAt().isAfter(Instant.now())) {
                expired.expire(); operatorRecoveryRequests.save(expired);
            }
            return toOperatorRecoveryView(expired);
        }
        if (approver.userId().equals(observed.getRequesterUserId()) || approver.userId().equals(observed.getTargetUserId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Requester and target cannot approve this recovery");
        UserAccount approverAccount;
        UserAccount target;
        if (approver.userId().compareTo(observed.getTargetUserId()) < 0) {
            approverAccount = users.findByIdForUpdate(approver.userId()).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Approving administrator is unavailable"));
            target = users.findByIdForUpdate(observed.getTargetUserId()).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Target administrator is no longer eligible"));
        } else {
            target = users.findByIdForUpdate(observed.getTargetUserId()).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Target administrator is no longer eligible"));
            approverAccount = users.findByIdForUpdate(approver.userId()).filter(AdminMfaService::isEligibleAdmin)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Approving administrator is unavailable"));
        }
        AdminMfaOperatorRecoveryRequest request = operatorRecoveryRequests.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recovery request was not found"));
        if (!"PENDING".equals(request.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Recovery request is no longer pending");
        now = Instant.now();
        if (!request.getExpiresAt().isAfter(now)) {
            request.expire(); operatorRecoveryRequests.save(request); return toOperatorRecoveryView(request);
        }
        if (!request.getTargetUserId().equals(target.getId())
                || !request.getRequesterUserId().equals(observed.getRequesterUserId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Recovery request changed; reload and retry");
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(target.getId())
                .orElseGet(() -> new AdminMfaCredential(target.getId()));
        // TOTP is checked after all request/account preconditions to avoid consuming a valid
        // code for an operation that is already known to be invalid.
        verifyOperatorTotp(approverAccount, currentCode);
        credential.disableForOperatorRecovery();
        credentials.save(credential);
        recoveryCodes.deleteAllForUser(target.getId());
        tokens.revokeAllSessions(target.getId());
        request.approve(approver.userId(), now);
        operatorRecoveryRequests.save(request);
        auditEvents.save(new AdminMfaAuditEvent(target.getId(), "DUAL_CONTROL_MFA_RESET_SESSIONS_REVOKED", "DUAL_CONTROL"));
        auditEvents.save(new AdminMfaAuditEvent(approver.userId(), "DUAL_CONTROL_RECOVERY_APPROVED", "DUAL_CONTROL"));
        return toOperatorRecoveryView(request);
    }

    @Transactional
    public com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView cancelOperatorRecoveryRequest(String requestId) {
        JwtPrincipal actor = requireMfaOperator();
        AdminMfaOperatorRecoveryRequest request = operatorRecoveryRequests.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recovery request was not found"));
        if (!actor.userId().equals(request.getRequesterUserId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the requester may cancel this request");
        if (!"PENDING".equals(request.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only a pending request can be cancelled");
        request.cancel(Instant.now()); operatorRecoveryRequests.save(request);
        auditEvents.save(new AdminMfaAuditEvent(request.getTargetUserId(), "DUAL_CONTROL_RECOVERY_CANCELLED", "DUAL_CONTROL"));
        return toOperatorRecoveryView(request);
    }

    private JwtPrincipal requireMfaOperator() {
        JwtPrincipal principal = CurrentUser.require();
        if (!principal.roles().contains("ADMIN") || !principal.adminMfaAuthenticated())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A completed administrator MFA session is required");
        return principal;
    }

    private void claimTotpStep(String userId, long acceptedStep) {
        replayGuard.claim(userId, acceptedStep);
    }

    private void verifyOperatorTotp(UserAccount operator, String code) {
        ensureAccountNotThrottled(operator.getId());
        AdminMfaCredential credential = credentials.findByUserIdForUpdate(operator.getId()).filter(AdminMfaCredential::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Operating administrator must have an enrolled authenticator"));
        String secret = cryptography.decrypt(operator.getId(), "active", credential.getSecretCiphertext(),
                credential.getSecretNonce(), credential.getSecretKeyVersion());
        OptionalLong accepted = totp.verify(secret, code, credential.getLastAcceptedTimeStep());
        if (accepted.isEmpty()) {
            recordAccountFailure(operator.getId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A fresh current authenticator code is required");
        }
        claimTotpStep(operator.getId(), accepted.getAsLong());
        credential.acceptTimeStep(accepted.getAsLong()); credentials.save(credential);
        try { redis.delete(accountFailureKey(operator.getId())); }
        catch (RuntimeException failure) { throw new IllegalStateException("Administrator MFA account throttle is unavailable", failure); }
    }

    private com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView toOperatorRecoveryView(
            AdminMfaOperatorRecoveryRequest request) {
        return new com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView(request.getId(),
                request.getTargetUserId(), request.getRequesterUserId(), request.getApproverUserId(),
                request.getCaseReference(), request.getReason(), request.getStatus(),
                request.getCreatedAt(), request.getExpiresAt(), request.getApprovedAt());
    }

    private List<String> replaceRecoveryCodes(String userId) {
        recoveryCodes.deleteAllForUser(userId);
        List<String> plainCodes = new ArrayList<>(RECOVERY_CODE_COUNT);
        List<AdminMfaRecoveryCode> storedCodes = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            byte[] randomBytes = new byte[16];
            RANDOM.nextBytes(randomBytes);
            String plain = HexFormat.of().formatHex(randomBytes).toUpperCase(Locale.ROOT);
            plainCodes.add(plain);
            storedCodes.add(new AdminMfaRecoveryCode(UUID.randomUUID().toString(), userId,
                    passwordEncoder.encode(plain)));
        }
        recoveryCodes.saveAll(storedCodes);
        return List.copyOf(plainCodes);
    }

    private AuthResponse issueAdminAuth(UserAccount user) {
        String jwt = tokens.issue(user.getId(), user.getEmail(), user.isPhoneVerified(),
                List.of("ADMIN"), true);
        return new AuthResponse(jwt, "Bearer", tokens.getExpirySeconds(), user.getId(),
                user.getEmail(), user.isPhoneVerified(), "ADMIN");
    }

    private Ticket requireTicket(String rawTicket, String expectedPurpose) {
        if (rawTicket == null || !rawTicket.matches("[A-Za-z0-9_-]{40,64}")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired administrator MFA ticket");
        }
        final String stored;
        try {
            stored = redis.opsForValue().get(ticketKey(rawTicket));
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA ticket service is unavailable", failure);
        }
        if (stored == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired administrator MFA ticket");
        }
        String[] parts = stored.split("\\|", -1);
        if (parts.length != 2 || !expectedPurpose.equals(parts[1])) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired administrator MFA ticket");
        }
        // Serialize ticket validation with all other MFA operations for this account.
        // The first read discovers the account ID; the locked re-read below is authoritative.
        // A concurrent request may have read the ticket before waiting on this row lock, so
        // checking Redis again after acquiring the lock prevents that stale read from reusing
        // a ticket consumed by the operation that held the lock first.
        UserAccount user = users.findByIdForUpdate(parts[0]).filter(AdminMfaService::isEligibleAdmin)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Invalid or expired administrator MFA ticket"));
        final String currentStored;
        try {
            currentStored = redis.opsForValue().get(ticketKey(rawTicket));
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA ticket service is unavailable", failure);
        }
        if (!stored.equals(currentStored)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Invalid or expired administrator MFA ticket");
        }
        return new Ticket(user, expectedPurpose);
    }

    private void countAttempt(Ticket ticket, String rawTicket) {
        ensureAccountNotThrottled(ticket.user().getId());
        String key = ticketAttemptKey(rawTicket);
        try {
            Long count = redis.execute(INCREMENT_WITH_EXPIRY,
                    List.of(key), Long.toString(TICKET_TTL.toSeconds()));
            if (count == null || count < 1L) {
                throw new IllegalStateException("Administrator MFA attempt counter is unavailable");
            }
            if (count > MAX_ATTEMPTS_PER_TICKET) {
                redis.delete(ticketKey(rawTicket));
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many administrator MFA attempts; sign in again");
            }
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA attempt protection is unavailable", failure);
        }
    }


    private String createTicket(String userId, String purpose) {
        byte[] randomBytes = new byte[32];
        RANDOM.nextBytes(randomBytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        try {
            redis.opsForValue().set(ticketKey(ticket), userId + "|" + purpose, TICKET_TTL);
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA ticket service is unavailable", failure);
        }
        return ticket;
    }

    private void recordAccountFailure(String userId) {
        try {
            Long count = redis.execute(INCREMENT_WITH_EXPIRY,
                    List.of(accountFailureKey(userId)), Long.toString(ACCOUNT_FAILURE_WINDOW.toSeconds()));
            if (count == null || count < 1L) {
                throw new IllegalStateException("Administrator MFA account throttle is unavailable");
            }
            if (count >= MAX_ACCOUNT_FAILURES) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many administrator MFA failures; try again after the account cooldown");
            }
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA account throttle is unavailable", failure);
        }
    }

    private void recordFailedAttempt(Ticket ticket, String rawTicket) {
        String key = accountFailureKey(ticket.user().getId());
        try {
            Long count = redis.execute(INCREMENT_WITH_EXPIRY,
                    List.of(key), Long.toString(ACCOUNT_FAILURE_WINDOW.toSeconds()));
            if (count == null || count < 1L) {
                throw new IllegalStateException("Administrator MFA account throttle is unavailable");
            }
            if (count >= MAX_ACCOUNT_FAILURES) {
                redis.delete(ticketKey(rawTicket));
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many administrator MFA failures; try again after the account cooldown");
            }
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA account throttle is unavailable", failure);
        }
    }

    private void ensureAccountNotThrottled(String userId) {
        try {
            String value = redis.opsForValue().get(accountFailureKey(userId));
            if (value != null && Long.parseLong(value) >= MAX_ACCOUNT_FAILURES) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Too many administrator MFA failures; try again after the account cooldown");
            }
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA account throttle is unavailable", failure);
        }
    }

    private void consumeTicket(String rawTicket, Ticket ticket) {
        try {
            String consumed = redis.opsForValue().getAndDelete(ticketKey(rawTicket));
            String expected = ticket.user().getId() + "|" + ticket.purpose();
            if (!expected.equals(consumed)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Administrator MFA ticket has already been used or expired");
            }
            redis.delete(ticketAttemptKey(rawTicket));
            redis.delete(accountFailureKey(ticket.user().getId()));
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Administrator MFA ticket could not be consumed", failure);
        }
    }

    private String normalizeRecoveryCode(String value) {
        if (value == null) return null;
        String normalized = value.replace("-", "").replace(" ", "").trim().toUpperCase(Locale.ROOT);
        return normalized.matches("[A-F0-9]{32}") ? normalized : null;
    }

    private String ticketKey(String rawTicket) {
        return TICKET_PREFIX + sha256(rawTicket);
    }

    private String ticketAttemptKey(String rawTicket) {
        return TICKET_ATTEMPT_PREFIX + sha256(rawTicket);
    }

    private String accountFailureKey(String userId) {
        return ACCOUNT_FAILURE_PREFIX + userId;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void requireEligibleAdmin(UserAccount user) {
        if (!isEligibleAdmin(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator account is unavailable");
        }
    }

    private static boolean isEligibleAdmin(UserAccount user) {
        return user != null && user.isEnabled() && user.isEmailVerified() && "ADMIN".equals(user.getRole());
    }

    private record Ticket(UserAccount user, String purpose) { }
}
