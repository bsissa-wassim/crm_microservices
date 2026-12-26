package com.crm_microservices.user;

import com.crm_microservices.user.config.AdminBootstrap;
import com.crm_microservices.user.model.User;
import com.crm_microservices.user.repository.UserRepository;
import com.crm_microservices.common.dtos.user.Role;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBootstrapTests {
    private final UserRepository repository = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);

    @Test
    void provisionsAnEncodedAdminWithoutAuthenticationOrMessaging() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            when(encoder.encode("Example123@")).thenReturn("encoded-password");
            new AdminBootstrap(repository, encoder, factory.getValidator(),
                    "initialadmin", "admin@example.com", "Example123@").run(null);
            var captor = ArgumentCaptor.forClass(User.class);
            verify(repository).save(captor.capture());
            assertEquals(Role.ADMIN, captor.getValue().getRole());
            assertEquals("encoded-password", captor.getValue().getPassword());
        }
    }

    @Test
    void doesNotRecreateOrResetAnExistingAdministrator() {
        when(repository.existsAdminIncludingDeleted()).thenReturn(true);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            new AdminBootstrap(repository, encoder, factory.getValidator(), "", "", "").run(null);
            verify(repository, never()).save(any());
            verifyNoInteractions(encoder);
        }
    }

    @Test
    void missingCredentialsFailWithoutWritingAnAccountOrExposingSecrets() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var bootstrap = new AdminBootstrap(repository, encoder, factory.getValidator(), "", "", "");
            assertThrows(IllegalStateException.class, () -> bootstrap.run(null));
            verify(repository, never()).save(any());
            verifyNoInteractions(encoder);
        }
    }

    @Test
    void existingUsernameIsNeverPromotedToAdministrator() {
        when(repository.existsByUsernameIncludingDeleted("initialadmin")).thenReturn(true);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var bootstrap = new AdminBootstrap(repository, encoder, factory.getValidator(),
                    "initialadmin", "admin@example.com", "Example123@");
            assertThrows(IllegalStateException.class, () -> bootstrap.run(null));
            verify(repository, never()).save(any());
            verifyNoInteractions(encoder);
        }
    }
}
