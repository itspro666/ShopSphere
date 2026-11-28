package com.shopsphere.user.domain;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="users",uniqueConstraints=@UniqueConstraint(name="uk_users_email",columnNames="email"))
public class UserAccount {
 @Id @Column(length=36) private String id;
 @Column(nullable=false,length=120) private String name;
 @Column(nullable=false,length=190) private String email;
 @Column(name="password_hash",nullable=false,length=100) private String passwordHash;
 @Column(length=20) private String phone;
 @Column(name="email_verified",nullable=false) private boolean emailVerified;
 @Column(name="phone_verified",nullable=false) private boolean phoneVerified;
 @Column(nullable=false,length=20) private String role;
 @Column(nullable=false) private boolean enabled;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
 protected UserAccount(){}
 public UserAccount(String id,String name,String email,String passwordHash,String phone){this.id=id;this.name=name;this.email=email;this.passwordHash=passwordHash;this.phone=phone;this.emailVerified=true;this.phoneVerified=false;this.role="CUSTOMER";this.enabled=true;this.createdAt=Instant.now();}
 public String getId(){return id;} public String getName(){return name;} public String getEmail(){return email;} public String getPasswordHash(){return passwordHash;} public String getPhone(){return phone;} public boolean isEmailVerified(){return emailVerified;} public boolean isPhoneVerified(){return phoneVerified;} public String getRole(){return role;} public boolean isEnabled(){return enabled;}
 public void setPasswordHash(String h){passwordHash=h;} public void setPhone(String p){phone=p;phoneVerified=false;} public void verifyPhone(){phoneVerified=true;}
 public void promoteToAdmin(){
  if (!enabled) throw new IllegalStateException("Disabled accounts cannot be promoted");
  if (!emailVerified) throw new IllegalStateException("Email must be verified before admin promotion");
  if (!"CUSTOMER".equals(role)) throw new IllegalStateException("Only customer accounts can be promoted");
  role="ADMIN";
 }
}
