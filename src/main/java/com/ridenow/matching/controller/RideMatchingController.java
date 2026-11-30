package com.ridenow.matching.controller;

import com.ridenow.matching.dto.RideOfferResponse;
import com.ridenow.ride.dto.RideResponseDTO;
import com.ridenow.matching.service.RideMatchingService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/matching")
public class RideMatchingController {

    private final RideMatchingService rideMatchingService;

    public RideMatchingController(RideMatchingService rideMatchingService) {
        this.rideMatchingService = rideMatchingService;
    }

    // Passenger starts driver matching for a ride.
    @PostMapping("/rides/{rideId}/offers")
    public ResponseEntity<RideOfferResponse> findDriver(
            @PathVariable UUID rideId,
            Authentication authentication) {

        UUID passengerId = UUID.fromString(authentication.getName());

        RideOfferResponse response =
                rideMatchingService.findAndOfferDriver(passengerId, rideId);

        if (response == null) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Driver accepts an offer.
    @PostMapping("/offers/{offerId}/accept")
    public ResponseEntity<RideOfferResponse> acceptOffer(
            @PathVariable UUID offerId,
            Authentication authentication) {

        UUID userId = UUID.fromString(authentication.getName());

        RideOfferResponse response =
                rideMatchingService.acceptOffer(userId, offerId);

        return ResponseEntity.ok(response);
    }

    // Driver rejects an offer.
    @PostMapping("/offers/{offerId}/reject")
    public ResponseEntity<RideOfferResponse> rejectOffer(
            @PathVariable UUID offerId,
            Authentication authentication) {

        UUID userId = UUID.fromString(authentication.getName());

        RideOfferResponse response =
                rideMatchingService.rejectOffer(userId, offerId);

        return ResponseEntity.ok(response);
    }

    // Driver checks their pending offers.
    @GetMapping("/offers/pending")
    public ResponseEntity<java.util.List<RideOfferResponse>> getPendingOffers(
            Authentication authentication) {

        UUID userId = UUID.fromString(authentication.getName());

        return ResponseEntity.ok(
                rideMatchingService.getPendingOffers(userId)
        );
    }

    @GetMapping("/offers/{offerId}/ride")
    public ResponseEntity<RideResponseDTO> getPendingOfferRide(
            @PathVariable UUID offerId,
            Authentication authentication) {
        UUID userId = UUID.fromString(authentication.getName());
        return ResponseEntity.ok(rideMatchingService.getPendingOfferRide(userId, offerId));
    }
}
