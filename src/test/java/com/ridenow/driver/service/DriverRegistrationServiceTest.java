package com.ridenow.driver.service;

import com.ridenow.driver.dto.DriverRegistrationRequest;
import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.user.entity.User;
import com.ridenow.user.repository.UserRepository;
import com.ridenow.vehicle.dto.VehicleRegistrationRequest;
import com.ridenow.vehicle.entity.Vehicle;
import com.ridenow.vehicle.enums.VehicleCategory;
import com.ridenow.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverRegistrationServiceTest {
    @Mock
    UserRepository users;
    @Mock
    DriverProfileRepository drivers;
    @Mock
    VehicleRepository vehicles;
    @Mock
    PasswordEncoder passwords;
    @InjectMocks
    DriverRegistrationService service;

    @Test
    void registersNormalizedUserPendingDriverAndVehicle() {
        DriverRegistrationRequest request = request();
        when(users.existsByEmail("driver@example.com")).thenReturn(false);
        when(drivers.existsByPhoneNumber("555-0100")).thenReturn(false);
        when(drivers.existsByLicenseNumber("LIC-42")).thenReturn(false);
        when(vehicles.existsByLicensePlate("ABC-123")).thenReturn(false);
        when(passwords.encode("password123")).thenReturn("hash");
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.generateId();
            return u;
        });
        when(drivers.save(any(DriverProfile.class))).thenAnswer(inv -> {
            DriverProfile d = inv.getArgument(0);
            d.generateId();
            return d;
        });
        when(vehicles.save(any(Vehicle.class))).thenAnswer(inv -> {
            Vehicle v = inv.getArgument(0);
            v.generateId();
            return v;
        });

        var result = service.registerDriver(request);

        assertEquals("driver@example.com", result.getEmail());
        assertEquals("Taylor Driver", result.getFullName());
        assertEquals(DriverVerificationStatus.PENDING, result.getVerificationStatus());
        verify(users).save(argThat(user -> user.getEmail().equals("driver@example.com") && user.getPasswordHash().equals(
                "hash")));
        verify(drivers).save(argThat(driver -> driver.getPhoneNumber().equals("555-0100") && driver.getLicenseNumber().equals(
                "LIC-42")));
        verify(vehicles).save(argThat(vehicle -> vehicle.getLicensePlate().equals("ABC-123") && vehicle.getVehicleCategory() == VehicleCategory.ECONOMY));
    }

    @Test
    void stopsBeforeSavingWhenEmailAlreadyExists() {
        when(users.existsByEmail("driver@example.com")).thenReturn(true);
        assertEquals("Email already registered",
                assertThrows(IllegalArgumentException.class, () -> service.registerDriver(request())).getMessage());
        verifyNoInteractions(passwords, drivers, vehicles);
        verify(users, never()).save(any());
    }

    @Test
    void rejectsDuplicatePhoneLicenseAndVehiclePlate() {
        DriverRegistrationRequest request = request();
        when(users.existsByEmail("driver@example.com")).thenReturn(false);
        when(drivers.existsByPhoneNumber("555-0100")).thenReturn(true);
        assertEquals("Phone number already registered",
                assertThrows(IllegalArgumentException.class, () -> service.registerDriver(request)).getMessage());
        verify(drivers, never()).existsByLicenseNumber(anyString());
        verifyNoInteractions(vehicles);

        reset(users, drivers, vehicles, passwords);
        when(users.existsByEmail("driver@example.com")).thenReturn(false);
        when(drivers.existsByPhoneNumber("555-0100")).thenReturn(false);
        when(drivers.existsByLicenseNumber("LIC-42")).thenReturn(true);
        assertEquals("License number already registered",
                assertThrows(IllegalArgumentException.class, () -> service.registerDriver(request)).getMessage());
        verifyNoInteractions(vehicles);

        reset(users, drivers, vehicles, passwords);
        when(users.existsByEmail("driver@example.com")).thenReturn(false);
        when(drivers.existsByPhoneNumber("555-0100")).thenReturn(false);
        when(drivers.existsByLicenseNumber("LIC-42")).thenReturn(false);
        when(vehicles.existsByLicensePlate("ABC-123")).thenReturn(true);
        assertEquals("Vehicle license plate already registered",
                assertThrows(IllegalArgumentException.class, () -> service.registerDriver(request)).getMessage());
        verify(users, never()).save(any());
    }

    private DriverRegistrationRequest request() {
        DriverRegistrationRequest request = new DriverRegistrationRequest();
        request.setEmail(" Driver@Example.com ");
        request.setPassword("password123");
        request.setFullName(" Taylor Driver ");
        request.setPhoneNumber(" 555-0100 ");
        request.setLicenseNumber(" LIC-42 ");
        VehicleRegistrationRequest vehicle = new VehicleRegistrationRequest();
        vehicle.setMake(" Toyota ");
        vehicle.setModel(" Camry ");
        vehicle.setColor(" Blue ");
        vehicle.setLicensePlate(" ABC-123 ");
        vehicle.setVehicleCategory(VehicleCategory.ECONOMY);
        request.setVehicle(vehicle);
        return request;
    }
}
