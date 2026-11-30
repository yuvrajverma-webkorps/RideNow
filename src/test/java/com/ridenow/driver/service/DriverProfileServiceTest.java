package com.ridenow.driver.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.user.entity.User;
import com.ridenow.vehicle.entity.Vehicle;
import com.ridenow.vehicle.enums.VehicleCategory;
import com.ridenow.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverProfileServiceTest {
    @Mock
    DriverProfileRepository drivers;
    @Mock
    VehicleRepository vehicles;
    @InjectMocks
    DriverProfileService service;

    @Test
    void mapsDriverAndVehicleProfile() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.generateId();
        user.setEmail("d@example.com");
        DriverProfile driver = new DriverProfile();
        driver.generateId();
        driver.setUser(user);
        driver.setFullName("Driver");
        driver.setPhoneNumber("555");
        driver.setLicenseNumber("L1");
        driver.setVerificationStatus(DriverVerificationStatus.APPROVED);
        driver.setAvailabilityStatus(DriverAvailabilityStatus.AVAILABLE);
        Vehicle vehicle = new Vehicle();
        vehicle.setMake("Toyota");
        vehicle.setModel("Camry");
        vehicle.setColor("Blue");
        vehicle.setLicensePlate("ABC");
        vehicle.setVehicleCategory(VehicleCategory.ECONOMY);
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(vehicles.findByDriverId(driver.getId())).thenReturn(List.of(vehicle));
        var response = service.getCurrentProfile(userId);
        assertEquals("d@example.com", response.email());
        assertEquals(driver.getId(), response.driverId());
        assertEquals("Toyota", response.vehicle().make());
        assertEquals(VehicleCategory.ECONOMY, response.vehicle().vehicleCategory());
    }

    @Test
    void supportsMissingVehicleAndMissingDriver() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.generateId();
        DriverProfile driver = new DriverProfile();
        driver.generateId();
        driver.setUser(user);
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(vehicles.findByDriverId(driver.getId())).thenReturn(List.of());
        assertNull(service.getCurrentProfile(userId).vehicle());
        when(drivers.findByUserId(userId)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getCurrentProfile(userId)).getStatusCode());
    }
}
