package com.ridenow.driver.dto;

import com.ridenow.vehicle.enums.VehicleCategory;

public record DriverVehicleProfileResponse(
        String make,
        String model,
        String color,
        String licensePlate,
        VehicleCategory vehicleCategory) {
}
