
package com.ridenow.fare.dto;

import java.math.BigDecimal;

public class FareCalculationResponse {

    private BigDecimal distanceInKm;
    private BigDecimal durationInMinutes;
    private String vehicleCategory;
    private BigDecimal estimatedFare;

    public FareCalculationResponse(
            BigDecimal distanceInKm,
            BigDecimal durationInMinutes,
            String vehicleCategory,
            BigDecimal estimatedFare) {

        this.distanceInKm = distanceInKm;
        this.durationInMinutes = durationInMinutes;
        this.vehicleCategory = vehicleCategory;
        this.estimatedFare = estimatedFare;
    }

    public BigDecimal getDistanceInKm() {
        return distanceInKm;
    }

    public BigDecimal getDurationInMinutes() {
        return durationInMinutes;
    }

    public String getVehicleCategory() {
        return vehicleCategory;
    }

    public BigDecimal getEstimatedFare() {
        return estimatedFare;
    }
}
