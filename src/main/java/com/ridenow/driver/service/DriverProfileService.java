package com.ridenow.driver.service;

import com.ridenow.driver.dto.DriverProfileResponse;
import com.ridenow.driver.dto.DriverVehicleProfileResponse;
import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.vehicle.entity.Vehicle;
import com.ridenow.vehicle.repository.VehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class DriverProfileService {

    private final DriverProfileRepository driverProfileRepository;
    private final VehicleRepository vehicleRepository;

    public DriverProfileService(
            DriverProfileRepository driverProfileRepository,
            VehicleRepository vehicleRepository) {
        this.driverProfileRepository = driverProfileRepository;
        this.vehicleRepository = vehicleRepository;
    }

    @Transactional(readOnly = true)
    public DriverProfileResponse getCurrentProfile(UUID userId) {
        DriverProfile driver = driverProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Driver profile not found"
                ));

        Vehicle vehicle = vehicleRepository.findByDriverId(driver.getId())
                .stream()
                .findFirst()
                .orElse(null);

        DriverVehicleProfileResponse vehicleResponse = vehicle == null ? null
                : new DriverVehicleProfileResponse(
                        vehicle.getMake(),
                        vehicle.getModel(),
                        vehicle.getColor(),
                        vehicle.getLicensePlate(),
                        vehicle.getVehicleCategory()
                );

        return new DriverProfileResponse(
                driver.getId(),
                driver.getFullName(),
                driver.getUser().getEmail(),
                driver.getPhoneNumber(),
                driver.getLicenseNumber(),
                driver.getVerificationStatus(),
                driver.getAvailabilityStatus(),
                vehicleResponse
        );
    }
}
