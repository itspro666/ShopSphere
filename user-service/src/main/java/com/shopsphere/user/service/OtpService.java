package com.shopsphere.user.service;

import com.shopsphere.user.domain.OtpChallenge;
import com.shopsphere.user.repo.OtpChallengeRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

@Service
public class OtpService {

 private static final long COOLDOWN_MS = 60_000;
 private static final long OTP_VALIDITY_SECONDS = 300;

 private final OtpChallengeRepository repo;
 private final OtpDelivery delivery;
 private final JdbcTemplate jdbcTemplate;
 private final String secret;

 private final SecureRandom random = new SecureRandom();

 public OtpService(
         OtpChallengeRepository repo,
         OtpDelivery delivery,
         JdbcTemplate jdbcTemplate,
         @Value("${app.otp.hmac-secret}") String secret) {

  this.repo = repo;
  this.delivery = delivery;
  this.jdbcTemplate = jdbcTemplate;
  this.secret = secret;

  if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
   throw new IllegalArgumentException(
           "OTP HMAC secret must contain at least 32 bytes"
   );
  }
 }

 @Transactional(noRollbackFor = OtpCooldownException.class)
 public void sendEmail(String email, String purpose) {
  send(email, purpose, true);
 }

 @Transactional(noRollbackFor = OtpCooldownException.class)
 public void sendSms(String phone, String purpose) {
  send(phone, purpose, false);
 }

 private void send(
         String destination,
         String purpose,
         boolean email) {

  if (destination == null || destination.isBlank()) {
   throw new IllegalArgumentException("OTP destination is required");
  }

  if (purpose == null || purpose.isBlank()) {
   throw new IllegalArgumentException("OTP purpose is required");
  }

  destination = destination.trim();

  acquireCoordinationLock(destination, purpose);

  Long lastRequested = jdbcTemplate.queryForObject(
          """
          SELECT last_requested_at_ms
          FROM otp_request_locks
          WHERE destination = ?
            AND purpose = ?
          FOR UPDATE
          """,
          (rs, rowNum) -> {
           long value = rs.getLong("last_requested_at_ms");
           return rs.wasNull() ? null : value;
          },
          destination,
          purpose
  );

  long now = Instant.now().toEpochMilli();

  if (lastRequested != null
          && now - lastRequested < COOLDOWN_MS) {

   throw new OtpCooldownException(
           "Please wait 60 seconds before requesting another code"
   );
  }

  String otp = String.format(
          "%06d",
          random.nextInt(1_000_000)
  );

  OtpChallenge challenge = new OtpChallenge(
          UUID.randomUUID().toString(),
          destination,
          purpose,
          OtpHasher.hash(secret, destination, purpose, otp),
          Instant.ofEpochMilli(now)
                  .plusSeconds(OTP_VALIDITY_SECONDS)
  );

  repo.saveAndFlush(challenge);

  // Delivery must succeed before recording the cooldown.
  // If delivery throws an exception, the database transaction rolls back.
  if (email) {
   delivery.sendEmailOtp(destination, otp, purpose);
  } else {
   delivery.sendSmsOtp(destination, otp, purpose);
  }

  jdbcTemplate.update(
          """
          UPDATE otp_request_locks
          SET last_requested_at_ms = ?
          WHERE destination = ?
            AND purpose = ?
          """,
          now,
          destination,
          purpose
  );
 }

 private void acquireCoordinationLock(
         String destination,
         String purpose) {

  jdbcTemplate.update(
          """
          INSERT IGNORE INTO otp_request_locks
              (destination, purpose, last_requested_at_ms)
          VALUES (?, ?, NULL)
          """,
          destination,
          purpose
  );
 }

 @Transactional(propagation = Propagation.REQUIRES_NEW)
 public boolean verify(
         String destination,
         String purpose,
         String otp) {

  if (destination == null
          || purpose == null
          || otp == null
          || !otp.matches("\\d{6}")) {
   return false;
  }

  destination = destination.trim();

  acquireCoordinationLock(destination, purpose);

  jdbcTemplate.queryForObject(
          """
          SELECT destination
          FROM otp_request_locks
          WHERE destination = ?
            AND purpose = ?
          FOR UPDATE
          """,
          String.class,
          destination,
          purpose
  );

  var challenge = repo
          .findTopByDestinationAndPurposeOrderByCreatedAtDesc(
                  destination,
                  purpose
          )
          .orElse(null);

  if (challenge == null) {
   return false;
  }

  Instant now = Instant.now();

  if (challenge.getConsumedAt() != null
          || !challenge.getExpiresAt().isAfter(now)
          || challenge.getAttempts() >= challenge.getMaxAttempts()) {
   return false;
  }

  String calculatedHash = OtpHasher.hash(
          secret,
          destination,
          purpose,
          otp
  );

  if (!OtpHasher.matches(
          challenge.getOtpHash(),
          calculatedHash)) {

   challenge.failedAttempt();
   return false;
  }

  challenge.consume();

  return true;
 }
}