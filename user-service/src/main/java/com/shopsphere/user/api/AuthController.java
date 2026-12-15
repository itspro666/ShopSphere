package com.shopsphere.user.api;

import com.shopsphere.user.api.AuthDtos.*;
import com.shopsphere.user.service.AuthService;
import com.shopsphere.user.service.OAuth2ExchangeService;
import com.shopsphere.user.service.WhatsAppPhoneVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService service;
    private final OAuth2ExchangeService oauthExchange;
    private final ClientRegistrationRepository registrations;
    private final WhatsAppPhoneVerificationService whatsAppVerification;

    public AuthController(AuthService service, OAuth2ExchangeService oauthExchange,
                          ClientRegistrationRepository registrations,
                          WhatsAppPhoneVerificationService whatsAppVerification) {
        this.service = service;
        this.oauthExchange = oauthExchange;
        this.registrations = registrations;
        this.whatsAppVerification = whatsAppVerification;
    }

    @PostMapping("/register/request-otp")
    public Map<String, String> request(@Valid @RequestBody RegisterRequest request) {
        return Map.of("message", service.requestRegistration(request));
    }

    @PostMapping("/register/verify-otp")
    public ResponseEntity<AuthResponse> verify(@Valid @RequestBody VerifyEmailRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.verifyRegistration(request));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResult> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.login(request));
    }

    @PostMapping("/password/forgot/request-otp")
    public Map<String, String> forgot(@Valid @RequestBody EmailOtpRequest request) {
        return Map.of("message", service.requestPasswordReset(request.email()));
    }

    @PostMapping("/password/forgot/reset")
    public Map<String, String> reset(@Valid @RequestBody ForgotResetRequest request) {
        service.resetPassword(request);
        return Map.of("message", "Password reset successfully. Please log in again.");
    }

    @PostMapping("/password/change")
    public Map<String, String> change(@Valid @RequestBody ChangePasswordRequest request) {
        service.changePassword(request);
        return Map.of("message", "Password changed successfully.");
    }

    @PostMapping("/phone/request-otp")
    public Map<String, String> phone(@Valid @RequestBody PhoneRequest request) {
        return Map.of("message", service.requestPhoneOtp(request.phone()));
    }

    @PostMapping("/phone/verify-otp")
    public ResponseEntity<AuthResponse> verifyPhone(@Valid @RequestBody PhoneVerifyRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.verifyPhone(request.otp()));
    }

    @PostMapping("/phone/whatsapp/request")
    public ResponseEntity<WhatsAppVerificationStart> requestWhatsAppPhoneVerification(
            @Valid @RequestBody WhatsAppPhoneRequest request) {
        // The response contains a short-lived verification challenge embedded in a wa.me URL.
        // Prevent browsers and intermediary caches from retaining or replaying that URL.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(whatsAppVerification.start(request.phone()));
    }

    @GetMapping("/phone/whatsapp/status")
    public ResponseEntity<WhatsAppPhoneStatus> whatsAppPhoneStatus() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(whatsAppVerification.status());
    }

    @GetMapping("/oauth/providers")
    public Map<String, Boolean> oauthProviders() {
        return Map.of("google", registrations.findByRegistrationId("google") != null,
                "facebook", registrations.findByRegistrationId("facebook") != null);
    }

    @PostMapping("/oauth/exchange")
    public ResponseEntity<LoginResult> exchange(@Valid @RequestBody OAuthExchangeRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(oauthExchange.exchange(request.code()));
    }

    @GetMapping("/health")
    @ResponseStatus(HttpStatus.OK)
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
