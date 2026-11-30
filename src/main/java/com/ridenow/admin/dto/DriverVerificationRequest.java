package com.ridenow.admin.dto;

import com.ridenow.driver.enums.DriverVerificationStatus;
import jakarta.validation.constraints.NotNull;

public class DriverVerificationRequest {

    @NotNull(message = "Verification status is required")
    private DriverVerificationStatus status;

    public DriverVerificationStatus getStatus() {
        return status;
    }

    public void setStatus(DriverVerificationStatus status) {
        this.status = status;
    }
}
