package com.ridenow.user.controller;

import com.ridenow.user.dto.PassengerRegistrationRequest;
import com.ridenow.user.dto.PassengerRegistrationResponse;
import com.ridenow.user.entity.User;
import com.ridenow.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/passengers")
public class PassengerController {

    private final UserService userService;

    public PassengerController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public ResponseEntity<PassengerRegistrationResponse> register(
            @Valid @RequestBody PassengerRegistrationRequest request) {

        User user = userService.registerPassenger(request);

        PassengerRegistrationResponse response =
                new PassengerRegistrationResponse(
                        user.getId(),
                        user.getEmail(),
                        user.getUserRole()
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}
