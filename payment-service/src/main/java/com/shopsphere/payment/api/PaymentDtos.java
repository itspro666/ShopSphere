package com.shopsphere.payment.api;
import jakarta.validation.constraints.*;
public final class PaymentDtos {
 private PaymentDtos(){}
 public record VerifyRequest(@NotBlank String orderId,@NotBlank String razorpayOrderId,@NotBlank String razorpayPaymentId,@NotBlank String razorpaySignature){}
 public record PaymentView(String orderId,String status,String method,String providerOrderId,String keyId,String checkoutMode){}
 public record MockCompleteRequest(@NotBlank String orderId){}
 public record RefundCase(String orderId,String paymentId,String refundStatus,String providerRefundId,String amount,String currency,java.time.Instant createdAt){}
 public record RefundAuditEntry(String id,String orderId,String paymentId,String actorUserId,String action,String previousRefundId,String resultingRefundId,String idempotencyKey,String previousStatus,String resultingStatus,java.time.Instant createdAt){}
 public record PaymentReconciliationAuditEntry(String id,String orderId,String paymentId,String actorUserId,String providerPaymentId,String previousStatus,String resultingStatus,java.time.Instant createdAt){}
}
