package com.ridenow.admin.dto;

import com.ridenow.driver.enums.DriverVerificationStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public class DriverVerificationResponse {

    private final UUID driverId;
    private final UUID userId;
    private final String fullName;
    private final String email;
    private final String phoneNumber;
    private final String licenseNumber;
    private final DriverVerificationStatus verificationStatus;
    private final LocalDateTime createdAt;

    public DriverVerificationResponse(
            UUID driverId,
            UUID userId,
            String fullName,
            String email,
            String phoneNumber,
            String licenseNumber,
            DriverVerificationStatus verificationStatus,
            LocalDateTime createdAt) {
        this.driverId = driverId;
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.licenseNumber = licenseNumber;
        this.verificationStatus = verificationStatus;
        this.createdAt = createdAt;
    }

    public UUID getDriverId() {
        return driverId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getLicenseNumber() {
        return licenseNumber;
    }

    public DriverVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
