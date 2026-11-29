package com.shopsphere.user.api;

import com.shopsphere.user.api.AuthDtos.AdminMfaCodeRequest;
import com.shopsphere.user.api.AuthDtos.AdminMfaCompletion;
import com.shopsphere.user.api.AuthDtos.AdminMfaEnrollmentStart;
import com.shopsphere.user.api.AuthDtos.AdminMfaRecoveryCodes;
import com.shopsphere.user.api.AuthDtos.AdminMfaTicketRequest;
import com.shopsphere.user.service.AdminMfaService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/admin-mfa")
public class AdminMfaController {
    private final AdminMfaService adminMfa;

    public AdminMfaController(AdminMfaService adminMfa) {
        this.adminMfa = adminMfa;
    }

    @PostMapping("/enroll/start")
    public AdminMfaEnrollmentStart startEnrollment(@Valid @RequestBody AdminMfaTicketRequest request) {
        return adminMfa.startEnrollment(request.ticket());
    }

    @PostMapping("/enroll/confirm")
    public AdminMfaCompletion confirmEnrollment(@Valid @RequestBody AdminMfaCodeRequest request) {
        return adminMfa.confirmEnrollment(request.ticket(), request.code());
    }

    @PostMapping("/challenge")
    public AdminMfaCompletion completeChallenge(@Valid @RequestBody AdminMfaCodeRequest request) {
        return adminMfa.completeChallenge(request.ticket(), request.code());
    }

    @PostMapping("/recovery-codes/regenerate")
    public AdminMfaRecoveryCodes regenerateRecoveryCodes() {
        return adminMfa.regenerateRecoveryCodes();
    }
}
