
package com.ridenow.ride.controller;

import com.ridenow.ride.dto.RideStatusHistoryResponse;
import com.ridenow.ride.service.RideLifecycleService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class RideLifecycleController {

    private final RideLifecycleService rideLifecycleService;

    public RideLifecycleController(
            RideLifecycleService rideLifecycleService
    ) {
        this.rideLifecycleService = rideLifecycleService;
    }

    @PatchMapping("/drivers/rides/{rideId}/arriving")
    public ResponseEntity<Void> markArriving(
            Authentication authentication,
            @PathVariable UUID rideId
    ) {

        rideLifecycleService.markArriving(userId(authentication), rideId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/drivers/rides/{rideId}/start")
    public ResponseEntity<Void> startRide(
            Authentication authentication,
            @PathVariable UUID rideId
    ) {

        rideLifecycleService.startRide(userId(authentication), rideId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/drivers/rides/{rideId}/complete")
    public ResponseEntity<Void> completeRide(
            Authentication authentication,
            @PathVariable UUID rideId
    ) {

        rideLifecycleService.completeRide(userId(authentication), rideId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/drivers/rides/{rideId}/cancel")
    public ResponseEntity<Void> cancelByDriver(
            Authentication authentication,
            @PathVariable UUID rideId
    ) {

        rideLifecycleService.cancelByDriver(userId(authentication), rideId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/rides/{rideId}/cancel")
    public ResponseEntity<Void> cancelByPassenger(
            Authentication authentication,
            @PathVariable UUID rideId
    ) {

        rideLifecycleService.cancelByPassenger(userId(authentication), rideId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/rides/{rideId}/history")
    public ResponseEntity<List<RideStatusHistoryResponse>> getRideHistory(
            Authentication authentication,
            @PathVariable UUID rideId
    ) {

        return ResponseEntity.ok(
                rideLifecycleService.getRideHistory(userId(authentication), rideId)
        );
    }

    private UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
