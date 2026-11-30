package com.ridenow.notification.dto;

import com.ridenow.ride.enums.RideStatus;

import java.time.Instant;
import java.util.UUID;

public class RideStatusUpdateMessage {

    private final String type = "STATUS";
    private final UUID rideId;
    private final RideStatus previousStatus;
    private final RideStatus newStatus;
    private final UUID changedBy;
    private final Instant changedAt;

    public RideStatusUpdateMessage(
            UUID rideId,
            RideStatus previousStatus,
            RideStatus newStatus,
            UUID changedBy,
            Instant changedAt) {
        this.rideId = rideId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
    }

    public String getType() {
        return type;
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
