package com.ridenow.driver.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverAvailabilityServiceTest {
    @Mock
    DriverProfileRepository drivers;
    @InjectMocks
    DriverAvailabilityService service;

    @Test
    void approvedDriverCanUpdateAvailability() {
        UUID userId = UUID.randomUUID();
        DriverProfile driver = new DriverProfile();
        driver.generateId();
        driver.setVerificationStatus(DriverVerificationStatus.APPROVED);
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(drivers.save(driver)).thenReturn(driver);
        var response = service.updateAvailability(userId, DriverAvailabilityStatus.AVAILABLE);
        assertEquals(driver.getId(), response.getDriverId());
        assertEquals(DriverAvailabilityStatus.AVAILABLE, response.getAvailabilityStatus());
        verify(drivers).save(driver);
    }

    @Test
    void unapprovedDriverCannotChangeAvailability() {
        UUID userId = UUID.randomUUID();
        DriverProfile driver = new DriverProfile();
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateAvailability(userId, DriverAvailabilityStatus.AVAILABLE));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(drivers, never()).save(any());
    }

    @Test
    void missingDriverProfileFails() {
        UUID userId = UUID.randomUUID();
        when(drivers.findByUserId(userId)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.updateAvailability(userId, DriverAvailabilityStatus.AVAILABLE));
    }
}
