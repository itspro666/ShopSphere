package com.shopsphere.user.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "admin_mfa_operator_recovery_requests",
       indexes = {
           @Index(name = "idx_admin_mfa_operator_recovery_status_expiry", columnList = "status,expires_at"),
           @Index(name = "idx_admin_mfa_operator_recovery_target", columnList = "target_user_id,status")
       })
public class AdminMfaOperatorRecoveryRequest {
    @Id @Column(length = 36) private String id;
    @Column(name = "target_user_id", nullable = false, length = 36) private String targetUserId;
    @Column(name = "requester_user_id", nullable = false, length = 36) private String requesterUserId;
    @Column(name = "approver_user_id", length = 36) private String approverUserId;
    @Column(name = "case_reference", nullable = false, length = 64) private String caseReference;
    @Column(nullable = false, length = 500) private String reason;
    @Column(nullable = false, length = 16) private String status;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "approved_at") private Instant approvedAt;
    @Column(name = "cancelled_at") private Instant cancelledAt;
    @Version @Column(name = "row_version", nullable = false) private long rowVersion;

    protected AdminMfaOperatorRecoveryRequest() { }
    public AdminMfaOperatorRecoveryRequest(String id, String targetUserId, String requesterUserId,
            String caseReference, String reason, Instant createdAt, Instant expiresAt) {
        this.id=id; this.targetUserId=targetUserId; this.requesterUserId=requesterUserId;
        this.caseReference=caseReference; this.reason=reason; this.status="PENDING";
        this.createdAt=createdAt; this.expiresAt=expiresAt;
    }
    public void approve(String approver, Instant now) {
        if (!"PENDING".equals(status)) throw new IllegalStateException("Request is not pending");
        if (approver == null || approver.isBlank()
                || approver.equals(requesterUserId) || approver.equals(targetUserId)) {
            throw new IllegalArgumentException("A distinct eligible operator must approve this request");
        }
        approverUserId=approver; approvedAt=now; status="APPROVED";
    }
    public void cancel(Instant now) {
        if (!"PENDING".equals(status)) throw new IllegalStateException("Request is not pending");
        cancelledAt=now; status="CANCELLED";
    }
    public void expire() { if ("PENDING".equals(status)) status="EXPIRED"; }
    public String getId(){return id;} public String getTargetUserId(){return targetUserId;}
    public String getRequesterUserId(){return requesterUserId;} public String getApproverUserId(){return approverUserId;}
    public String getCaseReference(){return caseReference;} public String getReason(){return reason;}
    public String getStatus(){return status;} public Instant getCreatedAt(){return createdAt;}
    public Instant getExpiresAt(){return expiresAt;} public Instant getApprovedAt(){return approvedAt;}
}
