package com.shopsphere.payment.api;

import com.shopsphere.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentControllerWebhookBoundsTest {

    @Test
    void rejectsEmptyWebhookBody() {
        PaymentService service = mock(PaymentService.class);
        PaymentController controller = new PaymentController(service, "razorpay");

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.webhook("", "0".repeat(64), "evt-1"));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, failure.getStatusCode());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsOversizedWebhookBody() {
        PaymentService service = mock(PaymentService.class);
        PaymentController controller = new PaymentController(service, "razorpay");

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.webhook("x".repeat(256 * 1024 + 1), "0".repeat(64), "evt-1"));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, failure.getStatusCode());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMalformedSignatureBeforeServiceInvocation() {
        PaymentService service = mock(PaymentService.class);
        PaymentController controller = new PaymentController(service, "razorpay");

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> controller.webhook("{}", "not-a-signature", "evt-1"));

        assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
        verifyNoInteractions(service);
    }

    @Test
    void forwardsBoundedBodyAndWellFormedSignatureToPaymentService() throws Exception {
        PaymentService service = mock(PaymentService.class);
        PaymentController controller = new PaymentController(service, "razorpay");
        String signature = "a".repeat(64);

        var response = controller.webhook("{}", signature, "evt-1");

        assertEquals("accepted", response.get("status"));
        verify(service).webhook("{}", signature, "evt-1");
    }
}
