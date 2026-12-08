package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEvent;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.payment.api.PaymentDtos.MockCompleteRequest;
import com.shopsphere.payment.api.PaymentDtos.RefundCase;
import com.shopsphere.payment.api.PaymentDtos.RefundAuditEntry;
import com.shopsphere.payment.api.PaymentDtos.VerifyRequest;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.RefundReconciliationAuditRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import com.shopsphere.payment.repo.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.Set;

@Service
public class PaymentService {
    private static final Set<String> SUPPORTED_WEBHOOK_EVENTS = Set.of(
            "payment.captured", "payment.failed",
            "refund.created", "refund.processed", "refund.failed");
    private final PaymentRepository repo;
    private final PaymentProvider provider;
    private final OutboxService outbox;
    private final ObjectMapper mapper;
    private final ProcessedEventRepository processedWebhooks;
    private final RefundReconciliationAuditRepository refundAudit;
    private final RefundExecutionService refundExecution;
    private final PaymentReconciliationService paymentReconciliation;
    private final String mode;
    private final boolean mockEnabled;
    private final TransactionTemplate paymentTransaction;

    public PaymentService(PaymentRepository repo, PaymentProvider provider, OutboxService outbox,
                          ObjectMapper mapper, ProcessedEventRepository processedWebhooks,
                          RefundReconciliationAuditRepository refundAudit,
                          RefundExecutionService refundExecution,
                          PaymentReconciliationService paymentReconciliation,
                          PlatformTransactionManager transactionManager,
                          @Value("${app.payment.provider}") String mode,
                          @Value("${app.payment.mock-enabled:false}") boolean mockEnabled,
                          @Value("${app.environment}") String environment) {
        this.repo = repo;
        this.provider = provider;
        this.outbox = outbox;
        this.mapper = mapper;
        this.processedWebhooks = processedWebhooks;
        this.refundAudit = refundAudit;
        this.refundExecution = refundExecution;
        this.paymentReconciliation = paymentReconciliation;
        this.paymentTransaction = new TransactionTemplate(transactionManager);
        this.paymentTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.mode = mode;
        this.mockEnabled = mockEnabled;
        if (!"development".equalsIgnoreCase(environment)
                && ("mock".equalsIgnoreCase(mode) || mockEnabled)) {
            throw new IllegalStateException("Mock payments are permitted only in the development environment");
        }
    }

    public Map<String, Object> verify(VerifyRequest request) {
        var user = CurrentUser.require();
        PaymentRecord snapshot = repo.findByOrderIdAndUserId(request.orderId(), user.userId())
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));

        if (!"RAZORPAY".equals(snapshot.getMethod())
                || !request.razorpayOrderId().equals(snapshot.getProviderOrderId())) {
            throw new IllegalArgumentException("Payment reference mismatch");
        }
        if (!provider.verifyCheckoutSignature(
                snapshot.getProviderOrderId(), request.razorpayPaymentId(), request.razorpaySignature())) {
            throw new IllegalArgumentException("Payment signature is invalid");
        }

        if ("CAPTURED".equals(snapshot.getStatus())) {
            if (!request.razorpayPaymentId().equals(snapshot.getProviderPaymentId())) {
                throw new IllegalArgumentException("Payment was already captured with a different payment reference");
            }
            return capturedResponse(snapshot.getOrderId(), "Payment was already verified.");
        }
        if (!"PENDING".equals(snapshot.getStatus())) {
            throw new IllegalStateException("Payment is not in a verifiable pending state");
        }

        // Provider network I/O deliberately happens without a database transaction
        // or row lock. The locked finalization below rechecks every mutable reference.
        PaymentProvider.ProviderPayment providerPayment = provider.fetchPayment(request.razorpayPaymentId());
        long expectedAmount = snapshot.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        if (providerPayment == null
                || !request.razorpayPaymentId().equals(providerPayment.id())
                || !"captured".equalsIgnoreCase(providerPayment.status())
                || !snapshot.getProviderOrderId().equals(providerPayment.orderId())
                || providerPayment.amount() != expectedAmount
                || !snapshot.getCurrency().equals(providerPayment.currency())) {
            throw new IllegalArgumentException("Provider has not confirmed a matching captured payment");
        }

        return paymentTransaction.execute(status -> {
            PaymentRecord payment = repo.findLockedByOrderIdAndUserId(request.orderId(), user.userId())
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
            if (!"RAZORPAY".equals(payment.getMethod())
                    || !snapshot.getProviderOrderId().equals(payment.getProviderOrderId())
                    || !request.razorpayOrderId().equals(payment.getProviderOrderId())
                    || !snapshot.getId().equals(payment.getId())
                    || payment.getAmount().compareTo(snapshot.getAmount()) != 0
                    || !payment.getCurrency().equals(snapshot.getCurrency())) {
                throw new IllegalStateException("Payment details changed during provider verification");
            }

            if ("CAPTURED".equals(payment.getStatus())) {
                if (!request.razorpayPaymentId().equals(payment.getProviderPaymentId())) {
                    throw new IllegalArgumentException("Payment was already captured with a different payment reference");
                }
                return capturedResponse(payment.getOrderId(), "Payment was already verified.");
            }
            if (!"PENDING".equals(payment.getStatus())) {
                throw new IllegalStateException("Payment state changed during provider verification; reconcile before retrying");
            }

            payment.captured(providerPayment.id());
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentSucceeded", payment.getOrderId(),
                    Map.of("orderId", payment.getOrderId(), "paymentId", payment.getId()));
            return capturedResponse(payment.getOrderId(),
                    "Payment verified. Order confirmation is processed asynchronously.");
        });
    }

    @Transactional
    public Map<String, Object> completeMock(MockCompleteRequest request) {
        if (!"mock".equalsIgnoreCase(mode) || !mockEnabled) {
            throw new IllegalStateException("Mock payment is disabled");
        }
        var user = CurrentUser.require();
        PaymentRecord payment = repo.findLockedByOrderIdAndUserId(request.orderId(), user.userId())
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
        if (!"RAZORPAY".equals(payment.getMethod()) || !"PENDING".equals(payment.getStatus())) {
            throw new IllegalArgumentException("No pending mock payment found");
        }

        payment.captured("mock_payment_" + UUID.randomUUID());
        outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentSucceeded", payment.getOrderId(),
                Map.of("orderId", payment.getOrderId(), "paymentId", payment.getId(), "mock", true));
        return Map.of("status", "CAPTURED_IN_DEVELOPMENT_ONLY", "orderId", payment.getOrderId());
    }

    @Transactional
    public void webhook(String rawBody, String signature, String providerEventId) throws Exception {
        if (!provider.verifyWebhookSignature(rawBody, signature)) {
            throw new IllegalArgumentException("Invalid webhook signature");
        }
        if (providerEventId == null || !providerEventId.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new IllegalArgumentException("Missing or invalid Razorpay event identifier");
        }

        // Parse and classify the signed body before claiming either deduplication key.
        // Unsupported provider notifications are acknowledged without consuming an
        // event ID, while malformed bodies cannot poison the replay ledger.
        JsonNode root = mapper.readTree(rawBody);
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("Razorpay webhook body must be a JSON object");
        }
        String event = root.path("event").asText("");
        if (!SUPPORTED_WEBHOOK_EVENTS.contains(event)) return;

        String internalEventId = UUID.nameUUIDFromBytes(
                ("razorpay-webhook:" + providerEventId).getBytes(StandardCharsets.UTF_8)).toString();
        // Claim both the provider ID and a digest of the signed raw body. The header
        // is not covered by the body HMAC, so the second key prevents header replay.
        if (processedWebhooks.claim(internalEventId) == 0) return;
        String bodyEventId = bodyEventId(rawBody);
        if (processedWebhooks.claim(bodyEventId) == 0) return;

        switch (event) {
            case "payment.captured", "payment.failed" -> handlePaymentWebhook(event, root);
            case "refund.created", "refund.processed", "refund.failed" -> handleRefundWebhook(event, root);
            default -> throw new IllegalStateException("Unsupported Razorpay webhook event passed validation");
        }
    }

    private String bodyEventId(String rawBody) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(("razorpay-webhook-body:" + rawBody).getBytes(StandardCharsets.UTF_8));
            // The processed-event key is a 36-character UUID column. Preserve 128
            // bits from SHA-256 and format them as a UUID for schema compatibility.
            byte[] key = java.util.Arrays.copyOf(digest, 16);
            java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(key);
            return new UUID(buffer.getLong(), buffer.getLong()).toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private void handlePaymentWebhook(String event, JsonNode root) {
        JsonNode entity = root.path("payload").path("payment").path("entity");
        String providerPaymentId = entity.path("id").asText();
        String providerOrderId = entity.path("order_id").asText();
        if (providerOrderId.isBlank() || providerPaymentId.isBlank()) {
            throw new IllegalArgumentException("Webhook is missing its provider payment or order reference");
        }

        PaymentRecord payment = repo.findLockedByProviderOrderId(providerOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown provider order"));

        long expectedAmount = payment.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        String expectedProviderStatus = "payment.captured".equals(event) ? "captured" : "failed";
        if (entity.path("amount").asLong(-1) != expectedAmount
                || !payment.getCurrency().equals(entity.path("currency").asText())
                || !expectedProviderStatus.equalsIgnoreCase(entity.path("status").asText())) {
            throw new IllegalArgumentException("Webhook payment amount, currency or status does not match the order");
        }

        if ("payment.captured".equals(event)) {
            if ("CAPTURED".equals(payment.getStatus())) {
                if (!providerPaymentId.equals(payment.getProviderPaymentId())) {
                    throw new IllegalArgumentException("Order was already captured with a different payment reference");
                }
                return;
            }
            if (!"PENDING".equals(payment.getStatus()) && !"FAILED".equals(payment.getStatus())) {
                throw new IllegalStateException("Captured webhook received for a payment outside a recoverable state");
            }
            // Provider events can arrive out of order: a signed captured event is authoritative
            // even if a failed event was processed first. The order saga decides whether to
            // confirm the order or compensate with a refund if it has already been cancelled.
            payment.captured(providerPaymentId);
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentSucceeded", payment.getOrderId(),
                    Map.of("orderId", payment.getOrderId(), "paymentId", payment.getId(), "source", "webhook"));
        } else if (!"CAPTURED".equals(payment.getStatus()) && !"FAILED".equals(payment.getStatus())) {
            payment.failed();
            outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentFailed", payment.getOrderId(),
                    Map.of("orderId", payment.getOrderId(),
                            "reason", "Payment provider reported a failed payment", "source", "webhook"));
        }
    }

    private void handleRefundWebhook(String event, JsonNode root) {
        JsonNode entity = root.path("payload").path("refund").path("entity");
        String refundId = entity.path("id").asText();
        String providerPaymentId = entity.path("payment_id").asText();
        long amount = entity.path("amount").asLong(-1);
        String currency = entity.path("currency").asText();
        String status = entity.path("status").asText();
        String receipt = entity.path("receipt").asText("");

        if (refundId.isBlank() || providerPaymentId.isBlank() || amount <= 0 || currency.isBlank()) {
            throw new IllegalArgumentException("Refund webhook is missing required refund details");
        }
        PaymentRecord payment = repo.findLockedByProviderPaymentId(providerPaymentId)
                .orElseThrow(() -> new IllegalArgumentException("Refund webhook references an unknown payment"));
        long expectedAmount = payment.getAmount().movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
        if (amount != expectedAmount || !payment.getCurrency().equals(currency)) {
            throw new IllegalArgumentException("Refund webhook amount or currency does not match the payment");
        }

        String idempotencyKey = payment.getRefundIdempotencyKey();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Refund webhook references an attempt without a persisted idempotency key");
        }
        String expectedReceipt = "r-" + idempotencyKey;
        if (!refundId.equals(payment.getRefundProviderId())) {
            if (refundAudit.existsByPaymentIdAndResultingRefundId(payment.getId(), refundId)) {
                return; // Delayed webhook from a superseded, previously failed attempt.
            }
            if (!"PENDING".equals(payment.getRefundStatus()) || payment.getRefundProviderId() != null) {
                throw new IllegalArgumentException("Refund webhook does not match the active refund operation");
            }
            if (!expectedReceipt.equals(receipt)) {
                throw new IllegalArgumentException("Refund webhook receipt does not match the active refund attempt");
            }
        } else if (!receipt.isBlank() && !expectedReceipt.equals(receipt)) {
            throw new IllegalArgumentException("Refund webhook receipt does not match the recorded refund attempt");
        }
        if ("PENDING".equals(payment.getRefundStatus())
                && payment.getRefundProviderId() == null) {
            payment.refundSubmitted(refundId);
        }

        if ("refund.processed".equals(event)
                || ("refund.created".equals(event) && "processed".equalsIgnoreCase(status))) {
            if (!"processed".equalsIgnoreCase(status)) {
                throw new IllegalArgumentException("Refund processed event has a non-processed status");
            }
            payment.refundProcessed(refundId);
        } else if ("refund.failed".equals(event)) {
            if (!"failed".equalsIgnoreCase(status)) {
                throw new IllegalArgumentException("Refund failed event has a non-failed status");
            }
            payment.refundFailed(refundId);
        } else if (!"pending".equalsIgnoreCase(status) && !"processed".equalsIgnoreCase(status)) {
            throw new IllegalArgumentException("Refund created event has an unexpected status");
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<RefundCase> refundCases() {
        return repo.findTop100ByRefundStatusInOrderByCreatedAtDesc(
                        List.of("PENDING", "SUBMITTED", "FAILED"))
                .stream()
                .map(payment -> new RefundCase(payment.getOrderId(), payment.getId(),
                        payment.getRefundStatus(), payment.getRefundProviderId(),
                        payment.getAmount().toPlainString(), payment.getCurrency(),
                        payment.getCreatedAt()))
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<RefundAuditEntry> refundAudit(String orderId) {
        return refundAudit.findByOrderIdOrderByCreatedAtAsc(orderId).stream()
                .map(entry -> new RefundAuditEntry(entry.getId(), entry.getOrderId(),
                        entry.getPaymentId(), entry.getActorUserId(), entry.getAction(),
                        entry.getPreviousRefundId(), entry.getResultingRefundId(),
                        entry.getIdempotencyKey(), entry.getPreviousStatus(),
                        entry.getResultingStatus(), entry.getCreatedAt()))
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<com.shopsphere.payment.api.PaymentDtos.PaymentReconciliationAuditEntry> paymentReconciliationAudit(String orderId) {
        return paymentReconciliation.auditHistory(orderId);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public PaymentReconciliationService.PaymentReconciliationResult reconcilePayment(String orderId) {
        return paymentReconciliation.reconcile(orderId);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public RefundCase reconcileRefund(String orderId) {
        return refundExecution.reconcileRefund(orderId, CurrentUser.require().userId());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> retryRefund(String orderId) {
        String actor = CurrentUser.require().userId();
        refundExecution.retryFailedRefund(orderId, actor);
        return Map.of("status", "REFUND_RETRY_SUBMITTED", "orderId", orderId);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> resumeRefund(String orderId) {
        String actor = CurrentUser.require().userId();
        refundExecution.resumeUncertainRefund(orderId, actor);
        return Map.of("status", "REFUND_RETRY_SUBMITTED_WITH_EXISTING_KEY", "orderId", orderId);
    }

    private Map<String, Object> capturedResponse(String orderId, String message) {
        return Map.of("status", "CAPTURED", "orderId", orderId, "message", message);
    }
}
