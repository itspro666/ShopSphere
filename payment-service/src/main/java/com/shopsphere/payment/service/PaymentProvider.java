package com.shopsphere.payment.service;

import java.math.BigDecimal;
import java.util.List;

public interface PaymentProvider {
    ProviderOrder createOrder(String orderId, BigDecimal amount, String currency);
    boolean verifyCheckoutSignature(String providerOrderId, String paymentId, String signature);
    ProviderPayment fetchPayment(String paymentId);
    default List<ProviderPayment> fetchPaymentsForOrder(String providerOrderId) {
        throw new UnsupportedOperationException("Order payment reconciliation is not supported by the configured provider");
    }
    boolean verifyWebhookSignature(String rawBody, String signature);
    String keyId();

    default ProviderRefund refund(String paymentId, long amountMinor, String idempotencyKey, String receipt, String currency) {
        throw new UnsupportedOperationException("Refunds are not supported by the configured payment provider");
    }

    default List<ProviderRefund> fetchRefundsForPayment(String paymentId) {
        throw new UnsupportedOperationException("Payment refund listing is not supported by the configured provider");
    }

    default ProviderRefund fetchRefund(String refundId) {
        throw new UnsupportedOperationException("Refund reconciliation is not supported by the configured payment provider");
    }

    record ProviderOrder(String id) {}
    record ProviderPayment(String id, String orderId, String status, long amount, String currency) {}
    record ProviderRefund(String id, String status, String paymentId, long amount, String currency, String receipt) {}
}
