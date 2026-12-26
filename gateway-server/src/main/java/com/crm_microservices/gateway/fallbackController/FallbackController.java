package com.crm_microservices.gateway.fallbackController;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @GetMapping("/auth-service")
    public ResponseEntity<String> authServiceFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Authentication Service is currently unavailable. Please try again later.");
    }

    @GetMapping("/user-service")
    public ResponseEntity<String> userServiceFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("User Service is currently unavailable. Please try again later.");
    }

    @GetMapping("/customer-service")
    public ResponseEntity<String> customerServiceFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Customer Service is currently unavailable. Please try again later.");
    }

    @GetMapping("/contracts")
    public ResponseEntity<String> contractServiceFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Contract Service is currently unavailable. Please try again later.");
    }

    @GetMapping("/plans")
    public ResponseEntity<String> planServiceFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Plan Service is currently unavailable. Please try again later.");
    }

    @GetMapping("/billings")
    public ResponseEntity<String> billingServiceFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Billing Service is currently unavailable. Please try again later.");
    }



    @GetMapping("/notifications")
    public ResponseEntity<String> notificationServiceFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("Notification Service is currently unavailable. Please try again later.");
    }
}
