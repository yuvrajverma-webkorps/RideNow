package com.ridenow.driver.service;

import com.ridenow.driver.dto.DriverRegistrationRequest;
import com.ridenow.driver.dto.DriverRegistrationResponse;
import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;

import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;

import com.ridenow.vehicle.dto.VehicleRegistrationRequest;
import com.ridenow.vehicle.entity.Vehicle;
import com.ridenow.vehicle.repository.VehicleRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DriverRegistrationService {

    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final VehicleRepository vehicleRepository;
    private final PasswordEncoder passwordEncoder;

    public DriverRegistrationService(
            UserRepository userRepository,
            DriverProfileRepository driverProfileRepository,
            VehicleRepository vehicleRepository,
            PasswordEncoder passwordEncoder) {

        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.vehicleRepository = vehicleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public DriverRegistrationResponse registerDriver(
            DriverRegistrationRequest request) {

        String email = request.getEmail().trim().toLowerCase();
        String phone = request.getPhoneNumber().trim();
        String license = request.getLicenseNumber().trim();
        VehicleRegistrationRequest vehicleRequest = request.getVehicle();

        // Check duplicate email
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already registered");
        }

        // Check duplicate phone number
        if (driverProfileRepository.existsByPhoneNumber(phone)) {
            throw new IllegalArgumentException("Phone number already registered");
        }

        // Check duplicate driving license
        if (driverProfileRepository.existsByLicenseNumber(license)) {
            throw new IllegalArgumentException("License number already registered");
        }

        // Check duplicate vehicle registration
        String licensePlate = vehicleRequest.getLicensePlate().trim();

        if (vehicleRepository.existsByLicensePlate(licensePlate)) {
            throw new IllegalArgumentException("Vehicle license plate already registered");
        }

        // Create user account
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setUserRole(UserRole.DRIVER);
        user.setAccountStatus(AccountStatus.ACTIVE);

        User savedUser = userRepository.save(user);

        // Create driver profile
        DriverProfile driver = new DriverProfile();
        driver.setUser(savedUser);
        driver.setFullName(request.getFullName().trim());
        driver.setPhoneNumber(phone);
        driver.setLicenseNumber(license);
        driver.setVerificationStatus(DriverVerificationStatus.PENDING);

        DriverProfile savedDriver =
                driverProfileRepository.save(driver);

        // Create vehicle
        Vehicle vehicle = new Vehicle();
        vehicle.setDriver(savedDriver);
        vehicle.setMake(vehicleRequest.getMake().trim());
        vehicle.setModel(vehicleRequest.getModel().trim());
        vehicle.setColor(vehicleRequest.getColor().trim());
        vehicle.setLicensePlate(licensePlate);
        vehicle.setVehicleCategory(vehicleRequest.getVehicleCategory());

        Vehicle savedVehicle = vehicleRepository.save(vehicle);

        // Return registration response
        return new DriverRegistrationResponse(
                savedUser.getId(),
                savedDriver.getId(),
                savedVehicle.getId(),
                savedUser.getEmail(),
                savedDriver.getFullName(),
                savedDriver.getVerificationStatus()
        );
    }
}
