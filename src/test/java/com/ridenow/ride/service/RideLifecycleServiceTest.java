package com.ridenow.ride.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.ride.dto.RideStatusHistoryResponse;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.entity.RideStatusHistory;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.ride.repository.RideStatusHistoryRepository;
import com.ridenow.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideLifecycleServiceTest {
    @Mock
    RideRepository rides;
    @Mock
    RideStatusHistoryRepository histories;
    @Mock
    DriverProfileRepository drivers;
    @Mock
    RideStatusHistoryService transitions;
    @InjectMocks
    RideLifecycleService service;
    private UUID passengerId, driverUserId, rideId;
    private DriverProfile driver;
    private Ride ride;

    @BeforeEach
    void setup() {
        passengerId = UUID.randomUUID();
        driverUserId = UUID.randomUUID();
        rideId = UUID.randomUUID();
        User driverUser = new User();
        driverUser.generateId();
        driver = new DriverProfile();
        driver.generateId();
        driver.setUser(driverUser);
        User passenger = new User();
        passenger.generateId();
        ride = new Ride();
        ride.setId(rideId);
        ride.setPassenger(passenger);
        ride.setDriver(driver);
        lenient().when(drivers.findByUserId(driverUserId)).thenReturn(Optional.of(driver));
        lenient().when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
    }

    @Test
    void driverCanAdvanceAcceptedRideToArrivingThenStartAndComplete() {
        ride.setStatus(RideStatus.ACCEPTED);
        service.markArriving(driverUserId, rideId);
        verify(transitions).transition(ride, RideStatus.DRIVER_ARRIVING, driverUserId);
        ride.setStatus(RideStatus.DRIVER_ARRIVING);
        when(drivers.updateAvailabilityIfCurrent(driver.getId(),
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.ON_TRIP)).thenReturn(1);
        service.startRide(driverUserId, rideId);
        verify(transitions).transition(ride, RideStatus.IN_PROGRESS, driverUserId);
        ride.setStatus(RideStatus.IN_PROGRESS);
        when(drivers.updateAvailabilityIfCurrent(driver.getId(),
                DriverAvailabilityStatus.ON_TRIP,
                DriverAvailabilityStatus.AVAILABLE)).thenReturn(1);
        service.completeRide(driverUserId, rideId);
        verify(transitions).transition(ride, RideStatus.COMPLETED, driverUserId);
    }

    @Test
    void passengerCanCancelAndReleasesReservedDriver() {
        ride.setStatus(RideStatus.ACCEPTED);
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(drivers.updateAvailabilityIfCurrent(driver.getId(),
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.AVAILABLE)).thenReturn(1);
        service.cancelByPassenger(ride.getPassenger().getId(), rideId);
        verify(transitions).transition(ride, RideStatus.CANCELLED_BY_PASSENGER, ride.getPassenger().getId());
    }

    @Test
    void anotherPassengerCannotCancelRide() {
        ride.setStatus(RideStatus.REQUESTED);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> service.cancelByPassenger(passengerId, rideId)).getStatusCode());
        verifyNoInteractions(transitions);
    }

    @Test
    void driverCannotProgressUnassignedRide() {
        ride.setDriver(null);
        ride.setStatus(RideStatus.ACCEPTED);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> service.markArriving(driverUserId, rideId)).getStatusCode());
        verifyNoInteractions(transitions);
    }

    @Test
    void cannotStartBeforeArrivingOrCompleteBeforeInProgress() {
        ride.setStatus(RideStatus.ACCEPTED);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.startRide(driverUserId, rideId)).getStatusCode());
        ride.setStatus(RideStatus.DRIVER_ARRIVING);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.completeRide(driverUserId, rideId)).getStatusCode());
        verify(drivers, never()).updateAvailabilityIfCurrent(any(), any(), any());
    }

    @Test
    void availabilityCompareAndSetMustSucceedToStartTrip() {
        ride.setStatus(RideStatus.DRIVER_ARRIVING);
        when(drivers.updateAvailabilityIfCurrent(driver.getId(),
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.ON_TRIP)).thenReturn(0);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.startRide(driverUserId, rideId)).getStatusCode());
        verify(transitions, never()).transition(any(), any(), any());
    }

    @Test
    void missingRideOrDriverFailsClearly() {
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.cancelByPassenger(ride.getPassenger().getId(), rideId)).getStatusCode());
        UUID other = UUID.randomUUID();
        when(drivers.findByUserId(other)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.markArriving(other, rideId)).getStatusCode());
    }

    @Test
    void driverCanCancelBeforeTripStartsAndDriverMustBeAssigned() {
        ride.setStatus(RideStatus.ACCEPTED);
        when(drivers.updateAvailabilityIfCurrent(driver.getId(),
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.AVAILABLE)).thenReturn(1);
        service.cancelByDriver(driverUserId, rideId);
        verify(transitions).transition(ride, RideStatus.CANCELLED_BY_DRIVER, driverUserId);
        ride.setStatus(RideStatus.IN_PROGRESS);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.cancelByDriver(driverUserId, rideId)).getStatusCode());
        ride.setDriver(null);
        ride.setStatus(RideStatus.ACCEPTED);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> service.cancelByDriver(driverUserId, rideId)).getStatusCode());
    }

    @Test
    void passengerCanCancelUnassignedActiveRequestButCannotCancelCompletedRide() {
        UUID passenger = ride.getPassenger().getId();
        ride.setDriver(null);
        ride.setStatus(RideStatus.REQUESTED);
        service.cancelByPassenger(passenger, rideId);
        verify(transitions).transition(ride, RideStatus.CANCELLED_BY_PASSENGER, passenger);
        ride.setStatus(RideStatus.COMPLETED);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.cancelByPassenger(passenger, rideId)).getStatusCode());
    }

    @Test
    void passengerRideHistoryChecksOwnershipAndMapsEntries() {
        UUID passenger = ride.getPassenger().getId();
        RideStatusHistory entry = new RideStatusHistory();
        entry.setPreviousStatus(RideStatus.REQUESTED);
        entry.setNewStatus(RideStatus.ACCEPTED);
        entry.setChangedBy(null);
        entry.prePersist();
        when(rides.findById(rideId)).thenReturn(Optional.of(ride));
        when(histories.findByRideIdOrderByChangedAtAsc(rideId)).thenReturn(java.util.List.of(entry));
        java.util.List<RideStatusHistoryResponse> response = service.getRideHistory(passenger, rideId);
        assertEquals(1, response.size());
        assertEquals(RideStatus.ACCEPTED, response.get(0).getNewStatus());
        assertNull(response.get(0).getChangedBy());
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> service.getRideHistory(passengerId, rideId)).getStatusCode());
        when(rides.findById(rideId)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.getRideHistory(passenger, rideId)).getStatusCode());
    }

    @Test
    void statusAndResourceGuardsCoverInvalidTransitions() {
        ride.setStatus(RideStatus.REQUESTED);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.markArriving(driverUserId, rideId)).getStatusCode());
        ride.setStatus(RideStatus.DRIVER_ARRIVING);
        when(drivers.updateAvailabilityIfCurrent(driver.getId(),
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.ON_TRIP)).thenReturn(1);
        service.startRide(driverUserId, rideId);
        ride.setStatus(RideStatus.COMPLETED);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.completeRide(driverUserId, rideId)).getStatusCode());
    }
}
