
package com.ridenow.driver.service;

import com.ridenow.driver.dto.DriverAvailabilityResponse;
import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class DriverAvailabilityService {

    private final DriverProfileRepository driverProfileRepository;

    public DriverAvailabilityService(
            DriverProfileRepository driverProfileRepository) {
        this.driverProfileRepository = driverProfileRepository;
    }

    @Transactional
    public DriverAvailabilityResponse updateAvailability(
            UUID userId,
            DriverAvailabilityStatus newStatus) {

        DriverProfile driver = driverProfileRepository
                .findByUserId(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Driver profile not found"));

        if (driver.getVerificationStatus() != DriverVerificationStatus.APPROVED) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Driver must be approved before changing availability"
            );
        }

        driver.setAvailabilityStatus(newStatus);

        driverProfileRepository.save(driver);

        return new DriverAvailabilityResponse(
                driver.getId(),
                driver.getAvailabilityStatus()
        );
    }
}
