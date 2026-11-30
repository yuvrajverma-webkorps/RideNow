package com.ridenow.matching.dto;

import java.math.BigDecimal;
import java.util.UUID;

public class NearbyDriverResponse {

    private UUID driverId;
    private BigDecimal distanceInKm;

    public NearbyDriverResponse(UUID driverId, BigDecimal distanceInKm) {
        this.driverId = driverId;
        this.distanceInKm = distanceInKm;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public BigDecimal getDistanceInKm() {
        return distanceInKm;
    }
}