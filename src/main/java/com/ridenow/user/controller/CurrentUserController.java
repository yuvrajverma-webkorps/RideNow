
package com.ridenow.user.controller;

import com.ridenow.user.entity.User;
import com.ridenow.user.repository.UserRepository;
import com.ridenow.user.dto.PassengerProfileUpdateRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class CurrentUserController {

    private final UserRepository userRepository;

    public CurrentUserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/me")
    public Map<String, Object> getCurrentUser(Authentication authentication) {

        UUID userId = UUID.fromString(authentication.getName());

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"
                ));

        return Map.of(
                "id", user.getId(),
                "email", user.getEmail(),
                "role", user.getUserRole(),
                "accountStatus", user.getAccountStatus(),
                "fullName", user.getFullName() == null ? "" : user.getFullName(),
                "phoneNumber", user.getPhoneNumber() == null ? "" : user.getPhoneNumber()
        );
    }

    @PatchMapping("/me")
    public Map<String, Object> updateCurrentUser(
            Authentication authentication,
            @Valid @RequestBody PassengerProfileUpdateRequest request) {
        UUID userId = UUID.fromString(authentication.getName());
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (userRepository.existsByPhoneNumberAndIdNot(request.getPhoneNumber().trim(), userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phone number is already registered");
        }
        user.setFullName(request.getFullName().trim());
        user.setPhoneNumber(request.getPhoneNumber().trim());
        userRepository.save(user);
        return Map.of("id", user.getId(), "email", user.getEmail(), "role", user.getUserRole(),
                "accountStatus", user.getAccountStatus(), "fullName", user.getFullName(),
                "phoneNumber", user.getPhoneNumber());
    }
}
