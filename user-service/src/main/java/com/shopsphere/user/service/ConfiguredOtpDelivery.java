package com.shopsphere.user.service;

import java.io.UnsupportedEncodingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.MimeMessageHelper;
import jakarta.mail.MessagingException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class ConfiguredOtpDelivery implements OtpDelivery {
    private static final Logger log = LoggerFactory.getLogger(ConfiguredOtpDelivery.class);

    private final ObjectProvider<JavaMailSender> mailProvider;
    private final String mailMode;
    private final String smsProvider;
    private final String from;
    private final String accountSid;
    private final String authToken;
    private final String smsFrom;

    public ConfiguredOtpDelivery(
            ObjectProvider<JavaMailSender> mailProvider,
            @Value("${app.notifications.mode:console}") String mailMode,
            @Value("${app.sms.provider:console}") String smsProvider,
            @Value("${app.mail.from:}") String from,
            @Value("${app.sms.account-sid:}") String accountSid,
            @Value("${app.sms.auth-token:}") String authToken,
            @Value("${app.sms.from:}") String smsFrom,
            @Value("${app.environment:development}") String appEnvironment) {
        this.mailProvider = mailProvider;
        this.mailMode = mailMode.trim().toLowerCase(java.util.Locale.ROOT);
        this.smsProvider = smsProvider.trim().toLowerCase(java.util.Locale.ROOT);
        this.from = from;
        this.accountSid = accountSid;
        this.authToken = authToken;
        this.smsFrom = smsFrom;

        if (!this.mailMode.equals("console") && !this.mailMode.equals("smtp")) {
            throw new IllegalArgumentException("MAIL_MODE must be console or smtp");
        }
        if (!this.smsProvider.equals("console") && !this.smsProvider.equals("twilio")) {
            throw new IllegalArgumentException("SMS_PROVIDER must be console or twilio");
        }

        boolean production = "production".equalsIgnoreCase(appEnvironment)
                || "prod".equalsIgnoreCase(appEnvironment);
        if (production && (this.mailMode.equals("console") || this.smsProvider.equals("console"))) {
            throw new IllegalStateException(
                    "Console OTP delivery is disabled in production. Configure SMTP and a real SMS provider.");
        }
    }

    @Override
    public void sendEmailOtp(String email, String otp, String purpose) {
        if (mailMode.equals("console")) {
            log.warn("LOCAL DEVELOPMENT ONLY - email OTP for {} ({}) = {}",
                    maskEmail(email), purpose, otp);
            return;
        }

        JavaMailSender mail = mailProvider.getIfAvailable();
        if (mail == null) {
            throw new IllegalStateException("SMTP mail sender is not configured");
        }

        try {
            var mimeMessage = mail.createMimeMessage();
            var message = new MimeMessageHelper(mimeMessage, true, java.nio.charset.StandardCharsets.UTF_8.name());
            message.setFrom(from, "ShopSphere");
            message.setTo(email);
            message.setSubject(ShopSphereEmailTemplate.subject(purpose));
            message.setText(
                    "Your ShopSphere verification code is " + otp + ". It expires in 5 minutes. Do not share it.",
                    ShopSphereEmailTemplate.otp(otp, purpose));
            mail.send(mimeMessage);
            log.info("ShopSphere OTP email accepted by configured SMTP server for {}", maskEmail(email));
        } catch (MessagingException
                 | UnsupportedEncodingException
                 | org.springframework.mail.MailException ex) {
            log.error("ShopSphere OTP email delivery failed for {}: {}", maskEmail(email), ex.getMessage());
            throw new IllegalStateException("Unable to send verification email. Please try again later.", ex);
        }
    }

    @Override
    public void sendSmsOtp(String phone, String otp, String purpose) {
        if (smsProvider.equals("console")) {
            // The OTP remains visible for local testing; the recipient's full number is not logged.
            log.warn("LOCAL DEVELOPMENT ONLY - SMS OTP for {} ({}) = {}",
                    maskPhone(phone), purpose, otp);
            return;
        }

        if (accountSid.isBlank() || authToken.isBlank() || smsFrom.isBlank()) {
            throw new IllegalStateException("Twilio credentials are not configured");
        }

        var form = new LinkedMultiValueMap<String, String>();
        form.add("To", phone);
        form.add("From", smsFrom);
        form.add("Body", "ShopSphere code: " + otp + ". Expires in 5 minutes.");

        RestClient.builder()
                .baseUrl("https://api.twilio.com/2010-04-01/Accounts/" + accountSid)
                .defaultHeaders(headers -> headers.setBasicAuth(accountSid, authToken))
                .build()
                .post()
                .uri("/Messages.json")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .toBodilessEntity();
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) return "[empty]";
        String compact = phone.trim();
        int visible = Math.min(4, compact.length());
        return "*".repeat(compact.length() - visible) + compact.substring(compact.length() - visible);
    }

    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) return "[empty]";
        int separator = email.indexOf('@');
        if (separator <= 0) return "***";
        String local = email.substring(0, separator);
        String visible = local.length() == 1 ? local : local.substring(0, 1);
        return visible + "***" + email.substring(separator);
    }
}
