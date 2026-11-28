package com.shopsphere.user.service;
public interface OtpDelivery { void sendEmailOtp(String email,String otp,String purpose); void sendSmsOtp(String phone,String otp,String purpose); }
