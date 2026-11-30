package com.ridenow.driver.controller;

import com.ridenow.driver.dto.DriverRegistrationRequest;
import com.ridenow.driver.dto.DriverRegistrationResponse;
import com.ridenow.driver.service.DriverRegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/drivers")
public class DriverRegistrationController {

    private final DriverRegistrationService driverRegistrationService;

    public DriverRegistrationController(
            DriverRegistrationService driverRegistrationService) {
        this.driverRegistrationService = driverRegistrationService;
    }

    @PostMapping("/register")
    public ResponseEntity<DriverRegistrationResponse> registerDriver(
            @Valid @RequestBody DriverRegistrationRequest request) {

        DriverRegistrationResponse response =
                driverRegistrationService.registerDriver(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
