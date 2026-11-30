package com.ridenow.location.controller;

import com.ridenow.location.dto.DriverLocationResponse;
import com.ridenow.location.service.DriverLocationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rides")
public class RideLocationController {

    private final DriverLocationService driverLocationService;

    public RideLocationController(DriverLocationService driverLocationService) {
        this.driverLocationService = driverLocationService;
    }

    @GetMapping("/{rideId}/driver-location")
    public ResponseEntity<DriverLocationResponse> getDriverLocation(
            @PathVariable UUID rideId,
            Authentication authentication) {
        UUID passengerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(
                driverLocationService.getActiveRideDriverLocation(passengerId, rideId)
        );
    }
}
