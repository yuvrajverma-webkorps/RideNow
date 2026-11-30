
package com.ridenow.fare.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class FareCalculationRequest {

    @NotNull(message = "Distance is required")
    @DecimalMin(value = "0.0", inclusive = false,
            message = "Distance must be greater than zero")
    private BigDecimal distanceInKm;

    @NotNull(message = "Duration is required")
    @DecimalMin(value = "0.0", inclusive = false,
            message = "Duration must be greater than zero")
    private BigDecimal durationInMinutes;

    @NotBlank(message = "Vehicle category is required")
    private String vehicleCategory;

    public BigDecimal getDistanceInKm() {
        return distanceInKm;
    }

    public void setDistanceInKm(BigDecimal distanceInKm) {
        this.distanceInKm = distanceInKm;
    }

    public BigDecimal getDurationInMinutes() {
        return durationInMinutes;
    }

    public void setDurationInMinutes(BigDecimal durationInMinutes) {
        this.durationInMinutes = durationInMinutes;
    }

    public String getVehicleCategory() {
        return vehicleCategory;
    }

    public void setVehicleCategory(String vehicleCategory) {
        this.vehicleCategory = vehicleCategory;
    }
}
