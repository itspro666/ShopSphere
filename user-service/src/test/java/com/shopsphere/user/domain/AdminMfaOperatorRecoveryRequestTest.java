package com.shopsphere.user.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class AdminMfaOperatorRecoveryRequestTest {
    @Test
    void approvalRecordsSecondDistinctOperatorAndBecomesTerminal() {
        Instant now = Instant.parse("2026-12-07T12:00:00Z");
        AdminMfaOperatorRecoveryRequest request = new AdminMfaOperatorRecoveryRequest(
                "request-1", "target-admin", "requester-admin", "INC-123",
                "Administrator lost authenticator and recovery codes.", now, now.plusSeconds(86400));

        request.approve("approver-admin", now.plusSeconds(60));

        assertEquals("APPROVED", request.getStatus());
        assertEquals("approver-admin", request.getApproverUserId());
        assertEquals(now.plusSeconds(60), request.getApprovedAt());
        assertThrows(IllegalStateException.class, () -> request.cancel(now.plusSeconds(90)));
    }

    @Test
    void requesterAndTargetCannotApproveTheirOwnRecoveryRequest() {
        Instant now = Instant.parse("2026-12-07T12:00:00Z");
        AdminMfaOperatorRecoveryRequest request = new AdminMfaOperatorRecoveryRequest(
                "request-self", "target-admin", "requester-admin", "INC-126",
                "Administrator lost authenticator and recovery codes.", now, now.plusSeconds(86400));

        assertThrows(IllegalArgumentException.class, () -> request.approve("requester-admin", now));
        assertThrows(IllegalArgumentException.class, () -> request.approve("target-admin", now));
        assertEquals("PENDING", request.getStatus());
        assertNull(request.getApproverUserId());
    }

    @Test
    void pendingRequestCanBeCancelledOrExpiredOnlyOnce() {
        Instant now = Instant.parse("2026-12-07T12:00:00Z");
        AdminMfaOperatorRecoveryRequest cancelled = new AdminMfaOperatorRecoveryRequest(
                "request-2", "target-admin", "requester-admin", "INC-124",
                "Administrator lost authenticator and recovery codes.", now, now.plusSeconds(86400));
        cancelled.cancel(now.plusSeconds(5));
        assertEquals("CANCELLED", cancelled.getStatus());

        AdminMfaOperatorRecoveryRequest expired = new AdminMfaOperatorRecoveryRequest(
                "request-3", "target-admin-2", "requester-admin", "INC-125",
                "Administrator lost authenticator and recovery codes.", now, now.plusSeconds(10));
        expired.expire();
        assertEquals("EXPIRED", expired.getStatus());
    }
}
