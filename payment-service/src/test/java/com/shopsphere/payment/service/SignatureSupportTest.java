package com.shopsphere.payment.service;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class SignatureSupportTest {
 @Test void hmacMatchesOnlyCorrectSignature(){String sig=SignatureSupport.hmac("test-secret-12345678901234567890","order_1|pay_1");assertTrue(SignatureSupport.equal(sig,SignatureSupport.hmac("test-secret-12345678901234567890","order_1|pay_1")));assertFalse(SignatureSupport.equal(sig,SignatureSupport.hmac("test-secret-12345678901234567890","order_1|pay_2")));}
 @Test void nullSignatureIsNeverAccepted(){assertFalse(SignatureSupport.equal("expected",null));}
}
