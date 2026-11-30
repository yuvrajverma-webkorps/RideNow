package com.ridenow.admin.config;

import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminBootstrapRunnerTest {
    @Test
    void leavesAdminCreationDisabledWhenBothCredentialsAreBlank() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        new AdminBootstrapRunner(users, encoder, " ", "").run(new DefaultApplicationArguments(new String[0]));
        verifyNoInteractions(users, encoder);
    }

    @Test
    void requiresBothCredentialsAndMinimumPasswordLength() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        assertThrows(IllegalStateException.class,
                () -> new AdminBootstrapRunner(users, encoder, "admin@x.com", "").run(new DefaultApplicationArguments(
                        new String[0])));
        assertThrows(IllegalStateException.class,
                () -> new AdminBootstrapRunner(users,
                        encoder,
                        "admin@x.com",
                        "short").run(new DefaultApplicationArguments(new String[0])));
    }

    @Test
    void createsNormalizedActiveAdminAndDoesNotReplaceExistingAdmin() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.empty());
        when(encoder.encode("long-enough-password")).thenReturn("hash");
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User user = inv.getArgument(0);
            user.generateId();
            return user;
        });
        new AdminBootstrapRunner(users,
                encoder,
                " Admin@Example.com ",
                "long-enough-password").run(new DefaultApplicationArguments(new String[0]));
        verify(users).save(argThat(user -> user.getEmail().equals("admin@example.com") && user.getUserRole() == UserRole.ADMIN && user.getAccountStatus() == AccountStatus.ACTIVE && user.getPasswordHash().equals(
                "hash")));
        User existing = new User();
        existing.setUserRole(UserRole.ADMIN);
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.of(existing));
        new AdminBootstrapRunner(users,
                encoder,
                "admin@example.com",
                "long-enough-password").run(new DefaultApplicationArguments(new String[0]));
        verify(users, times(1)).save(any());
    }

    @Test
    void refusesToPromoteConfiguredEmailThatBelongsToNonAdmin() {
        User existing = new User();
        existing.setUserRole(UserRole.PASSENGER);
        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.of(existing));
        assertThrows(IllegalStateException.class,
                () -> new AdminBootstrapRunner(users,
                        mock(PasswordEncoder.class),
                        "admin@example.com",
                        "long-enough-password").run(new DefaultApplicationArguments(new String[0])));
    }
}
