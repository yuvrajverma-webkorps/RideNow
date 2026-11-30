package com.ridenow.location.controller;

import com.ridenow.location.dto.PassengerLocationResponse;
import com.ridenow.location.dto.PassengerLocationUpdateRequest;
import com.ridenow.location.service.PassengerLocationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
public class PassengerLocationController {

    private final PassengerLocationService passengerLocationService;

    public PassengerLocationController(PassengerLocationService passengerLocationService) {
        this.passengerLocationService = passengerLocationService;
    }

    @PutMapping("/api/v1/rides/{rideId}/passenger-location")
    public ResponseEntity<PassengerLocationResponse> updatePassengerLocation(
            @PathVariable UUID rideId,
            @Valid @RequestBody PassengerLocationUpdateRequest request,
            Authentication authentication) {
        UUID passengerUserId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(passengerLocationService.updateLocation(
                passengerUserId, rideId, request));
    }

    @DeleteMapping("/api/v1/rides/{rideId}/passenger-location")
    public ResponseEntity<Void> stopPassengerLocation(
            @PathVariable UUID rideId,
            Authentication authentication) {
        UUID passengerUserId = UUID.fromString(authentication.getName());
        passengerLocationService.stopSharing(passengerUserId, rideId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/drivers/rides/{rideId}/passenger-location")
    public ResponseEntity<PassengerLocationResponse> getPassengerLocationForDriver(
            @PathVariable UUID rideId,
            Authentication authentication) {
        UUID driverUserId = UUID.fromString(authentication.getName());
        PassengerLocationResponse response = passengerLocationService
                .getForAssignedDriver(driverUserId, rideId);
        return response == null ? ResponseEntity.noContent().build()
                : ResponseEntity.ok(response);
    }
}
