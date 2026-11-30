package com.ridenow.user.service;

import com.ridenow.security.JwtService;
import com.ridenow.user.dto.LoginRequest;
import com.ridenow.user.dto.PassengerRegistrationRequest;
import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock
    UserRepository users;
    @Mock
    PasswordEncoder passwords;
    @Mock
    JwtService jwt;
    @InjectMocks
    UserService service;
    private UUID userId;

    @BeforeEach
    void setup() {
        userId = UUID.randomUUID();
    }

    @Test
    void registersPassengerWithEncodedPasswordAndActiveRole() {
        PassengerRegistrationRequest request = new PassengerRegistrationRequest();
        request.setEmail("rider@example.com");
        request.setPassword("password123");
        when(users.existsByEmail("rider@example.com")).thenReturn(false);
        when(passwords.encode("password123")).thenReturn("encoded");
        when(users.save(any(User.class))).thenAnswer(invocation -> {
            User value = invocation.getArgument(0);
            value.generateId();
            return value;
        });

        User result = service.registerPassenger(request);

        assertEquals("rider@example.com", result.getEmail());
        assertEquals("encoded", result.getPasswordHash());
        assertEquals(UserRole.PASSENGER, result.getUserRole());
        assertEquals(AccountStatus.ACTIVE, result.getAccountStatus());
        verify(users).save(any(User.class));
    }

    @Test
    void rejectsDuplicatePassengerEmailBeforeEncodingOrSaving() {
        PassengerRegistrationRequest request = new PassengerRegistrationRequest();
        request.setEmail("rider@example.com");
        request.setPassword("password123");
        when(users.existsByEmail(request.getEmail())).thenReturn(true);
        assertEquals("Email already registered", assertThrows(IllegalArgumentException.class,
                () -> service.registerPassenger(request)).getMessage());
        verify(users, never()).save(any());
        verifyNoInteractions(passwords);
    }

    @Test
    void loginIssuesBearerTokenForActiveUser() {
        User user = user("rider@example.com", UserRole.PASSENGER, AccountStatus.ACTIVE, "hash");
        LoginRequest request = new LoginRequest();
        request.setEmail(user.getEmail());
        request.setPassword("secret");
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwords.matches("secret", "hash")).thenReturn(true);
        when(jwt.generateToken(user.getId(), user.getEmail(), "PASSENGER")).thenReturn("token");

        var response = service.login(request);

        assertEquals("token", response.getAccessToken());
        assertEquals("Bearer", response.getTokenType());
        assertEquals(86_400_000, response.getExpiresIn());
    }

    @Test
    void loginRejectsUnknownEmailAndWrongPasswordWithoutRevealingWhichFailed() {
        LoginRequest request = new LoginRequest();
        request.setEmail("none@example.com");
        request.setPassword("bad");
        when(users.findByEmail(request.getEmail())).thenReturn(Optional.empty());
        ResponseStatusException missing = assertThrows(ResponseStatusException.class, () -> service.login(request));
        assertEquals(HttpStatus.UNAUTHORIZED, missing.getStatusCode());
        User user = user(request.getEmail(), UserRole.PASSENGER, AccountStatus.ACTIVE, "hash");
        when(users.findByEmail(request.getEmail())).thenReturn(Optional.of(user));
        when(passwords.matches("bad", "hash")).thenReturn(false);
        ResponseStatusException wrong = assertThrows(ResponseStatusException.class, () -> service.login(request));
        assertEquals(HttpStatus.UNAUTHORIZED, wrong.getStatusCode());
        assertEquals(missing.getReason(), wrong.getReason());
    }

    @Test
    void loginBlocksNonActiveAccountAfterPasswordCheck() {
        User user = user("rider@example.com", UserRole.PASSENGER, AccountStatus.BLOCKED, "hash");
        LoginRequest request = new LoginRequest();
        request.setEmail(user.getEmail());
        request.setPassword("secret");
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwords.matches("secret", "hash")).thenReturn(true);
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.login(request));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(jwt);
    }

    @Test
    void delegatesLookupAndEmailExistence() {
        when(users.findByEmail("a@b.com")).thenReturn(Optional.empty());
        when(users.existsByEmail("a@b.com")).thenReturn(true);
        assertTrue(service.findByEmail("a@b.com").isEmpty());
        assertTrue(service.emailExists("a@b.com"));
    }

    private User user(String email, UserRole role, AccountStatus status, String hash) {
        User user = new User();
        user.generateId();
        user.setEmail(email);
        user.setUserRole(role);
        user.setAccountStatus(status);
        user.setPasswordHash(hash);
        return user;
    }
}
