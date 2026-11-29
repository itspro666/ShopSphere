package com.shopsphere.user.api;
import jakarta.validation.constraints.*;
public final class AuthDtos {
 private AuthDtos(){}
 public record RegisterRequest(@NotBlank @Size(max=120) String name,@NotBlank @Email @Size(max=190) String email,@NotBlank @Size(min=8,max=128) @Pattern(regexp="^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S+$",message="Password must include upper, lower, digit and special character; spaces are not allowed") String password,@Pattern(regexp="^$|^\\+?[1-9]\\d{7,14}$",message="Phone must be in international format") String phone){}
 public record EmailOtpRequest(@NotBlank @Email String email){}
 public record VerifyEmailRequest(@NotBlank @Email String email,@NotBlank @Pattern(regexp="\\d{6}") String otp){}
 public record LoginRequest(@NotBlank @Email String email,@NotBlank String password){}
 public record ForgotResetRequest(@NotBlank @Email String email,@NotBlank @Pattern(regexp="\\d{6}") String otp,@NotBlank @Size(min=8,max=128) @Pattern(regexp="^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S+$") String newPassword){}
 public record PhoneRequest(@NotBlank @Pattern(regexp="^\\+?[1-9]\\d{7,14}$") String phone){}
 public record PhoneVerifyRequest(@NotBlank @Pattern(regexp="\\d{6}") String otp){}
 public record ChangePasswordRequest(@NotBlank String currentPassword,@NotBlank @Size(min=8,max=128) @Pattern(regexp="^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])\\S+$") String newPassword){}
 public record OAuthExchangeRequest(@NotBlank @Size(max=128) String code){}
 public record WhatsAppPhoneRequest(@NotBlank @Pattern(regexp="^\\+[1-9]\\d{7,14}$",message="Phone must include its international country code") String phone){}
 public record WhatsAppVerificationStart(boolean verified,String phone,String whatsappUrl,long expiresInSeconds,String message){}
 public record WhatsAppPhoneStatus(String phone,boolean phoneVerified,AuthResponse auth){}
 public record AuthResponse(String accessToken,String tokenType,long expiresIn,String userId,String email,boolean phoneVerified,String role){}
}
