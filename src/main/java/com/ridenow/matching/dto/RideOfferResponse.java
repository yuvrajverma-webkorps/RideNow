package com.ridenow.matching.dto;

import com.ridenow.matching.enums.RideOfferStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public class RideOfferResponse {

    private UUID offerId;
    private UUID rideId;
    private UUID driverId;
    private RideOfferStatus status;
    private LocalDateTime expiresAt;

    public RideOfferResponse(
            UUID offerId,
            UUID rideId,
            UUID driverId,
            RideOfferStatus status,
            LocalDateTime expiresAt) {

        this.offerId = offerId;
        this.rideId = rideId;
        this.driverId = driverId;
        this.status = status;
        this.expiresAt = expiresAt;
    }

    public UUID getOfferId() {
        return offerId;
    }

    public UUID getRideId() {
        return rideId;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public RideOfferStatus getStatus() {
        return status;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }
}