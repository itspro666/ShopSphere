package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.EventEnvelope;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.repo.PaymentRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Performs provider checkout creation outside a database transaction.
 * Razorpay receipt lookup makes retries recover the same provider order if the
 * provider accepted a request but the response or local commit was lost.
 */
@Component
public class PaymentCheckoutCreationListener {
    private static final Duration CHECKOUT_LOCK_TTL = Duration.ofSeconds(60);
    private static final Duration CHECKOUT_LOCK_WAIT = Duration.ofSeconds(65);
    private static final String CHECKOUT_LOCK_PREFIX = "shopsphere:payment-checkout:create:";
    private static final DefaultRedisScript<Long> RELEASE_LOCK = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end",
            Long.class);
    private final ObjectMapper mapper;
    private final PaymentProvider provider;
    private final PaymentRepository payments;
    private final ProcessedEventRepository processed;
    private final OutboxService outbox;
    private final TransactionTemplate transaction;
    private final StringRedisTemplate redis;

    public PaymentCheckoutCreationListener(ObjectMapper mapper, PaymentProvider provider,
                                            PaymentRepository payments,
                                            ProcessedEventRepository processed,
                                            OutboxService outbox,
                                            PlatformTransactionManager transactionManager,
                                            StringRedisTemplate redis) {
        this.mapper = mapper;
        this.provider = provider;
        this.payments = payments;
        this.processed = processed;
        this.outbox = outbox;
        this.redis = redis;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private void acquireCheckoutLease(String lockKey, String lockToken) {
        long deadline = System.nanoTime() + CHECKOUT_LOCK_WAIT.toNanos();
        while (true) {
            final Boolean acquired;
            try {
                acquired = redis.opsForValue().setIfAbsent(lockKey, lockToken, CHECKOUT_LOCK_TTL);
            } catch (RuntimeException failure) {
                throw new IllegalStateException("Checkout coordination is unavailable", failure);
            }
            if (Boolean.TRUE.equals(acquired)) return;
            if (System.nanoTime() >= deadline) {
                throw new IllegalStateException("Timed out waiting for the in-progress checkout lease");
            }
            try {
                Thread.sleep(100L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for checkout coordination", interrupted);
            }
        }
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_EVENTS,
            groupId = "payment-checkout-creation-v1")
    public void createCheckout(String raw) throws Exception {
        EventEnvelope event = mapper.readValue(raw, EventEnvelope.class);
        if (event == null) {
            throw new IllegalArgumentException("Checkout event must not be null");
        }
        if (!"PaymentCheckoutRequested".equals(event.type())) return;
        if (event.eventId() == null || event.eventId().isBlank()
                || event.eventId().length() > 36 || event.aggregateId() == null
                || event.aggregateId().isBlank() || event.aggregateId().length() > 36
                || event.payload() == null || !event.payload().isObject()) {
            throw new IllegalArgumentException("Checkout event is missing a valid event ID, order ID, or object payload");
        }

        String orderId = event.aggregateId();
        String payloadOrderId = event.payload().path("orderId").asText("");
        if (!orderId.equals(payloadOrderId)) {
            throw new IllegalArgumentException("Checkout event aggregate and payload order IDs do not match");
        }

        // The DB transaction must stay closed during provider I/O, so serialize
        // same-order creation with a short Redis lease. A competing delivery throws
        // and is retried by Kafka; it must not claim the event or call the provider.
        String lockKey = CHECKOUT_LOCK_PREFIX + orderId;
        String lockToken = UUID.randomUUID().toString();
        acquireCheckoutLease(lockKey, lockToken);

        Throwable operationFailure = null;
        try {
            PaymentRecord snapshot = payments.findByOrderId(orderId)
                    .orElseThrow(() -> new IllegalStateException("Checkout requested before payment record exists"));
            if (!"CREATING".equals(snapshot.getStatus())) {
                transaction.executeWithoutResult(status -> processed.claim(event.eventId()));
                return;
            }

            // No DB transaction is open during this external network call.
            PaymentProvider.ProviderOrder providerOrder =
                    provider.createOrder(orderId, snapshot.getAmount(), snapshot.getCurrency());
            if (providerOrder == null || providerOrder.id() == null || providerOrder.id().isBlank()) {
                throw new IllegalStateException("Payment provider returned an invalid checkout order");
            }

            transaction.executeWithoutResult(status -> {
                if (processed.claim(event.eventId()) != 1) return;
                PaymentRecord payment = payments.findLockedByOrderId(orderId)
                        .orElseThrow(() -> new IllegalStateException("Payment record disappeared during checkout creation"));
                if (!"CREATING".equals(payment.getStatus())) return;

                payment.providerOrder(providerOrder.id());
                outbox.publishLater(KafkaTopics.PAYMENT_EVENTS, "PaymentInitiated", orderId,
                        Map.of("orderId", orderId, "providerOrderId", providerOrder.id(),
                                "keyId", provider.keyId(), "amount", payment.getAmount().toPlainString(),
                                "currency", payment.getCurrency()));
            });
        } catch (Exception | Error failure) {
            operationFailure = failure;
            throw failure;
        } finally {
            try {
                redis.execute(RELEASE_LOCK, List.of(lockKey), lockToken);
            } catch (RuntimeException releaseFailure) {
                // The lease expires automatically. Preserve the original failure if
                // provider/finalization work already failed; otherwise surface the
                // coordination failure so Kafka can safely retry the idempotent event.
                if (operationFailure != null) {
                    operationFailure.addSuppressed(releaseFailure);
                } else {
                    throw new IllegalStateException("Checkout coordination lease could not be released", releaseFailure);
                }
            }
        }
    }
}
