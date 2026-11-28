package com.shopsphere.payment.api;
import com.shopsphere.payment.api.PaymentDtos.*;import com.shopsphere.payment.service.PaymentService;import jakarta.validation.Valid;import org.springframework.beans.factory.annotation.Value;import org.springframework.http.MediaType;import org.springframework.web.bind.annotation.*;import java.util.Map;
@RestController public class PaymentController {
 private final PaymentService service;private final String mode;
 public PaymentController(PaymentService service,@Value("${app.payment.provider:mock}") String mode){this.service=service;this.mode=mode;}
 @PostMapping("/api/payments/verify") public Map<String,Object> verify(@Valid @RequestBody VerifyRequest r){return service.verify(r);}
 @PostMapping("/api/payments/mock/complete") public Map<String,Object> mock(@Valid @RequestBody MockCompleteRequest r){return service.completeMock(r);}
 @PostMapping(value="/api/webhooks/razorpay",consumes=MediaType.APPLICATION_JSON_VALUE) public Map<String,String> webhook(@RequestBody String body,@RequestHeader("X-Razorpay-Signature") String signature)throws Exception{service.webhook(body,signature);return Map.of("status","accepted");}
 @GetMapping("/api/payments/mode") public Map<String,String> mode(){return Map.of("provider",mode,"warning","Mock mode is a development simulation, not a real charge.");}
}
