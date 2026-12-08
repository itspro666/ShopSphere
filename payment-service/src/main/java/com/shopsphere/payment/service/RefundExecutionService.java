package com.shopsphere.payment.service;

import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.domain.RefundReconciliationAudit;
import com.shopsphere.payment.repo.PaymentRepository;
import com.shopsphere.payment.repo.RefundReconciliationAuditRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;

@Service
public class RefundExecutionService {
    private final PaymentRepository payments;
    private final PaymentProvider provider;
    private final OutboxService outbox;
    private final RefundReconciliationAuditRepository audit;
    private final TransactionTemplate requiresNew;

    public RefundExecutionService(PaymentRepository payments, PaymentProvider provider,
                                  OutboxService outbox, RefundReconciliationAuditRepository audit,
                                  PlatformTransactionManager transactionManager) {
        this.payments = payments;
        this.provider = provider;
        this.outbox = outbox;
        this.audit = audit;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public boolean paymentExists(String orderId) {
        return payments.findByOrderId(orderId).isPresent();
    }

    public PaymentRecord savePayment(PaymentRecord payment) {
        // Force the unique order_id constraint to be checked before any provider
        // request is made. Concurrent PaymentRequested events for one order must
        // not both create external checkout orders.
        return payments.saveAndFlush(payment);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void executeLatePaymentRefund(String orderId) {
        RefundCommand command = requiresNew.execute(status -> {
            PaymentRecord payment = payments.findLockedByOrderId(orderId)
                    .orElseThrow(() -> new IllegalStateException("Refund requested before payment record exists"));
            if (!"CAPTURED".equals(payment.getStatus()) || payment.getProviderPaymentId() == null) {
                throw new IllegalStateException("Late-payment refund requested for a payment that is not captured");
            }
            if ("SUBMITTED".equals(payment.getRefundStatus()) || "PROCESSED".equals(payment.getRefundStatus())
                    || "FAILED".equals(payment.getRefundStatus())) {
                return null; // Kafka redelivery must not loop on a terminal refund; admin retry is explicit.
            }
            String key = UUID.nameUUIDFromBytes(("shopsphere-late-refund:" + orderId)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
            String previousStatus = payment.getRefundStatus();
            payment.beginRefund(key);
            audit.save(new RefundReconciliationAudit(payment.getId(), payment.getOrderId(),
                    "system", "LATE_REFUND_REQUESTED", payment.getRefundProviderId(), null,
                    payment.getRefundIdempotencyKey(), previousStatus, payment.getRefundStatus()));
            return command(payment);
        });
        if (command != null) submit(command, "LATE_PAYMENT_REFUND", "system");
    }

    @PreAuthorize("hasRole('ADMIN')")
    public com.shopsphere.payment.api.PaymentDtos.RefundCase reconcileRefund(String orderId, String actorUserId) {
        PaymentRecord snapshot = payments.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
        if (!"CAPTURED".equals(snapshot.getStatus()) || snapshot.getProviderPaymentId() == null) {
            throw new IllegalStateException("A captured payment is required for refund reconciliation");
        }
        if (snapshot.getRefundIdempotencyKey() == null || snapshot.getRefundIdempotencyKey().isBlank()) {
            throw new IllegalStateException("Refund attempt has no persisted idempotency key; manual investigation is required");
        }
        PaymentProvider.ProviderRefund providerRefund;
        if (snapshot.getRefundProviderId() == null || snapshot.getRefundProviderId().isBlank()) {
            if (!"PENDING".equals(snapshot.getRefundStatus())) {
                throw new IllegalStateException("No uncertain refund attempt is available to reconcile");
            }
            String expectedReceipt = receipt(snapshot.getRefundIdempotencyKey());
            var matches = provider.fetchRefundsForPayment(snapshot.getProviderPaymentId()).stream()
                    .filter(item -> item != null && expectedReceipt.equals(item.receipt())).toList();
            if (matches.size() != 1) {
                throw new IllegalStateException(matches.isEmpty()
                        ? "No refund found for this attempt; resume with the same idempotency key"
                        : "Multiple refunds match this attempt receipt; manual investigation is required");
            }
            providerRefund = matches.get(0);
        } else {
            providerRefund = provider.fetchRefund(snapshot.getRefundProviderId());
        }
        validateProviderRefund(snapshot, providerRefund);
        return requiresNew.execute(status -> {
            PaymentRecord payment = payments.findLockedByOrderId(orderId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
            if (!java.util.Objects.equals(snapshot.getRefundIdempotencyKey(), payment.getRefundIdempotencyKey())
                    || !java.util.Objects.equals(snapshot.getRefundProviderId(), payment.getRefundProviderId())) {
                throw new IllegalStateException("Refund attempt changed during reconciliation; refresh and retry");
            }
            String previousStatus = payment.getRefundStatus();
            if (payment.getRefundProviderId() == null) payment.refundSubmitted(providerRefund.id());
            payment.reconcileRefund(providerRefund.id(), providerRefund.status());
            audit.save(new RefundReconciliationAudit(payment.getId(), payment.getOrderId(),
                    actorUserId, "RECONCILE", snapshot.getRefundProviderId(), providerRefund.id(),
                    payment.getRefundIdempotencyKey(), previousStatus, payment.getRefundStatus()));
            return new com.shopsphere.payment.api.PaymentDtos.RefundCase(payment.getOrderId(), payment.getId(),
                    payment.getRefundStatus(), payment.getRefundProviderId(), payment.getAmount().toPlainString(),
                    payment.getCurrency(), payment.getCreatedAt());
        });
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void retryFailedRefund(String orderId, String actorUserId) {
        PaymentRecord snapshot = payments.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
        if (!"FAILED".equals(snapshot.getRefundStatus()) || snapshot.getRefundProviderId() == null) {
            throw new IllegalStateException("Refund must be reconciled to a provider-confirmed FAILED state before retry");
        }
        PaymentProvider.ProviderRefund current = provider.fetchRefund(snapshot.getRefundProviderId());
        validateProviderRefund(snapshot, current);
        if (!"failed".equalsIgnoreCase(current.status())) {
            throw new IllegalStateException("Provider does not currently confirm a failed refund; retry refused");
        }

        RefundCommand command = requiresNew.execute(status -> {
            PaymentRecord payment = payments.findLockedByOrderId(orderId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
            if (!"FAILED".equals(payment.getRefundStatus())
                    || !snapshot.getRefundProviderId().equals(payment.getRefundProviderId())) {
                throw new IllegalStateException("Refund state changed during retry; reconcile again");
            }
            String previousId = payment.getRefundProviderId();
            String previousStatus = payment.getRefundStatus();
            String key = UUID.randomUUID().toString();
            payment.beginExplicitRefundRetry(key);
            audit.save(new RefundReconciliationAudit(payment.getId(), payment.getOrderId(),
                    actorUserId, "RETRY_REQUESTED", previousId, null,
                    payment.getRefundIdempotencyKey(), previousStatus, payment.getRefundStatus()));
            return command(payment);
        });
        submit(command, "MANUAL_REFUND_RETRY", actorUserId);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void resumeUncertainRefund(String orderId, String actorUserId) {
        RefundCommand command = requiresNew.execute(status -> {
            PaymentRecord payment = payments.findLockedByOrderId(orderId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
            if (!"PENDING".equals(payment.getRefundStatus())
                    || payment.getRefundProviderId() != null
                    || payment.getRefundIdempotencyKey() == null
                    || payment.getRefundIdempotencyKey().isBlank()) {
                throw new IllegalStateException("Only an uncertain pending refund with a persisted idempotency key can be resumed");
            }
            audit.save(new RefundReconciliationAudit(payment.getId(), payment.getOrderId(),
                    actorUserId, "RESUME_REQUESTED", payment.getRefundProviderId(), null,
                    payment.getRefundIdempotencyKey(), payment.getRefundStatus(), payment.getRefundStatus()));
            return command(payment);
        });
        submit(command, "RESUME_UNCERTAIN_REFUND", actorUserId);
    }

    private RefundCommand command(PaymentRecord payment) {
        long amountMinor = payment.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        return new RefundCommand(payment.getOrderId(), payment.getId(), payment.getProviderPaymentId(),
                payment.getRefundIdempotencyKey(), amountMinor, payment.getCurrency());
    }

    private void submit(RefundCommand command, String action, String actorUserId) {
        PaymentProvider.ProviderRefund refund = provider.refund(command.providerPaymentId(),
                command.amountMinor(), command.idempotencyKey(), receipt(command.idempotencyKey()), command.currency());
        if (refund == null || refund.id() == null || refund.id().isBlank()
                || !command.providerPaymentId().equals(refund.paymentId())
                || refund.amount() != command.amountMinor()
                || !command.currency().equals(refund.currency())
                || !receipt(command.idempotencyKey()).equals(refund.receipt())) {
            throw new IllegalStateException("Payment provider returned a mismatched refund response");
        }
        String providerStatus = refund.status() == null ? "" : refund.status().toLowerCase(java.util.Locale.ROOT);
        requiresNew.executeWithoutResult(status -> {
            PaymentRecord payment = payments.findLockedByOrderId(command.orderId())
                    .orElseThrow(() -> new IllegalStateException("Payment disappeared while refund was submitted"));
            if (!command.idempotencyKey().equals(payment.getRefundIdempotencyKey())) {
                throw new IllegalStateException("Refund attempt changed while provider request was in flight");
            }
            // Distinct duplicate Kafka deliveries can both leave the initial lock
            // with the same stable idempotency key before either provider call returns.
            // Only the first finalizer may publish the resulting refund event.
            if (payment.getRefundProviderId() != null) {
                if (!payment.getRefundProviderId().equals(refund.id())) {
                    throw new IllegalStateException("Provider returned different refund IDs for the same idempotency key");
                }
                if ("SUBMITTED".equals(payment.getRefundStatus())
                        || "PROCESSED".equals(payment.getRefundStatus())
                        || "FAILED".equals(payment.getRefundStatus())) {
                    return;
                }
            }
            if ("PENDING".equals(payment.getRefundStatus())) payment.refundSubmitted(refund.id());
            if ("processed".equals(providerStatus)) payment.refundProcessed(refund.id());
            else if ("failed".equals(providerStatus)) payment.refundFailed(refund.id());
            else if (!"pending".equals(providerStatus)) {
                throw new IllegalStateException("Payment provider returned an unsupported refund status");
            }
            audit.save(new RefundReconciliationAudit(payment.getId(), payment.getOrderId(),
                    actorUserId, action, null, refund.id(), payment.getRefundIdempotencyKey(),
                    "PENDING", payment.getRefundStatus()));
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS,
                    "processed".equals(providerStatus) ? "RefundProcessed"
                            : "failed".equals(providerStatus) ? "RefundFailed" : "RefundSubmitted",
                    payment.getOrderId(), Map.of("orderId", payment.getOrderId(),
                            "paymentId", payment.getId(), "providerRefundId", refund.id(),
                            "status", providerStatus, "amount", payment.getAmount().toPlainString(),
                            "currency", payment.getCurrency()));
        });
    }

    private void validateProviderRefund(PaymentRecord payment, PaymentProvider.ProviderRefund refund) {
        long expected = payment.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        if (refund == null || refund.id() == null || refund.id().isBlank()
                || payment.getRefundIdempotencyKey() == null || payment.getRefundIdempotencyKey().isBlank()
                || !payment.getProviderPaymentId().equals(refund.paymentId())
                || expected != refund.amount() || !payment.getCurrency().equals(refund.currency())
                || !receipt(payment.getRefundIdempotencyKey()).equals(refund.receipt())
                || (payment.getRefundProviderId() != null && !payment.getRefundProviderId().equals(refund.id()))) {
            throw new IllegalStateException("Provider refund details do not match the payment; retry refused");
        }
    }

    private String receipt(String idempotencyKey) { return "r-" + idempotencyKey; }

    private record RefundCommand(String orderId, String paymentId, String providerPaymentId,
                                 String idempotencyKey, long amountMinor, String currency) {}
}
