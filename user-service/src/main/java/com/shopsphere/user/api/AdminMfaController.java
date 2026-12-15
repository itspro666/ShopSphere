package com.shopsphere.user.api;

import com.shopsphere.user.api.AuthDtos.AdminMfaCodeRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaCompletion;
import com.shopsphere.user.api.AuthDtos.AdminMfaEnrollmentStart;
import com.shopsphere.user.api.AuthDtos.AdminMfaRecoveryCodes;
import com.shopsphere.user.api.AuthDtos.AdminMfaRecoveryCodesRegenerateRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaTicketRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaReplacementStartRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryCreateRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryApprovalRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView;
import com.shopsphere.user.service.AdminMfaService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/admin-mfa")
public class AdminMfaController {
    private final AdminMfaService adminMfa;

    public AdminMfaController(AdminMfaService adminMfa) {
        this.adminMfa = adminMfa;
    }

    @PostMapping("/enroll/start")
    public ResponseEntity<AdminMfaEnrollmentStart> startEnrollment(@Valid @RequestBody AdminMfaTicketRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(adminMfa.startEnrollment(request.ticket()));
    }

    @PostMapping("/enroll/confirm")
    public ResponseEntity<AdminMfaCompletion> confirmEnrollment(@Valid @RequestBody AdminMfaCodeRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(adminMfa.confirmEnrollment(request.ticket(), request.code()));
    }

    @PostMapping("/challenge")
    public ResponseEntity<AdminMfaCompletion> completeChallenge(@Valid @RequestBody AdminMfaCodeRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(adminMfa.completeChallenge(request.ticket(), request.code()));
    }


    @PostMapping("/replacement/start")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<java.util.Map<String, String>> beginAuthenticatorReplacement(
            @Valid @RequestBody AdminMfaReplacementStartRequest request) {
        String ticket = adminMfa.beginAuthenticatorReplacement(request.currentCode());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(java.util.Map.of("ticket", ticket, "mode", "REPLACEMENT"));
    }

    @PostMapping("/replacement/enroll/start")
    public ResponseEntity<AdminMfaEnrollmentStart> startAuthenticatorReplacement(
            @Valid @RequestBody AdminMfaTicketRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(adminMfa.startAuthenticatorReplacement(request.ticket()));
    }

    @PostMapping("/replacement/confirm")
    public ResponseEntity<AdminMfaCompletion> confirmAuthenticatorReplacement(
            @Valid @RequestBody AdminMfaCodeRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(adminMfa.confirmAuthenticatorReplacement(request.ticket(), request.code()));
    }

    @PostMapping("/operator-recovery/requests")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminMfaOperatorRecoveryView> createOperatorRecoveryRequest(
            @Valid @RequestBody AdminMfaOperatorRecoveryCreateRequest request) {
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(
                adminMfa.createOperatorRecoveryRequest(request.targetUserId(), request.caseReference(),
                        request.reason(), request.currentCode()));
    }

    @GetMapping("/operator-recovery/requests")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<java.util.List<AdminMfaOperatorRecoveryView>> listOperatorRecoveryRequests() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(adminMfa.listPendingOperatorRecoveryRequests());
    }

    @PostMapping("/operator-recovery/requests/{requestId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminMfaOperatorRecoveryView> approveOperatorRecoveryRequest(
            @PathVariable String requestId, @Valid @RequestBody AdminMfaOperatorRecoveryApprovalRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(adminMfa.approveOperatorRecoveryRequest(requestId, request.currentCode()));
    }

    @PostMapping("/operator-recovery/requests/{requestId}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminMfaOperatorRecoveryView> cancelOperatorRecoveryRequest(@PathVariable String requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(adminMfa.cancelOperatorRecoveryRequest(requestId));
    }

    @PostMapping("/recovery-codes/regenerate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminMfaRecoveryCodes> regenerateRecoveryCodes(
            @Valid @RequestBody AdminMfaRecoveryCodesRegenerateRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(adminMfa.regenerateRecoveryCodes(request.currentCode()));
    }
}
