package com.ridenow.admin.config;

import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String bootstrapEmail;
    private final String bootstrapPassword;

    public AdminBootstrapRunner(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${application.admin.bootstrap-email:}") String bootstrapEmail,
            @Value("${application.admin.bootstrap-password:}") String bootstrapPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapEmail = bootstrapEmail;
        this.bootstrapPassword = bootstrapPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean emailMissing = bootstrapEmail == null || bootstrapEmail.isBlank();
        boolean passwordMissing = bootstrapPassword == null || bootstrapPassword.isBlank();

        if (emailMissing && passwordMissing) {
            return;
        }
        if (emailMissing || passwordMissing) {
            throw new IllegalStateException(
                    "Set both ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD"
            );
        }
        if (bootstrapPassword.length() < 12) {
            throw new IllegalStateException(
                    "ADMIN_BOOTSTRAP_PASSWORD must be at least 12 characters"
            );
        }

        String email = bootstrapEmail.trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmail(email).ifPresentOrElse(user -> {
            if (user.getUserRole() != UserRole.ADMIN) {
                throw new IllegalStateException(
                        "The configured admin email belongs to a non-admin account"
                );
            }
        }, () -> {
            User admin = new User();
            admin.setEmail(email);
            admin.setPasswordHash(passwordEncoder.encode(bootstrapPassword));
            admin.setUserRole(UserRole.ADMIN);
            admin.setAccountStatus(AccountStatus.ACTIVE);
            userRepository.save(admin);
        });
    }
}
