package com.ridenow.driver.dto;

import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;

import java.util.UUID;

public record DriverProfileResponse(
        UUID driverId,
        String fullName,
        String email,
        String phoneNumber,
        String licenseNumber,
        DriverVerificationStatus verificationStatus,
        DriverAvailabilityStatus availabilityStatus,
        DriverVehicleProfileResponse vehicle) {
}
