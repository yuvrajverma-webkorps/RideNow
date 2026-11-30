package com.ridenow.location.controller;

import com.ridenow.location.dto.DriverLocationResponse;
import com.ridenow.location.dto.DriverLocationUpdateRequest;
import com.ridenow.location.service.DriverLocationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/drivers/location")
public class DriverLocationController {

    private final DriverLocationService driverLocationService;

    public DriverLocationController(
            DriverLocationService driverLocationService) {
        this.driverLocationService = driverLocationService;
    }

    // Update the logged-in driver's location
    @PutMapping
    public ResponseEntity<DriverLocationResponse> updateLocation(
            @Valid @RequestBody DriverLocationUpdateRequest request,
            Authentication authentication) {

        UUID driverId = UUID.fromString(authentication.getName());

        DriverLocationResponse response =
                driverLocationService.updateLocation(driverId, request);

        return ResponseEntity.ok(response);
    }

    // Retrieve the logged-in driver's latest location
    @GetMapping
    public ResponseEntity<DriverLocationResponse> getLocation(
            Authentication authentication) {

        UUID driverId = UUID.fromString(authentication.getName());

        DriverLocationResponse response =
                driverLocationService.getLocation(driverId);

        return ResponseEntity.ok(response);
    }
}