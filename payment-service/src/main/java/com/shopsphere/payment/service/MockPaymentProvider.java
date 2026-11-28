package com.shopsphere.payment.service;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;import org.springframework.beans.factory.annotation.Value;import org.springframework.stereotype.Component;import java.math.BigDecimal;
@Component @ConditionalOnProperty(name="app.payment.provider",havingValue="mock",matchIfMissing=true)
public class MockPaymentProvider implements PaymentProvider {
 private final String key;public MockPaymentProvider(@Value("${app.payment.mock-key-id:mock_key}") String key){this.key=key;}
 public ProviderOrder createOrder(String orderId,BigDecimal amount,String currency){return new ProviderOrder("mock_order_"+orderId);}
 public boolean verifyCheckoutSignature(String o,String p,String s){return false;}
 public ProviderPayment fetchPayment(String p){return new ProviderPayment(p,"","created",0,"INR");}
 public java.util.List<ProviderPayment> fetchPaymentsForOrder(String orderId){return java.util.List.of();}
 public boolean verifyWebhookSignature(String raw,String sig){return false;}
 public ProviderRefund refund(String paymentId,long amountMinor,String idempotencyKey,String receipt,String currency){return new ProviderRefund("mock_refund_"+idempotencyKey,"processed",paymentId,amountMinor,currency,"r-"+idempotencyKey);}
 public ProviderRefund fetchRefund(String refundId){throw new UnsupportedOperationException("Refund reconciliation requires the Razorpay provider");}
 public String keyId(){return key;}
}
