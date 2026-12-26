package com.crm_microservices.user.controller;

import com.crm_microservices.user.security.JwtTokenProvider;
import com.crm_microservices.user.service.UserService;
import com.crm_microservices.common.dtos.user.JwtResponseDTO;
import com.crm_microservices.common.dtos.user.UserLoginDTO;
import com.crm_microservices.common.dtos.user.UserRegisterDTO;
import com.crm_microservices.common.security.jwt.dto.LoginRequest;
import com.crm_microservices.common.security.jwt.dto.TokenResponse;
import com.crm_microservices.common.security.jwt.dto.TokenValidationResponse;
import com.crm_microservices.common.security.service.AuthenticationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Authentication controller for the user-service.
 * This is the only auth controller in the system.
 * Other services should use Feign clients to communicate with this controller.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserService userService;
    private final AuthenticationService authenticationService;
    private final JwtTokenProvider jwtTokenProvider;

    /**
     * Simple test endpoint to verify routing is working
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, String>> test() {
        log.info("Test endpoint accessed in AuthController");
        Map<String, String> response = new HashMap<>();
        response.put("message", "Auth test endpoint is working");
        response.put("service", "user-service");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest loginRequest) {
        log.info("Login request received for: {}", loginRequest.getUsername());
        TokenResponse tokenResponse = authenticationService.authenticate(loginRequest);
        return ResponseEntity.ok(tokenResponse);
    }

    @PostMapping("/login-with-email")
    public ResponseEntity<JwtResponseDTO> loginWithEmail(@Valid @RequestBody UserLoginDTO loginDTO) {
        log.info("Login with email request received");
        JwtResponseDTO response = userService.login(loginDTO);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/register")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<JwtResponseDTO> register(@Valid @RequestBody UserRegisterDTO registerRequest) {
        log.info("Register request received");
        JwtResponseDTO response = userService.register(registerRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestHeader("Authorization") String token) {
        log.info("Logout request received");
        // Extract token from Authorization header
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        boolean result = userService.logout(token);
        if (result) {
            return ResponseEntity.ok().body("Logout successful");
        } else {
            return ResponseEntity.badRequest().body("Logout failed");
        }
    }

    /**
     * Token doğrulama endpointi.
     * Diğer servisler bu endpointi kullanarak bir token'ın geçerli olup olmadığını,
     * ve eğer geçerliyse token içindeki kullanıcı bilgilerini alabilirler.
     *
     * @param token Doğrulanacak JWT token
     * @return Token geçerliyse kullanıcı bilgilerini, geçerli değilse hata döner
     */
    @GetMapping("/validate")
    public ResponseEntity<TokenValidationResponse> validateToken(@RequestHeader("Authorization") String token) {
        log.info("Token validation request received");

        // Extract token from Authorization header
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        // Validate token
        boolean isValid = jwtTokenProvider.validateJwtToken(token);
        log.info("Token is valid: {}", isValid);

        if (!isValid) {
            return ResponseEntity.badRequest().body(
                    TokenValidationResponse.builder()
                            .valid(false)
                            .build());
        }

        // Extract user info
        String username = jwtTokenProvider.getUserNameFromJwtToken(token);
        UUID userId = jwtTokenProvider.getUserIdFromJwtToken(token);
        log.info("Extracted username: {}, userId: {}", username, userId);

        TokenValidationResponse response = TokenValidationResponse.builder()
                .valid(true)
                .username(username)
                .userId(userId)
                .build();

        return ResponseEntity.ok(response);
    }
}
