package com.ridenow.ride.controller;

import com.ridenow.ride.dto.RideRequestDTO;
import com.ridenow.ride.dto.RideResponseDTO;
import com.ridenow.ride.service.RideService;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rides")
public class RideController {

    private final RideService rideService;

    public RideController(RideService rideService) {
        this.rideService = rideService;
    }

    // Request a new ride
    @PostMapping
    public ResponseEntity<RideResponseDTO> requestRide(
            @Valid @RequestBody RideRequestDTO request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {

        UUID passengerId = UUID.fromString(authentication.getName());

        RideResponseDTO response =
                rideService.requestRide(passengerId, request, idempotencyKey);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Get a single ride
    @GetMapping("/{rideId}")
    public ResponseEntity<RideResponseDTO> getRideById(
            @PathVariable UUID rideId,
            Authentication authentication) {

        UUID passengerId = UUID.fromString(authentication.getName());

        RideResponseDTO response =
                rideService.getRideById(passengerId, rideId);

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{rideId}")
    public ResponseEntity<RideResponseDTO> updateUnmatchedRide(
            @PathVariable UUID rideId,
            @Valid @RequestBody RideRequestDTO request,
            Authentication authentication) {
        UUID passengerId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(rideService.updateUnmatchedRide(passengerId, rideId, request));
    }

    @DeleteMapping("/{rideId}/history")
    public ResponseEntity<Void> hideRideFromHistory(
            @PathVariable UUID rideId,
            Authentication authentication) {
        UUID passengerId = UUID.fromString(authentication.getName());
        rideService.hideCompletedRide(passengerId, rideId);
        return ResponseEntity.noContent().build();
    }

    // Get passenger ride history with pagination
    @GetMapping
    public ResponseEntity<Page<RideResponseDTO>> getPassengerRides(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {

        UUID passengerId = UUID.fromString(authentication.getName());

        Page<RideResponseDTO> rides =
                rideService.getPassengerRides(passengerId, page, size);

        return ResponseEntity.ok(rides);
    }
}
