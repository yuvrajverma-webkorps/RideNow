package com.ridenow.driver.dto;

import com.ridenow.driver.enums.DriverVerificationStatus;

import java.util.UUID;

public class DriverRegistrationResponse {

    private UUID userId;
    private UUID driverId;
    private UUID vehicleId;
    private String email;
    private String fullName;
    private DriverVerificationStatus verificationStatus;

    public DriverRegistrationResponse(
            UUID userId,
            UUID driverId,
            UUID vehicleId,
            String email,
            String fullName,
            DriverVerificationStatus verificationStatus) {

        this.userId = userId;
        this.driverId = driverId;
        this.vehicleId = vehicleId;
        this.email = email;
        this.fullName = fullName;
        this.verificationStatus = verificationStatus;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public DriverVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }
}
