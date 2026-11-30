package com.ridenow.ride.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.fare.config.FareConfig;
import com.ridenow.fare.service.FareCalculationService;
import com.ridenow.ride.dto.RideRequestDTO;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;
import com.ridenow.vehicle.enums.VehicleCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideServiceTest {
    private final FareCalculationService fares = new FareCalculationService(new FareConfig());
    @Mock
    RideRepository rides;
    @Mock
    UserRepository users;
    @Mock
    RideStatusHistoryService history;
    @Mock
    DriverProfileRepository drivers;

    private RideService service() {
        return new RideService(rides, users, fares, history, drivers);
    }

    @Test
    void createsRideWithServerCalculatedFareAndInitialStatus() {
        UUID passengerId = UUID.randomUUID();
        User passenger = user(passengerId, UserRole.PASSENGER, AccountStatus.ACTIVE);
        when(users.findByIdForUpdate(passengerId)).thenReturn(Optional.of(passenger));
        when(history.transition(any(Ride.class), eq(RideStatus.REQUESTED), eq(passengerId))).thenAnswer(inv -> {
            Ride ride = inv.getArgument(0);
            ride.generateId();
            ride.setStatus(RideStatus.REQUESTED);
            return ride;
        });
        var result = service().requestRide(passengerId, request(), " id-1 ");
        assertEquals(RideStatus.REQUESTED, result.getStatus());
        assertEquals("130.00", result.getEstimatedFare().toPlainString());
        assertEquals("id-1", rideFromHistory().getIdempotencyKey());
    }

    @Test
    void idempotentReplayReturnsMatchingPreviousRideButConflictingPayloadIsRejected() {
        UUID passengerId = UUID.randomUUID();
        User passenger = user(passengerId, UserRole.PASSENGER, AccountStatus.ACTIVE);
        Ride existing = existingRide(passenger);
        when(users.findByIdForUpdate(passengerId)).thenReturn(Optional.of(passenger));
        when(rides.findByPassengerIdAndIdempotencyKey(passengerId, "key")).thenReturn(Optional.of(existing));
        assertEquals(existing.getId(), service().requestRide(passengerId, request(), " key ").getRideId());
        RideRequestDTO different = request();
        different.setPickupAddress("Elsewhere");
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service().requestRide(passengerId, different, "key")).getStatusCode());
        verifyNoInteractions(history);
    }

    @Test
    void rejectsInvalidIdempotencyKeyBeforeDatabaseAccess() {
        ResponseStatusException empty = assertThrows(ResponseStatusException.class,
                () -> service().requestRide(UUID.randomUUID(), request(), "  "));
        assertEquals(HttpStatus.BAD_REQUEST, empty.getStatusCode());
        assertThrows(ResponseStatusException.class,
                () -> service().requestRide(UUID.randomUUID(), request(), "x".repeat(65)));
        verifyNoInteractions(users);
    }

    @Test
    void requiresExistingActivePassengerAccount() {
        UUID id = UUID.randomUUID();
        when(users.findByIdForUpdate(id)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service().requestRide(id, request(), null));
        when(users.findByIdForUpdate(id)).thenReturn(Optional.of(user(id, UserRole.DRIVER, AccountStatus.ACTIVE)));
        assertThrows(IllegalArgumentException.class, () -> service().requestRide(id, request(), null));
        when(users.findByIdForUpdate(id)).thenReturn(Optional.of(user(id, UserRole.PASSENGER, AccountStatus.BLOCKED)));
        assertThrows(IllegalArgumentException.class, () -> service().requestRide(id, request(), null));
        verifyNoInteractions(history);
    }

    @Test
    void rejectsInvalidPagingAndHidesOnlyFinishedRides() {
        for (int[] params : new int[][]{{-1, 10}, {0, 0}, {0, 51}})
            assertEquals(HttpStatus.BAD_REQUEST,
                    assertThrows(ResponseStatusException.class,
                            () -> service().getPassengerRides(UUID.randomUUID(),
                                    params[0],
                                    params[1])).getStatusCode());
        User passenger = user(UUID.randomUUID(), UserRole.PASSENGER, AccountStatus.ACTIVE);
        UUID passengerId = passenger.getId();
        Ride ride = existingRide(passenger);
        ride.setStatus(RideStatus.COMPLETED);
        when(rides.findByIdForUpdate(ride.getId())).thenReturn(Optional.of(ride));
        service().hideCompletedRide(passengerId, ride.getId());
        assertTrue(ride.isHiddenFromPassenger());
        verify(rides).save(ride);
        ride.setStatus(RideStatus.ACCEPTED);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service().hideCompletedRide(passengerId, ride.getId())).getStatusCode());
    }

    @Test
    void passengerCanReadOwnRideAndPagesMapWithoutAssignedDriver() {
        UUID passengerId = UUID.randomUUID();
        User passenger = user(passengerId, UserRole.PASSENGER, AccountStatus.ACTIVE);
        Ride ride = existingRide(passenger);
        when(rides.findByIdAndPassengerId(ride.getId(), passengerId)).thenReturn(Optional.of(ride));
        assertEquals(ride.getId(), service().getRideById(passengerId, ride.getId()).getRideId());
        when(rides.findByPassengerIdAndHiddenFromPassengerFalse(eq(passengerId),
                any(Pageable.class))).thenReturn(new PageImpl<>(java.util.List.of(ride)));
        var page = service().getPassengerRides(passengerId, 0, 10);
        assertEquals(1, page.getTotalElements());
        assertNull(page.getContent().get(0).getDriverId());
        verify(rides).findByPassengerIdAndHiddenFromPassengerFalse(eq(passengerId),
                argThat(p -> p.getSort().getOrderFor("createdAt").isDescending()));
        when(rides.findByIdAndPassengerId(ride.getId(), passengerId)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service().getRideById(passengerId, ride.getId())).getStatusCode());
    }

    @Test
    void unmatchedRideCanBeUpdatedAndNoDriverRideReturnsToRequested() {
        UUID passengerId = UUID.randomUUID();
        User passenger = user(passengerId, UserRole.PASSENGER, AccountStatus.ACTIVE);
        Ride ride = existingRide(passenger);
        ride.setStatus(RideStatus.NO_DRIVER_AVAILABLE);
        when(rides.findByIdForUpdate(ride.getId())).thenReturn(Optional.of(ride));
        when(rides.save(ride)).thenReturn(ride);
        when(history.transition(ride, RideStatus.REQUESTED, passengerId)).thenAnswer(inv -> {
            ride.setStatus(RideStatus.REQUESTED);
            return ride;
        });
        RideRequestDTO changed = request();
        changed.setPickupAddress("New pickup");
        changed.setVehicleCategory(VehicleCategory.PREMIUM);
        var updated = service().updateUnmatchedRide(passengerId, ride.getId(), changed);
        assertEquals("New pickup", updated.getPickupAddress());
        assertEquals(RideStatus.REQUESTED, updated.getStatus());
        assertEquals(new BigDecimal("195.00"), updated.getEstimatedFare());
        ride.setDriver(new DriverProfile());
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service().updateUnmatchedRide(passengerId, ride.getId(), changed)).getStatusCode());
        ride.setDriver(null);
        when(rides.findByIdForUpdate(ride.getId())).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service().updateUnmatchedRide(passengerId, ride.getId(), changed)).getStatusCode());
    }

    @Test
    void hidesOnlyOwnedTerminalRideAndResolvesAssignedDriverRides() {
        UUID passengerId = UUID.randomUUID();
        User passenger = user(passengerId, UserRole.PASSENGER, AccountStatus.ACTIVE);
        Ride ride = existingRide(passenger);
        ride.setStatus(RideStatus.CANCELLED_BY_DRIVER);
        when(rides.findByIdForUpdate(ride.getId())).thenReturn(Optional.of(ride));
        when(rides.save(ride)).thenReturn(ride);
        service().hideCompletedRide(passengerId, ride.getId());
        assertTrue(ride.isHiddenFromPassenger());
        when(rides.findByIdForUpdate(ride.getId())).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service().hideCompletedRide(passengerId, ride.getId())).getStatusCode());
        UUID driverUser = UUID.randomUUID();
        DriverProfile driver = new DriverProfile();
        driver.generateId();
        ride.setDriver(driver);
        ride.setStatus(RideStatus.ACCEPTED);
        when(drivers.findByUserId(driverUser)).thenReturn(Optional.of(driver));
        when(rides.findById(ride.getId())).thenReturn(Optional.of(ride));
        assertEquals(driver.getId(), service().getAssignedRide(driverUser, ride.getId()).getDriverId());
        when(rides.findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(eq(driver.getId()), anyList())).thenReturn(
                Optional.of(ride));
        assertEquals(ride.getId(), service().getActiveDriverRide(driverUser).getRideId());
        when(rides.findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(eq(driver.getId()), anyList())).thenReturn(
                Optional.empty());
        assertNull(service().getActiveDriverRide(driverUser));
        UUID stranger = UUID.randomUUID();
        when(drivers.findByUserId(stranger)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service().getActiveDriverRide(stranger)).getStatusCode());
    }

    private Ride rideFromHistory() {
        org.mockito.ArgumentCaptor<Ride> captor = org.mockito.ArgumentCaptor.forClass(Ride.class);
        verify(history).transition(captor.capture(), eq(RideStatus.REQUESTED), any());
        return captor.getValue();
    }

    private User user(UUID id, UserRole role, AccountStatus status) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setEmail("p@example.com");
        user.setUserRole(role);
        user.setAccountStatus(status);
        return user;
    }

    private Ride existingRide(User passenger) {
        Ride ride = new Ride();
        ride.generateId();
        ride.setPassenger(passenger);
        ride.setIdempotencyKey("key");
        ride.setVehicleCategory(VehicleCategory.ECONOMY);
        ride.setPickupAddress("Pickup");
        ride.setPickupLatitude(new BigDecimal("1"));
        ride.setPickupLongitude(new BigDecimal("2"));
        ride.setDestinationAddress("Destination");
        ride.setDestinationLatitude(new BigDecimal("3"));
        ride.setDestinationLongitude(new BigDecimal("4"));
        ride.setEstimatedDistanceKm(new BigDecimal("5"));
        ride.setEstimatedDurationMinutes(15);
        ride.setEstimatedFare(new BigDecimal("130.00"));
        ride.setStatus(RideStatus.REQUESTED);
        return ride;
    }

    private RideRequestDTO request() {
        RideRequestDTO r = new RideRequestDTO();
        r.setPickupAddress("Pickup");
        r.setPickupLatitude(new BigDecimal("1"));
        r.setPickupLongitude(new BigDecimal("2"));
        r.setDestinationAddress("Destination");
        r.setDestinationLatitude(new BigDecimal("3"));
        r.setDestinationLongitude(new BigDecimal("4"));
        r.setEstimatedDistanceKm(new BigDecimal("5"));
        r.setEstimatedDurationMinutes(15);
        r.setVehicleCategory(VehicleCategory.ECONOMY);
        return r;
    }
}
