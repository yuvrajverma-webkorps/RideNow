package com.ridenow.driver.controller;

import com.ridenow.ride.dto.RideResponseDTO;
import com.ridenow.ride.service.RideService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/drivers/rides")
public class DriverRideController {
    private final RideService rideService;

    public DriverRideController(RideService rideService) {
        this.rideService = rideService;
    }

    @GetMapping("/active")
    public ResponseEntity<RideResponseDTO> getActiveRide(Authentication authentication) {
        RideResponseDTO ride = rideService.getActiveDriverRide(userId(authentication));
        return ride == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(ride);
    }

    @GetMapping("/{rideId}")
    public ResponseEntity<RideResponseDTO> getAssignedRide(
            Authentication authentication,
            @PathVariable UUID rideId) {
        return ResponseEntity.ok(rideService.getAssignedRide(userId(authentication), rideId));
    }

    private UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
