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

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class PaymentCheckoutCreationListenerTest {
    private ObjectMapper mapper;
    private PaymentProvider provider;
    private PaymentRepository payments;
    private ProcessedEventRepository processed;
    private OutboxService outbox;
    private PlatformTransactionManager transactionManager;
    private PaymentCheckoutCreationListener listener;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper();
        provider = mock(PaymentProvider.class);
        payments = mock(PaymentRepository.class);
        processed = mock(ProcessedEventRepository.class);
        outbox = mock(OutboxService.class);
        transactionManager = mock(PlatformTransactionManager.class);
        listener = new PaymentCheckoutCreationListener(
                mapper, provider, payments, processed, outbox, transactionManager);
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

}
