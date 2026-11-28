package com.shopsphere.user.domain;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="otp_challenges",indexes=@Index(name="idx_otp_destination_purpose",columnList="destination,purpose,created_at"))
public class OtpChallenge {
 @Id @Column(length=36) private String id;
 @Column(nullable=false,length=190) private String destination;
 @Column(nullable=false,length=32) private String purpose;
 @Column(name="otp_hash",nullable=false,length=64) private String otpHash;
 @Column(nullable=false) private int attempts;
 @Column(name="max_attempts",nullable=false) private int maxAttempts;
 @Column(name="expires_at",nullable=false) private Instant expiresAt;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 @Column(name="consumed_at") private Instant consumedAt;
 protected OtpChallenge(){}
 public OtpChallenge(String id,String destination,String purpose,String hash,Instant expiresAt){this.id=id;this.destination=destination;this.purpose=purpose;this.otpHash=hash;this.expiresAt=expiresAt;this.createdAt=Instant.now();this.maxAttempts=5;}
 public String getDestination(){return destination;} public String getPurpose(){return purpose;} public String getOtpHash(){return otpHash;} public int getAttempts(){return attempts;} public int getMaxAttempts(){return maxAttempts;} public Instant getExpiresAt(){return expiresAt;} public Instant getCreatedAt(){return createdAt;} public Instant getConsumedAt(){return consumedAt;}
 public void failedAttempt(){attempts++;} public void consume(){consumedAt=Instant.now();}
}
