package com.shopsphere.user.api;

import com.shopsphere.user.api.AuthDtos.AdminMfaCodeRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaCompletion;
import com.shopsphere.user.api.AuthDtos.AdminMfaEnrollmentStart;
import com.shopsphere.user.api.AuthDtos.AdminMfaRecoveryCodes;
import com.shopsphere.user.api.AuthDtos.AdminMfaTicketRequest;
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

    @PostMapping("/recovery-codes/regenerate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminMfaRecoveryCodes> regenerateRecoveryCodes() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(adminMfa.regenerateRecoveryCodes());
    }
}
