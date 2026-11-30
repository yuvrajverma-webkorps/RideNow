package com.ridenow.notification.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public class RideLocationUpdateMessage {

    private final String type = "LOCATION";
    private final UUID rideId;
    private final UUID driverId;
    private final BigDecimal latitude;
    private final BigDecimal longitude;
    private final Instant updatedAt;

    public RideLocationUpdateMessage(
            UUID rideId,
            UUID driverId,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant updatedAt) {
        this.rideId = rideId;
        this.driverId = driverId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.updatedAt = updatedAt;
    }

    public String getType() {
        return type;
    }

    public UUID getRideId() {
        return rideId;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
