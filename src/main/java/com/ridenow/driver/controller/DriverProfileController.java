package com.ridenow.driver.controller;

import com.ridenow.driver.dto.DriverProfileResponse;
import com.ridenow.driver.service.DriverProfileService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/drivers")
public class DriverProfileController {

    private final DriverProfileService driverProfileService;

    public DriverProfileController(DriverProfileService driverProfileService) {
        this.driverProfileService = driverProfileService;
    }

    @GetMapping("/me")
    public DriverProfileResponse getCurrentProfile(Authentication authentication) {
        UUID userId = UUID.fromString(authentication.getName());
        return driverProfileService.getCurrentProfile(userId);
    }
}
