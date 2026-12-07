package com.shopsphere.payment.service;

import com.shopsphere.common.outbox.ProcessedEventRepository;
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

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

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
        properties.add("APP_ENV", () -> "development");
        properties.add("JWT_SECRET", () -> "test-only-secret-that-is-long-enough-for-jwt-validation");
        properties.add("PAYMENT_PROVIDER", () -> "razorpay");
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private ProcessedEventRepository processedEvents;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate newIndependentTransaction() {
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transactions;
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
    void rolledBackWebhookTransactionReleasesItsEventClaim() {
        String eventId = UUID.randomUUID().toString();
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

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
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

        assertEquals(Integer.valueOf(1), transactions.execute(status -> processedEvents.claim(firstId)));
        assertEquals(Integer.valueOf(1), transactions.execute(status -> processedEvents.claim(secondId)));
        assertEquals(Integer.valueOf(0), transactions.execute(status -> processedEvents.claim(firstId)));
        assertEquals(Integer.valueOf(0), transactions.execute(status -> processedEvents.claim(secondId)));
    }
}
