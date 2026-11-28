package com.shopsphere.payment.api;
import com.shopsphere.common.api.ApiError;import jakarta.servlet.http.HttpServletRequest;import org.springframework.http.*;import org.springframework.web.bind.MethodArgumentNotValidException;import org.springframework.web.bind.annotation.*;import java.time.Instant;import org.springframework.web.client.RestClientException;
@RestControllerAdvice public class ApiExceptionHandler {
 @ExceptionHandler(MethodArgumentNotValidException.class) ResponseEntity<ApiError> validation(MethodArgumentNotValidException e,HttpServletRequest r){String m=e.getBindingResult().getFieldErrors().stream().findFirst().map(x->x.getField()+": "+x.getDefaultMessage()).orElse("Validation failed");return ResponseEntity.badRequest().body(new ApiError(Instant.now(),400,"Validation Failed",m,r.getRequestURI()));}
 
 @ExceptionHandler(IllegalArgumentException.class) ResponseEntity<ApiError> bad(Exception e,HttpServletRequest r){return ResponseEntity.badRequest().body(new ApiError(Instant.now(),400,"Bad Request",e.getMessage(),r.getRequestURI()));}
 @ExceptionHandler(IllegalStateException.class) ResponseEntity<ApiError> state(Exception e,HttpServletRequest r){return ResponseEntity.status(409).body(new ApiError(Instant.now(),409,"Conflict",e.getMessage(),r.getRequestURI()));}
 @ExceptionHandler(RestClientException.class) ResponseEntity<ApiError> unavailable(Exception e,HttpServletRequest r){return ResponseEntity.status(503).body(new ApiError(Instant.now(),503,"Service Unavailable","Payment provider is temporarily unavailable",r.getRequestURI()));}
 @ExceptionHandler(Exception.class) ResponseEntity<ApiError> failed(Exception e,HttpServletRequest r){return ResponseEntity.status(500).body(new ApiError(Instant.now(),500,"Internal Server Error","The payment request could not be completed",r.getRequestURI()));}
}
