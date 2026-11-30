package com.ridenow.admin.service;

import com.ridenow.admin.dto.DriverVerificationResponse;
import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class AdminDriverVerificationService {

    private final DriverProfileRepository driverProfileRepository;

    public AdminDriverVerificationService(
            DriverProfileRepository driverProfileRepository) {
        this.driverProfileRepository = driverProfileRepository;
    }

    @Transactional(readOnly = true)
    public List<DriverVerificationResponse> getPendingDrivers() {
        return driverProfileRepository
                .findByVerificationStatusOrderByCreatedAtAsc(
                        DriverVerificationStatus.PENDING
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public DriverVerificationResponse updateVerification(
            UUID driverId,
            DriverVerificationStatus newStatus) {
        if (newStatus == null || newStatus == DriverVerificationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Choose APPROVED or REJECTED"
            );
        }

        DriverProfile driver = driverProfileRepository.findByIdForUpdate(driverId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Driver not found"
                ));

        if (driver.getVerificationStatus() != DriverVerificationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only pending drivers can be reviewed"
            );
        }

        driver.setVerificationStatus(newStatus);
        return toResponse(driverProfileRepository.save(driver));
    }

    private DriverVerificationResponse toResponse(DriverProfile driver) {
        return new DriverVerificationResponse(
                driver.getId(),
                driver.getUser().getId(),
                driver.getFullName(),
                driver.getUser().getEmail(),
                driver.getPhoneNumber(),
                driver.getLicenseNumber(),
                driver.getVerificationStatus(),
                driver.getCreatedAt()
        );
    }
}
