package com.shopsphere.user.service;
import com.shopsphere.common.security.JwtTokenService;import com.shopsphere.common.security.CurrentUser;import com.shopsphere.user.api.AuthDtos.*;import com.shopsphere.user.domain.*;import com.shopsphere.user.repo.*;
import org.springframework.security.crypto.password.PasswordEncoder;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import java.util.List;import java.util.UUID;

@Service public class AuthService {

 private final UserRepository users;
 private final PendingRegistrationRepository pending;
 private final PasswordEncoder encoder;
 private final OtpService otp;
 private final JwtTokenService tokens;


 public AuthService(UserRepository users,PendingRegistrationRepository pending,
                    PasswordEncoder encoder,OtpService otp,JwtTokenService tokens) {
    this.users=users;
    this.pending=pending;
    this.encoder=encoder;
    this.otp=otp;
    this.tokens=tokens;
 }

 @Transactional
 public String requestRegistration(RegisterRequest r)
 {
  String email=norm(r.email());

  if(users.existsByEmail(email))
       throw new IllegalArgumentException("An account with this email already exists");

  pending.save(new PendingRegistration(email,r.name().trim(),encoder.encode(r.password()),blankToNull(r.phone())));
  otp.sendEmail(email,"EMAIL_VERIFICATION");
  return "Verification code sent if the address can receive email. It expires in 5 minutes.";
 }

 @Transactional
 public AuthResponse verifyRegistration(VerifyEmailRequest r)
 {
     String email=norm(r.email());
     if(!otp.verify(email,"EMAIL_VERIFICATION",r.otp()))
           throw new IllegalArgumentException("Invalid or expired code");
           PendingRegistration p=pending.findById(email).orElseThrow(()->new IllegalArgumentException("Registration request expired; start again"));

           if(users.existsByEmail(email))
               throw new IllegalArgumentException("Account already exists");UserAccount u=users.save(new UserAccount(UUID.randomUUID().toString(),p.getName(),email,p.getPasswordHash(),p.getPhone()));pending.delete(p);return token(u);}
 @Transactional(readOnly=true) public AuthResponse login(LoginRequest r){UserAccount u=users.findByEmail(norm(r.email())).orElseThrow(()->new IllegalArgumentException("Invalid email or password"));if(!encoder.matches(r.password(),u.getPasswordHash())||!u.isEnabled()||!u.isEmailVerified())throw new IllegalArgumentException("Invalid email or password");return token(u);}
 @Transactional public String requestPasswordReset(String email){String normalized=norm(email);users.findByEmail(normalized).ifPresent(u->{try{otp.sendEmail(normalized,"PASSWORD_RESET");}catch(OtpCooldownException cooldown){/* Keep account-existence responses uniform. */}});return "If the account exists, a password reset code has been sent.";}
 @Transactional public void resetPassword(ForgotResetRequest r){String email=norm(r.email());if(!otp.verify(email,"PASSWORD_RESET",r.otp()))throw new IllegalArgumentException("Invalid or expired code");UserAccount u=users.findByEmail(email).orElseThrow(()->new IllegalArgumentException("Invalid or expired code"));u.setPasswordHash(encoder.encode(r.newPassword()));}
 @Transactional public String requestPhoneOtp(String phone){var p=CurrentUser.require();UserAccount u=users.findById(p.userId()).orElseThrow();u.setPhone(phone);otp.sendSms(phone,"PHONE_VERIFICATION");return "Phone verification code sent.";}
 @Transactional public AuthResponse verifyPhone(String code){var p=CurrentUser.require();UserAccount u=users.findById(p.userId()).orElseThrow();if(u.getPhone()==null)throw new IllegalStateException("Add a phone number first");if(!otp.verify(u.getPhone(),"PHONE_VERIFICATION",code))throw new IllegalArgumentException("Invalid or expired code");u.verifyPhone();return token(u);}
 @Transactional public void changePassword(ChangePasswordRequest r){var p=CurrentUser.require();UserAccount u=users.findById(p.userId()).orElseThrow();if(!encoder.matches(r.currentPassword(),u.getPasswordHash()))throw new IllegalArgumentException("Current password is incorrect");u.setPasswordHash(encoder.encode(r.newPassword()));}
 private AuthResponse token(UserAccount u){String token=tokens.issue(u.getId(),u.getEmail(),u.isPhoneVerified(),List.of(u.getRole()));return new AuthResponse(token,"Bearer",tokens.getExpirySeconds(),u.getId(),u.getEmail(),u.isPhoneVerified(),u.getRole());}
 private String norm(String e){return e.trim().toLowerCase(java.util.Locale.ROOT);}private String blankToNull(String s){return s==null||s.isBlank()?null:s.trim();}
}
