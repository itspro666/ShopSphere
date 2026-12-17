package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.common.events.KafkaTopics;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.domain.PaymentRecord;
import com.shopsphere.payment.domain.NotificationOutboxMessage;
import com.shopsphere.payment.repo.NotificationOutboxRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import com.shopsphere.payment.repo.PaymentRepository;
import com.shopsphere.payment.repo.RefundReconciliationAuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class ProcessedEventMySqlConcurrencyTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("shopsphere_payment_test")
            .withUsername("payment_test")
            .withPassword("payment_test");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", MYSQL::getJdbcUrl);
        properties.add("DB_USERNAME", MYSQL::getUsername);
        properties.add("DB_PASSWORD", MYSQL::getPassword);
        // Testcontainers uses one isolated test account; production Compose
        // supplies a separate schema-scoped Flyway account.
        properties.add("DB_MIGRATION_USERNAME", MYSQL::getUsername);
        properties.add("DB_MIGRATION_PASSWORD", MYSQL::getPassword);
        properties.add("APP_ENV", () -> "development");
        properties.add("JWT_SECRET", () -> "test-only-secret-that-is-long-enough-for-jwt-validation");
        properties.add("PAYMENT_PROVIDER", () -> "razorpay");
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private ProcessedEventRepository processedEvents;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private NotificationOutboxRepository notificationOutbox;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate newIndependentTransaction() {
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transactions;
    }


    @Test
    void expiredNotificationClaimCannotBeFinalizedByThePreviousWorker() {
        NotificationOutboxMessage notification = new NotificationOutboxMessage(
                "customer@example.com", "Order confirmed", "Order details");
        TransactionTemplate transactions = newIndependentTransaction();
        transactions.execute(status -> notificationOutbox.saveAndFlush(notification));
        String firstToken = transactions.execute(status ->
                notificationOutbox.lockNextDue().orElseThrow().claim());

        assertNotNull(firstToken);
        transactions.executeWithoutResult(status -> jdbcTemplate.update("""
                UPDATE notification_outbox
                SET next_attempt_at = CURRENT_TIMESTAMP(6) - INTERVAL 1 SECOND
                WHERE id = ?
                """, notification.getId()));

        String secondToken = transactions.execute(status ->
                notificationOutbox.lockNextDue().orElseThrow().claim());
        assertNotNull(secondToken);
        assertNotEquals(firstToken, secondToken);

        Boolean staleFinalized = transactions.execute(status ->
                notificationOutbox.findLockedById(notification.getId()).orElseThrow()
                        .markSent(firstToken));
        assertFalse(staleFinalized);

        NotificationOutboxMessage stillSending = transactions.execute(status ->
                notificationOutbox.findLockedById(notification.getId()).orElseThrow());
        assertEquals("SENDING", stillSending.getStatus());
        assertEquals(secondToken, stillSending.getClaimToken());

        Boolean currentFinalized = transactions.execute(status ->
                notificationOutbox.findLockedById(notification.getId()).orElseThrow()
                        .markSent(secondToken));
        assertTrue(currentFinalized);

        NotificationOutboxMessage sent = transactions.execute(status ->
                notificationOutbox.findLockedById(notification.getId()).orElseThrow());
        assertEquals("SENT", sent.getStatus());
        assertNull(sent.getClaimToken());
    }

    @Test
    void concurrentTransactionsCannotBothClaimTheSameWebhookEvent() throws Exception {
        String eventId = UUID.randomUUID().toString();
        TransactionTemplate transactions = newIndependentTransaction();
        CountDownLatch firstClaimInserted = new CountDownLatch(1);
        CountDownLatch allowFirstCommit = new CountDownLatch(1);
        CountDownLatch secondTransactionStarted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() -> transactions.execute(status -> {
                int claimed = processedEvents.claim(eventId);
                firstClaimInserted.countDown();
                try {
                    if (!allowFirstCommit.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to release first webhook transaction");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while holding webhook claim transaction", interrupted);
                }
                return claimed;
            }));

            assertTrue(firstClaimInserted.await(10, TimeUnit.SECONDS),
                    "first transaction should insert its uncommitted claim");

            Future<Integer> second = executor.submit(() -> transactions.execute(status -> {
                secondTransactionStarted.countDown();
                return processedEvents.claim(eventId);
            }));

            assertTrue(secondTransactionStarted.await(10, TimeUnit.SECONDS),
                    "second transaction should attempt the same event claim");
            Thread.sleep(Duration.ofMillis(300));
            assertFalse(second.isDone(),
                    "MySQL should serialize the duplicate INSERT IGNORE behind the uncommitted primary-key insert");

            allowFirstCommit.countDown();
            assertEquals(1, first.get(10, TimeUnit.SECONDS));
            assertEquals(0, second.get(10, TimeUnit.SECONDS),
                    "after the first transaction commits, the competing claim must report a duplicate");
        } finally {
            allowFirstCommit.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void concurrentSignedWebhookDeliveriesApplyPaymentBusinessEffectOnlyOnce() throws Exception {
        String orderId = UUID.randomUUID().toString();
        String userId = UUID.randomUUID().toString();
        String providerOrderId = "provider-order-" + UUID.randomUUID();
        String providerPaymentId = "provider-payment-" + UUID.randomUUID();
        String eventId = "event-" + UUID.randomUUID();
        String body = """
                {
                  "event": "payment.captured",
                  "payload": {
                    "payment": {
                      "entity": {
                        "id": "%s",
                        "order_id": "%s",
                        "amount": 12550,
                        "currency": "INR",
                        "status": "captured"
                      }
                    }
                  }
                }
                """.formatted(providerPaymentId, providerOrderId);

        PaymentRecord initial = new PaymentRecord(orderId, userId, "customer@example.com",
                "RAZORPAY", new BigDecimal("125.50"), "INR");
        initial.providerOrder(providerOrderId);
        newIndependentTransaction().execute(status -> payments.saveAndFlush(initial));

        CountDownLatch bothSignaturesVerified = new CountDownLatch(2);
        PaymentProvider provider = mock(PaymentProvider.class);
        when(provider.verifyWebhookSignature(anyString(), anyString())).thenAnswer(invocation -> {
            bothSignaturesVerified.countDown();
            if (!bothSignaturesVerified.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Both concurrent webhook deliveries did not reach signature verification");
            }
            return true;
        });
        OutboxService outbox = mock(OutboxService.class);
        PaymentService service = new PaymentService(payments, provider, outbox, new ObjectMapper(),
                processedEvents, mock(RefundReconciliationAuditRepository.class),
                mock(RefundExecutionService.class), mock(PaymentReconciliationService.class),
                transactionManager, "razorpay", false, "development");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> deliverWebhook(service, body, eventId));
            var second = executor.submit(() -> deliverWebhook(service, body, eventId));
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        PaymentRecord result = payments.findByOrderId(orderId).orElseThrow();
        assertEquals("CAPTURED", result.getStatus());
        assertEquals(providerPaymentId, result.getProviderPaymentId());
        verify(outbox, times(1)).publishLater(eq(KafkaTopics.PAYMENT_EVENTS),
                eq("PaymentSucceeded"), eq(orderId), anyMap());
    }

    @Test
    void concurrentLatePaymentRefundDeliveriesPublishOnlyOneRefundResult() throws Exception {
        String orderId = UUID.randomUUID().toString();
        String providerPaymentId = "provider-payment-" + UUID.randomUUID();
        String idempotencyKey = UUID.nameUUIDFromBytes(
                ("shopsphere-late-refund:" + orderId).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        String receipt = "r-" + idempotencyKey;

        PaymentRecord payment = new PaymentRecord(orderId, UUID.randomUUID().toString(),
                "customer@example.com", "RAZORPAY", new BigDecimal("125.50"), "INR");
        payment.providerOrder("provider-order-" + UUID.randomUUID());
        payment.captured(providerPaymentId);
        newIndependentTransaction().execute(status -> payments.saveAndFlush(payment));

        CountDownLatch bothProviderRequests = new CountDownLatch(2);
        PaymentProvider provider = mock(PaymentProvider.class);
        when(provider.refund(eq(providerPaymentId), eq(12550L), eq(idempotencyKey), eq(receipt), eq("INR")))
                .thenAnswer(invocation -> {
                    bothProviderRequests.countDown();
                    if (!bothProviderRequests.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Both duplicate refund deliveries did not reach provider submission");
                    }
                    return new PaymentProvider.ProviderRefund(
                            "provider-refund-" + orderId, "processed", providerPaymentId,
                            12550, "INR", receipt);
                });
        OutboxService outbox = mock(OutboxService.class);
        RefundReconciliationAuditRepository audit = mock(RefundReconciliationAuditRepository.class);
        RefundExecutionService refunds = new RefundExecutionService(
                payments, provider, outbox, audit, transactionManager);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> refunds.executeLatePaymentRefund(orderId));
            var second = executor.submit(() -> refunds.executeLatePaymentRefund(orderId));
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        PaymentRecord result = payments.findByOrderId(orderId).orElseThrow();
        assertEquals("PROCESSED", result.getRefundStatus());
        assertEquals("provider-refund-" + orderId, result.getRefundProviderId());
        verify(provider, times(2)).refund(
                providerPaymentId, 12550L, idempotencyKey, receipt, "INR");
        verify(outbox, times(1)).publishLater(eq(KafkaTopics.PAYMENT_EVENTS),
                eq("RefundProcessed"), eq(orderId), anyMap());
    }

    private void deliverWebhook(PaymentService service, String body, String eventId) {
        newIndependentTransaction().execute(status -> {
            try {
                service.webhook(body, "valid-signature", eventId);
            } catch (Exception failure) {
                throw new IllegalStateException("Concurrent webhook delivery failed", failure);
            }
            return null;
        });
    }

    @Test
    void rolledBackWebhookTransactionReleasesItsEventClaim() {
        String eventId = UUID.randomUUID().toString();
        TransactionTemplate transactions = newIndependentTransaction();

        assertThrows(IllegalStateException.class, () -> transactions.execute(status -> {
            assertEquals(1, processedEvents.claim(eventId));
            throw new IllegalStateException("simulate failed webhook business processing");
        }));

        assertEquals(Integer.valueOf(1), transactions.execute(status -> processedEvents.claim(eventId)),
                "a failed webhook transaction must not leave a committed deduplication claim");
    }

    @Test
    void distinctWebhookEventIdsCanBeClaimedIndependently() {
        String firstId = UUID.randomUUID().toString();
        String secondId = UUID.randomUUID().toString();
        TransactionTemplate transactions = newIndependentTransaction();

        assertEquals(Integer.valueOf(1), transactions.execute(status -> processedEvents.claim(firstId)));
        assertEquals(Integer.valueOf(1), transactions.execute(status -> processedEvents.claim(secondId)));
        assertEquals(Integer.valueOf(0), transactions.execute(status -> processedEvents.claim(firstId)));
        assertEquals(Integer.valueOf(0), transactions.execute(status -> processedEvents.claim(secondId)));
    }
}
