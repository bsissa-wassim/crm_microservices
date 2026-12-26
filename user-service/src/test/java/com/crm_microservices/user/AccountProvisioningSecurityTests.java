package com.crm_microservices.user;

import com.crm_microservices.user.controller.AuthController;
import com.crm_microservices.user.exception.GlobalExceptionHandler;
import com.crm_microservices.user.security.JwtTokenProvider;
import com.crm_microservices.user.service.UserService;
import com.crm_microservices.common.dtos.user.JwtResponseDTO;
import com.crm_microservices.common.dtos.user.Role;
import com.crm_microservices.common.dtos.user.UserRegisterDTO;
import com.crm_microservices.common.security.service.AuthenticationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;

class AccountProvisioningSecurityTests {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousCannotCreateAccounts() {
        try (var context = new AnnotationConfigApplicationContext(TestConfig.class)) {
            assertThrows(AuthenticationCredentialsNotFoundException.class,
                    () -> context.getBean(AuthController.class).register(request()));
            verifyNoInteractions(context.getBean(UserService.class));
        }
    }

    @Test
    void httpReportsUnauthorizedForAnonymousAndForbiddenForRepresentative() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(TestConfig.class)) {
            var mvc = MockMvcBuilders.standaloneSetup(context.getBean(AuthController.class))
                    .setControllerAdvice(new GlobalExceptionHandler()).build();
            String body = """
                    {"username":"newuser","email":"new@example.com","password":"Example123@","role":"ADMIN"}
                    """;
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized());
            authenticate("ROLE_CUSTOMER_REPRESENTATIVE");
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(context.getBean(UserService.class));
        }
    }

    @Test
    void representativeCannotCreateAccountsEvenWhenRequestingAdminRole() {
        authenticate("ROLE_CUSTOMER_REPRESENTATIVE");
        try (var context = new AnnotationConfigApplicationContext(TestConfig.class)) {
            assertThrows(AccessDeniedException.class,
                    () -> context.getBean(AuthController.class).register(request()));
            verifyNoInteractions(context.getBean(UserService.class));
        }
    }

    @Test
    void administratorCanCreateAnAccountWithoutChangingAuthentication() {
        authenticate("ROLE_ADMIN");
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        try (var context = new AnnotationConfigApplicationContext(TestConfig.class)) {
            var request = request();
            when(context.getBean(UserService.class).register(request))
                    .thenReturn(JwtResponseDTO.builder().build());
            var response = context.getBean(AuthController.class).register(request);
            assertEquals(201, response.getStatusCode().value());
            assertSame(authentication, SecurityContextHolder.getContext().getAuthentication());
            verify(context.getBean(UserService.class)).register(request);
        }
    }

    private UserRegisterDTO request() {
        return new UserRegisterDTO("newuser", "new@example.com", "Example123@", Role.ADMIN);
    }

    private void authenticate(String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "operator", null, AuthorityUtils.createAuthorityList(role)));
    }

    @Configuration
    @EnableMethodSecurity
    static class TestConfig {
        @Bean
        UserService userService() { return mock(UserService.class); }

        @Bean
        AuthController authController(UserService service) {
            return new AuthController(service, mock(AuthenticationService.class), mock(JwtTokenProvider.class));
        }
    }
}
