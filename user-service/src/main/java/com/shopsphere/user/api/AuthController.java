package com.shopsphere.user.api;
import com.shopsphere.user.api.AuthDtos.*;import com.shopsphere.user.service.AuthService;import com.shopsphere.user.service.OAuth2ExchangeService;import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;import jakarta.validation.Valid;import org.springframework.http.HttpStatus;import org.springframework.web.bind.annotation.*;import java.util.Map;
@RestController @RequestMapping("/api/auth") public class AuthController {
 private final AuthService service;
 private final OAuth2ExchangeService oauthExchange;
 private final ClientRegistrationRepository registrations;
 public AuthController(AuthService service, OAuth2ExchangeService oauthExchange,
                       ClientRegistrationRepository registrations){
   this.service=service;this.oauthExchange=oauthExchange;this.registrations=registrations;
 }
 @PostMapping("/register/request-otp") public Map<String,String> request(@Valid @RequestBody RegisterRequest r){return Map.of("message",service.requestRegistration(r));}
 @PostMapping("/register/verify-otp") public AuthResponse verify(@Valid @RequestBody VerifyEmailRequest r){return service.verifyRegistration(r);}
 @PostMapping("/login") public AuthResponse login(@Valid @RequestBody LoginRequest r){return service.login(r);}
 @PostMapping("/password/forgot/request-otp") public Map<String,String> forgot(@Valid @RequestBody EmailOtpRequest r){return Map.of("message",service.requestPasswordReset(r.email()));}
 @PostMapping("/password/forgot/reset") public Map<String,String> reset(@Valid @RequestBody ForgotResetRequest r){service.resetPassword(r);return Map.of("message","Password reset successfully. Please log in again.");}
 @PostMapping("/password/change") public Map<String,String> change(@Valid @RequestBody ChangePasswordRequest r){service.changePassword(r);return Map.of("message","Password changed successfully.");}
 @PostMapping("/phone/request-otp") public Map<String,String> phone(@Valid @RequestBody PhoneRequest r){return Map.of("message",service.requestPhoneOtp(r.phone()));}
 @PostMapping("/phone/verify-otp") public AuthResponse verifyPhone(@Valid @RequestBody PhoneVerifyRequest r){return service.verifyPhone(r.otp());}
 @GetMapping("/oauth/providers")
 public Map<String,Boolean> oauthProviders(){
   return Map.of("google",registrations.findByRegistrationId("google")!=null,
                 "facebook",registrations.findByRegistrationId("facebook")!=null);
 }
 @PostMapping("/oauth/exchange")
 public AuthResponse exchange(@Valid @RequestBody OAuthExchangeRequest request){
   return oauthExchange.exchange(request.code());
 }
 @GetMapping("/health") @ResponseStatus(HttpStatus.OK) public Map<String,String> health(){return Map.of("status","UP");}
}
