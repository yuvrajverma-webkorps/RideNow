
package com.ridenow.ride.dto;

import com.ridenow.ride.enums.RideStatus;

import java.time.Instant;
import java.util.UUID;

public class RideStatusHistoryResponse {

    private UUID rideId;
    private RideStatus previousStatus;
    private RideStatus newStatus;
    private UUID changedBy;
    private Instant changedAt;

    public RideStatusHistoryResponse(
            UUID rideId,
            RideStatus previousStatus,
            RideStatus newStatus,
            UUID changedBy,
            Instant changedAt
    ) {
        this.rideId = rideId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    public UUID getRideId() {
        return rideId;
    }

    public RideStatus getPreviousStatus() {
        return previousStatus;
    }

    public RideStatus getNewStatus() {
        return newStatus;
    }

    public UUID getChangedBy() {
        return changedBy;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
