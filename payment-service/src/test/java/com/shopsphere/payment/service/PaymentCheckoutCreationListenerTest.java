package com.shopsphere.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shopsphere.common.events.EventEnvelope;
import com.shopsphere.common.outbox.OutboxService;
import com.shopsphere.common.outbox.ProcessedEventRepository;
import com.shopsphere.payment.repo.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import java.time.Duration;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;

class PaymentCheckoutCreationListenerTest {
    private ObjectMapper mapper;
    private PaymentProvider provider;
    private PaymentRepository payments;
    private ProcessedEventRepository processed;
    private OutboxService outbox;
    private PlatformTransactionManager transactionManager;
    private StringRedisTemplate redis;
    private PaymentCheckoutCreationListener listener;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper();
        provider = mock(PaymentProvider.class);
        payments = mock(PaymentRepository.class);
        processed = mock(ProcessedEventRepository.class);
        outbox = mock(OutboxService.class);
        transactionManager = mock(PlatformTransactionManager.class);
        redis = mock(StringRedisTemplate.class);
        listener = new PaymentCheckoutCreationListener(
                mapper, provider, payments, processed, outbox, transactionManager, redis);
    }

    @Test
    void rejectsCheckoutWhenPayloadOrderDoesNotMatchAggregate() throws Exception {
        ObjectNode payload = mapper.createObjectNode().put("orderId", "different-order");
        EventEnvelope event = new EventEnvelope(
                "event-123", "PaymentCheckoutRequested", "order-123", Instant.now(), payload);

        assertThrows(IllegalArgumentException.class,
                () -> listener.createCheckout(mapper.writeValueAsString(event)));

        verifyNoInteractions(provider, payments, processed, outbox);
    }

    @Test
    void rejectsCheckoutWhenPayloadIsNotAnObject() throws Exception {
        EventEnvelope event = new EventEnvelope(
                "event-123", "PaymentCheckoutRequested", "order-123",
                Instant.now(), mapper.getNodeFactory().textNode("invalid"));

        assertThrows(IllegalArgumentException.class,
                () -> listener.createCheckout(mapper.writeValueAsString(event)));

        verifyNoInteractions(provider, payments, processed, outbox);
    }

    @Test
    void rejectsNullCheckoutEnvelopeWithoutCallingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> listener.createCheckout("null"));

        verifyNoInteractions(provider, payments, processed, outbox);
    }


    @Test
    void waitsForAnExistingCheckoutLeaseBeforeContinuing() throws Exception {
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        org.mockito.Mockito.when(redis.opsForValue()).thenReturn(values);
        org.mockito.Mockito.when(values.setIfAbsent(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(Duration.class))).thenReturn(false, true);
        org.mockito.Mockito.when(payments.findByOrderId("order-123")).thenReturn(Optional.empty());

        ObjectNode payload = mapper.createObjectNode().put("orderId", "order-123");
        EventEnvelope event = new EventEnvelope(
                "event-123", "PaymentCheckoutRequested", "order-123", Instant.now(), payload);

        assertThrows(IllegalStateException.class,
                () -> listener.createCheckout(mapper.writeValueAsString(event)));

        verify(values, org.mockito.Mockito.times(2)).setIfAbsent(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(Duration.class));
        verify(payments).findByOrderId("order-123");
        verifyNoInteractions(provider, processed, outbox);
    }

}
