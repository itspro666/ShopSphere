package com.shopsphere.user.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.user.service.WhatsAppPhoneVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WhatsAppWebhookControllerTest {

    @Test
    void rejectsOversizedPayloadBeforeSignatureParsingOrProcessing() {
        WhatsAppPhoneVerificationService verification = mock(WhatsAppPhoneVerificationService.class);
        WhatsAppWebhookController controller = new WhatsAppWebhookController(
                verification, new ObjectMapper(), "verify-token", "app-secret", "phone-id");

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.receive(new byte[256 * 1024 + 1], "sha256=" + "0".repeat(64)));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, failure.getStatusCode());
        verifyNoInteractions(verification);
    }

    @Test
    void rejectsEmptyPayload() {
        WhatsAppPhoneVerificationService verification = mock(WhatsAppPhoneVerificationService.class);
        WhatsAppWebhookController controller = new WhatsAppWebhookController(
                verification, new ObjectMapper(), "verify-token", "app-secret", "phone-id");

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.receive(new byte[0], "sha256=" + "0".repeat(64)));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, failure.getStatusCode());
        verifyNoInteractions(verification);
    }

    @Test
    void rejectsMalformedSignatureLength() {
        WhatsAppPhoneVerificationService verification = mock(WhatsAppPhoneVerificationService.class);
        WhatsAppWebhookController controller = new WhatsAppWebhookController(
                verification, new ObjectMapper(), "verify-token", "app-secret", "phone-id");

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.receive("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8), "sha256=abcd"));

        assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
        verifyNoInteractions(verification);
    }

    @Test
    void boundsWebhookVerificationChallengeReflection() {
        WhatsAppPhoneVerificationService verification = mock(WhatsAppPhoneVerificationService.class);
        WhatsAppWebhookController controller = new WhatsAppWebhookController(
                verification, new ObjectMapper(), "verify-token", "app-secret", "phone-id");

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.verifyWebhook("subscribe", "verify-token", "x".repeat(2049)));

        assertEquals(HttpStatus.FORBIDDEN, failure.getStatusCode());
        verifyNoInteractions(verification);
    }
    @Test
    void processesTextMessageOnlyAfterValidSignatureAndMatchingPhoneNumberId() throws Exception {
        WhatsAppPhoneVerificationService verification = mock(WhatsAppPhoneVerificationService.class);
        WhatsAppWebhookController controller = new WhatsAppWebhookController(
                verification, new ObjectMapper(), "verify-token", "app-secret", "phone-id");
        byte[] body = """
                {"entry":[{"changes":[{"value":{
                  "metadata":{"phone_number_id":"phone-id"},
                  "messages":[{"type":"text","from":"919876543210","text":{"body":"VERIFY 123456"}}]
                }}]}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8);

        assertEquals(org.springframework.http.HttpStatus.OK,
                controller.receive(body, signature(body, "app-secret")).getStatusCode());

        verify(verification).acceptIncomingMessage("919876543210", "VERIFY 123456");
    }

    @Test
    void ignoresMessagesForAnotherConfiguredPhoneNumberEvenWithValidSignature() throws Exception {
        WhatsAppPhoneVerificationService verification = mock(WhatsAppPhoneVerificationService.class);
        WhatsAppWebhookController controller = new WhatsAppWebhookController(
                verification, new ObjectMapper(), "verify-token", "app-secret", "phone-id");
        byte[] body = """
                {"entry":[{"changes":[{"value":{
                  "metadata":{"phone_number_id":"different-phone"},
                  "messages":[{"type":"text","from":"919876543210","text":{"body":"VERIFY 123456"}}]
                }}]}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8);

        assertEquals(org.springframework.http.HttpStatus.OK,
                controller.receive(body, signature(body, "app-secret")).getStatusCode());

        verifyNoInteractions(verification);
    }

    private static String signature(byte[] body, String secret) throws Exception {
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(
                secret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + java.util.HexFormat.of().formatHex(mac.doFinal(body));
    }

}
