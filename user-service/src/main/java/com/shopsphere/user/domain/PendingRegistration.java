package com.shopsphere.user.domain;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="pending_registrations")
public class PendingRegistration {
 @Id @Column(length=190) private String email;
 @Column(nullable=false,length=120) private String name;
 @Column(name="password_hash",nullable=false,length=100) private String passwordHash;
 @Column(length=20) private String phone;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 protected PendingRegistration(){}
 public PendingRegistration(String email,String name,String hash,String phone){this.email=email;this.name=name;this.passwordHash=hash;this.phone=phone;this.createdAt=Instant.now();}
 public String getEmail(){return email;} public String getName(){return name;} public String getPasswordHash(){return passwordHash;} public String getPhone(){return phone;}
}
