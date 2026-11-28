package com.shopsphere.payment.service;
import java.math.BigDecimal;
public interface PaymentProvider {
 ProviderOrder createOrder(String orderId,BigDecimal amount,String currency);
 boolean verifyCheckoutSignature(String providerOrderId,String paymentId,String signature);
 ProviderPayment fetchPayment(String paymentId);
 boolean verifyWebhookSignature(String rawBody,String signature);
 String keyId();
 record ProviderOrder(String id){}
 record ProviderPayment(String id,String orderId,String status,long amount,String currency){}
}
