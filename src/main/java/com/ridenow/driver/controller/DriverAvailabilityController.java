package com.ridenow.driver.controller;

import com.ridenow.driver.dto.DriverAvailabilityResponse;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.service.DriverAvailabilityService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/drivers")
public class DriverAvailabilityController {

    private final DriverAvailabilityService driverAvailabilityService;

    public DriverAvailabilityController(
            DriverAvailabilityService driverAvailabilityService) {
        this.driverAvailabilityService = driverAvailabilityService;
    }

    @PatchMapping("/availability")
    public DriverAvailabilityResponse updateAvailability(
            @RequestBody Map<String, String> request,
            Authentication authentication) {

        String status = request.get("status");

        DriverAvailabilityStatus newStatus =
                DriverAvailabilityStatus.valueOf(status.toUpperCase());

        String userId = authentication.getName();

        return driverAvailabilityService.updateAvailability(
                java.util.UUID.fromString(userId),
                newStatus
        );
    }
}
