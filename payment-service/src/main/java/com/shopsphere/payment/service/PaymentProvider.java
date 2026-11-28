package com.shopsphere.payment.service;

import java.math.BigDecimal;

public interface PaymentProvider {
    ProviderOrder createOrder(String orderId, BigDecimal amount, String currency);
    boolean verifyCheckoutSignature(String providerOrderId, String paymentId, String signature);
    ProviderPayment fetchPayment(String paymentId);
    boolean verifyWebhookSignature(String rawBody, String signature);
    String keyId();

    default ProviderRefund refund(String paymentId, long amountMinor, String idempotencyKey, String receipt) {
        throw new UnsupportedOperationException("Refunds are not supported by the configured payment provider");
    }

    default ProviderRefund fetchRefund(String refundId) {
        throw new UnsupportedOperationException("Refund reconciliation is not supported by the configured payment provider");
    }

    record ProviderOrder(String id) {}
    record ProviderPayment(String id, String orderId, String status, long amount, String currency) {}
    record ProviderRefund(String id, String status, String paymentId, long amount, String currency) {}
}
