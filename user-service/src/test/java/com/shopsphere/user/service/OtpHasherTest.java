package com.shopsphere.user.service;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class OtpHasherTest {
 @Test void hashIsDeterministicAndPurposeBound(){String a=OtpHasher.hash("a-long-test-secret-with-32-characters!","a@example.com","REGISTRATION","123456");String b=OtpHasher.hash("a-long-test-secret-with-32-characters!","a@example.com","PASSWORD_RESET","123456");assertEquals(a,OtpHasher.hash("a-long-test-secret-with-32-characters!","a@example.com","REGISTRATION","123456"));assertNotEquals(a,b);}
 @Test void comparesWithoutAcceptingDifferentValues(){String hash=OtpHasher.hash("a-long-test-secret-with-32-characters!","x@example.com","REGISTRATION","000042");assertTrue(OtpHasher.matches(hash,hash));assertFalse(OtpHasher.matches(hash,hash.substring(0,63)+"0"));}
}
