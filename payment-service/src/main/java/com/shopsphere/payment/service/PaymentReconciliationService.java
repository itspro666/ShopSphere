package com.shopsphere.payment.service;

import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.domain.PaymentReconciliationAudit;
import com.shopsphere.payment.repo.PaymentReconciliationAuditRepository;
import com.shopsphere.payment.repo.PaymentRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@Service
public class PaymentReconciliationService {
    private final PaymentRepository payments;
    private final PaymentProvider provider;
    private final OutboxService outbox;
    private final PaymentReconciliationAuditRepository audit;
    private final TransactionTemplate requiresNew;

    public PaymentReconciliationService(PaymentRepository payments, PaymentProvider provider,
                                        OutboxService outbox, PaymentReconciliationAuditRepository audit,
                                        PlatformTransactionManager transactionManager) {
        this.payments = payments;
        this.provider = provider;
        this.outbox = outbox;
        this.audit = audit;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<com.shopsphere.payment.api.PaymentDtos.PaymentReconciliationAuditEntry> auditHistory(String orderId) {
        return audit.findByOrderIdOrderByCreatedAtAsc(orderId).stream()
                .map(entry -> new com.shopsphere.payment.api.PaymentDtos.PaymentReconciliationAuditEntry(
                        entry.getId(), entry.getOrderId(), entry.getPaymentId(), entry.getActorUserId(),
                        entry.getProviderPaymentId(), entry.getPreviousStatus(),
                        entry.getResultingStatus(), entry.getCreatedAt()))
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    public PaymentReconciliationResult reconcile(String orderId) {
        PaymentRecord snapshot = payments.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
        if (!"RAZORPAY".equals(snapshot.getMethod()) || snapshot.getProviderOrderId() == null) {
            throw new IllegalStateException("Only Razorpay payments with a provider order can be reconciled");
        }
        if ("CAPTURED".equals(snapshot.getStatus())) {
            return new PaymentReconciliationResult(orderId, "CAPTURED",
                    snapshot.getProviderPaymentId(), false, "Payment is already captured locally.");
        }
        if (!"PENDING".equals(snapshot.getStatus()) && !"FAILED".equals(snapshot.getStatus())) {
            throw new IllegalStateException("Payment is not in a reconcilable state");
        }

        // Fetch all provider attempts without holding a database transaction or row lock.
        List<PaymentProvider.ProviderPayment> attempts =
                provider.fetchPaymentsForOrder(snapshot.getProviderOrderId());
        if (attempts == null) {
            throw new IllegalStateException("Provider returned no usable payment reconciliation response");
        }
        long expectedAmount = snapshot.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        List<PaymentProvider.ProviderPayment> captured = attempts.stream()
                .filter(item -> item != null && "captured".equalsIgnoreCase(item.status()))
                .toList();

        if (captured.isEmpty()) {
            return new PaymentReconciliationResult(orderId, snapshot.getStatus(), null,
                    false, "No captured provider payment was found. Local payment state was not changed.");
        }
        if (captured.size() != 1) {
            throw new IllegalStateException("Multiple captured provider payments exist for this order; manual provider investigation is required");
        }

        PaymentProvider.ProviderPayment confirmed = captured.get(0);
        if (confirmed.id() == null || confirmed.id().isBlank()
                || !snapshot.getProviderOrderId().equals(confirmed.orderId())
                || confirmed.amount() != expectedAmount
                || !snapshot.getCurrency().equals(confirmed.currency())) {
            throw new IllegalStateException("Captured provider payment does not match the local order amount, currency, or provider order");
        }

        return requiresNew.execute(status -> {
            PaymentRecord payment = payments.findLockedByOrderId(orderId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
            if (!snapshot.getProviderOrderId().equals(payment.getProviderOrderId())) {
                throw new IllegalStateException("Provider order changed during reconciliation");
            }
            if ("CAPTURED".equals(payment.getStatus())) {
                if (!confirmed.id().equals(payment.getProviderPaymentId())) {
                    throw new IllegalStateException("A different provider payment was already captured locally; manual investigation is required");
                }
                return new PaymentReconciliationResult(orderId, "CAPTURED",
                        payment.getProviderPaymentId(), false, "Payment was captured while reconciliation was in progress.");
            }
            if (!"PENDING".equals(payment.getStatus()) && !"FAILED".equals(payment.getStatus())) {
                throw new IllegalStateException("Payment state changed during reconciliation; refresh and retry");
            }
            String previousStatus = payment.getStatus();
            payment.captured(confirmed.id());
            audit.save(new PaymentReconciliationAudit(payment.getId(), payment.getOrderId(),
                    CurrentUser.require().userId(), confirmed.id(), previousStatus, payment.getStatus()));
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentSucceeded", payment.getOrderId(),
                    Map.of("orderId", payment.getOrderId(), "paymentId", payment.getId(),
                            "source", "admin-reconciliation"));
            return new PaymentReconciliationResult(orderId, payment.getStatus(),
                    payment.getProviderPaymentId(), true,
                    "Provider-confirmed captured payment was reconciled. Order processing continues asynchronously.");
        });
    }

    public record PaymentReconciliationResult(String orderId, String paymentStatus,
                                               String providerPaymentId, boolean reconciled,
                                               String message) {}
}
