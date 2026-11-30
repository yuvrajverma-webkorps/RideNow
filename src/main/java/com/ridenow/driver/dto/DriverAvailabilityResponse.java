package com.ridenow.driver.dto;

import com.ridenow.driver.enums.DriverAvailabilityStatus;

import java.util.UUID;

public class DriverAvailabilityResponse {

    private UUID driverId;
    private DriverAvailabilityStatus availabilityStatus;

    public DriverAvailabilityResponse(
            UUID driverId,
            DriverAvailabilityStatus availabilityStatus) {
        this.driverId = driverId;
        this.availabilityStatus = availabilityStatus;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public DriverAvailabilityStatus getAvailabilityStatus() {
        return availabilityStatus;
    }
}