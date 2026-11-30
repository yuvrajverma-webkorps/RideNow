package com.ridenow.location.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public class DriverLocationResponse {

    private UUID driverId;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private Instant updatedAt;

    public DriverLocationResponse() {
    }

    public DriverLocationResponse(
            UUID driverId,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant updatedAt) {

        this.driverId = driverId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.updatedAt = updatedAt;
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