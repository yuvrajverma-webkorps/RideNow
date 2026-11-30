package com.ridenow.admin.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.user.entity.User;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminDriverVerificationServiceTest {
    @Mock
    DriverProfileRepository drivers;
    @InjectMocks
    AdminDriverVerificationService service;

    @Test
    void pendingListMapsDriverIdentity() {
        DriverProfile driver = driver(DriverVerificationStatus.PENDING);
        when(drivers.findByVerificationStatusOrderByCreatedAtAsc(DriverVerificationStatus.PENDING)).thenReturn(List.of(
                driver));
        var result = service.getPendingDrivers();
        assertEquals(1, result.size());
        assertEquals("driver@example.com", result.get(0).getEmail());
        assertEquals(driver.getId(), result.get(0).getDriverId());
    }

    @Test
    void reviewApprovesPendingDriver() {
        DriverProfile driver = driver(DriverVerificationStatus.PENDING);
        when(drivers.findByIdForUpdate(driver.getId())).thenReturn(Optional.of(driver));
        when(drivers.save(driver)).thenReturn(driver);
        var result = service.updateVerification(driver.getId(), DriverVerificationStatus.APPROVED);
        assertEquals(DriverVerificationStatus.APPROVED, result.getVerificationStatus());
        verify(drivers).save(driver);
    }

    @Test
    void reviewRejectsNullOrPendingDecision() {
        for (DriverVerificationStatus status : new DriverVerificationStatus[]{null, DriverVerificationStatus.PENDING}) {
            ResponseStatusException error = assertThrows(ResponseStatusException.class,
                    () -> service.updateVerification(UUID.randomUUID(), status));
            assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        }
        verifyNoInteractions(drivers);
    }

    @Test
    void reviewReturnsNotFoundForUnknownDriver() {
        UUID id = UUID.randomUUID();
        when(drivers.findByIdForUpdate(id)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.updateVerification(id, DriverVerificationStatus.APPROVED)).getStatusCode());
    }

    @Test
    void cannotReviewAlreadyDecidedDriverAgain() {
        DriverProfile driver = driver(DriverVerificationStatus.REJECTED);
        when(drivers.findByIdForUpdate(driver.getId())).thenReturn(Optional.of(driver));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.updateVerification(driver.getId(),
                                DriverVerificationStatus.APPROVED)).getStatusCode());
        verify(drivers, never()).save(any());
    }

    private DriverProfile driver(DriverVerificationStatus status) {
        User user = new User();
        user.generateId();
        user.setEmail("driver@example.com");
        DriverProfile driver = new DriverProfile();
        driver.generateId();
        driver.setUser(user);
        driver.setFullName("Test Driver");
        driver.setPhoneNumber("5550100");
        driver.setLicenseNumber("LIC-1");
        driver.setVerificationStatus(status);
        return driver;
    }
}
