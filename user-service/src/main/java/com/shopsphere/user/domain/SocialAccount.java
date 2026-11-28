package com.shopsphere.user.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "social_accounts",
       uniqueConstraints = @UniqueConstraint(name = "uk_social_provider_subject",
               columnNames = {"provider", "provider_subject"}),
       indexes = @Index(name = "idx_social_user_id", columnList = "user_id"))
public class SocialAccount {
    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 20)
    private String provider;

    @Column(name = "provider_subject", nullable = false, length = 190)
    private String providerSubject;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "provider_email", length = 190)
    private String providerEmail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SocialAccount() {}

    public SocialAccount(String id, String provider, String providerSubject,
                         String userId, String providerEmail) {
        this.id = id;
        this.provider = provider;
        this.providerSubject = providerSubject;
        this.userId = userId;
        this.providerEmail = providerEmail;
        this.createdAt = Instant.now();
    }

    public String getUserId() { return userId; }
}
