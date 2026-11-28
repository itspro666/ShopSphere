package com.shopsphere.product.api;
import com.shopsphere.product.service.AiAssistantService;import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.web.bind.annotation.*;import java.util.Map;
@RestController @RequestMapping("/api/ai") public class AiController {
 private final AiAssistantService service;public AiController(AiAssistantService service){this.service=service;}
 public record AskRequest(@NotBlank @Size(max=1000) String question){}
 @PostMapping("/ask") public Map<String,Object> ask(@Valid @RequestBody AskRequest r){return service.ask(r.question());}
 @GetMapping("/health") public Map<String,String> health(){return Map.of("status","UP");}
}
