package com.crm_microservices.user.config;

import com.crm_microservices.user.model.User;
import com.crm_microservices.user.repository.UserRepository;
import com.crm_microservices.common.dtos.user.Role;
import com.crm_microservices.common.dtos.user.UserRegisterDTO;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Explicit, one-time provisioning; credentials must come from deployment secrets. */
@Component
@ConditionalOnProperty(name = "crm.bootstrap.admin.enabled", havingValue = "true")
public class AdminBootstrap implements ApplicationRunner {
    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private final String username;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository repository, PasswordEncoder passwordEncoder, Validator validator,
            @Value("${crm.bootstrap.admin.username:}") String username,
            @Value("${crm.bootstrap.admin.email:}") String email,
            @Value("${crm.bootstrap.admin.password:}") String password) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.username = username;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Include deleted administrators: restarting must never recreate a removed admin.
        if (repository.existsAdminIncludingDeleted()) {
            return;
        }
        UserRegisterDTO credentials = new UserRegisterDTO(username, email, password, Role.ADMIN);
        if (!validator.validate(credentials).isEmpty()) {
            throw new IllegalStateException("Invalid bootstrap administrator credentials; check deployment secrets");
        }
        if (repository.existsByUsernameIncludingDeleted(username) || repository.existsByEmail(email)) {
            throw new IllegalStateException("Bootstrap administrator conflicts with an existing account");
        }
        repository.save(User.builder()
                .username(username)
                .email(email)
                .password(passwordEncoder.encode(password))
                .role(Role.ADMIN)
                .build());
    }
}
