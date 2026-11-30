package com.ridenow.matching.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.matching.dto.NearbyDriverResponse;
import com.ridenow.matching.entity.RideOffer;
import com.ridenow.matching.enums.RideOfferStatus;
import com.ridenow.matching.event.RideRematchRequestedEvent;
import com.ridenow.matching.repository.RideOfferRepository;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.ride.service.RideStatusHistoryService;
import com.ridenow.user.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideMatchingServiceTest {
    @Mock
    RideRepository rides;
    @Mock
    DriverProfileRepository drivers;
    @Mock
    RideOfferRepository offers;
    @Mock
    NearbyDriverService nearby;
    @Mock
    RideStatusHistoryService history;
    @Mock
    EntityManager entityManager;
    @Mock
    ApplicationEventPublisher events;
    @InjectMocks
    RideMatchingService service;

    @Test
    void offersNearestAvailableDriverAndAssignsRide() {
        UUID passengerId = UUID.randomUUID(), rideId = UUID.randomUUID();
        User passenger = user(passengerId);
        Ride ride = ride(passenger, rideId, RideStatus.REQUESTED);
        UUID driverId = UUID.randomUUID();
        DriverProfile driver = mock(DriverProfile.class);
        when(driver.getId()).thenReturn(driverId);
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(nearby.findNearbyDrivers(any(), any(), anyDouble())).thenReturn(List.of(new NearbyDriverResponse(driverId,
                new BigDecimal("1.5"))));
        when(drivers.updateAvailabilityIfCurrent(driverId,
                DriverAvailabilityStatus.AVAILABLE,
                DriverAvailabilityStatus.RESERVED)).thenReturn(1);
        when(drivers.findById(driverId)).thenReturn(Optional.of(driver));
        when(offers.save(any(RideOffer.class))).thenAnswer(inv -> {
            RideOffer offer = inv.getArgument(0);
            offer.generateId();
            return offer;
        });
        when(history.transition(eq(ride), any(RideStatus.class), eq(passengerId))).thenAnswer(inv -> {
            ride.setStatus(inv.getArgument(1));
            return ride;
        });

        var response = service.findAndOfferDriver(passengerId, rideId);

        assertNotNull(response);
        assertEquals(driverId, response.getDriverId());
        assertEquals(RideOfferStatus.PENDING, response.getStatus());
        assertEquals(RideStatus.DRIVER_ASSIGNED, ride.getStatus());
        assertSame(driver, ride.getDriver());
        verify(drivers).updateAvailabilityIfCurrent(driverId,
                DriverAvailabilityStatus.AVAILABLE,
                DriverAvailabilityStatus.RESERVED);
    }

    @Test
    void noAvailableCandidatesLeavesRideUnassignedAndMarksNoDriver() {
        UUID passenger = UUID.randomUUID(), rideId = UUID.randomUUID();
        Ride ride = ride(user(passenger), rideId, RideStatus.REQUESTED);
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(nearby.findNearbyDrivers(any(), any(), anyDouble())).thenReturn(List.of());
        when(history.transition(eq(ride), any(RideStatus.class), eq(passenger))).thenAnswer(inv -> {
            ride.setStatus(inv.getArgument(1));
            return ride;
        });
        assertNull(service.findAndOfferDriver(passenger, rideId));
        assertNull(ride.getDriver());
        assertEquals(RideStatus.NO_DRIVER_AVAILABLE, ride.getStatus());
    }

    @Test
    void doesNotMatchRideOwnedByAnotherPassengerOrInUnsupportedState() {
        UUID passenger = UUID.randomUUID(), rideId = UUID.randomUUID();
        Ride ride = ride(user(UUID.randomUUID()), rideId, RideStatus.COMPLETED);
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.findAndOfferDriver(passenger, rideId)).getStatusCode());
        ride.setPassenger(user(passenger));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.findAndOfferDriver(passenger, rideId)).getStatusCode());
        verifyNoInteractions(nearby);
    }

    @Test
    void acceptsAssignedPendingOfferAndUpdatesRideStatus() {
        UUID userId = UUID.randomUUID(), driverId = UUID.randomUUID(), rideId = UUID.randomUUID(), offerId = UUID.randomUUID();
        User driverUser = user(userId), passenger = user(UUID.randomUUID());
        DriverProfile driver = driver(driverId, driverUser);
        Ride ride = ride(passenger, rideId, RideStatus.DRIVER_ASSIGNED);
        ride.setDriver(driver);
        RideOffer offer = offer(offerId, ride, driver, RideOfferStatus.PENDING, LocalDateTime.now().plusMinutes(2));
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(offers.findByIdAndDriverId(offerId, driverId)).thenReturn(Optional.of(offer));
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(history.transition(ride, RideStatus.ACCEPTED, userId)).thenAnswer(inv -> {
            ride.setStatus(RideStatus.ACCEPTED);
            return ride;
        });
        when(offers.save(offer)).thenReturn(offer);
        var result = service.acceptOffer(userId, offerId);
        assertEquals(RideOfferStatus.ACCEPTED, result.getStatus());
        assertEquals(RideStatus.ACCEPTED, ride.getStatus());
    }

    @Test
    void expiredOfferCannotBeAcceptedAndTriggersRematch() {
        UUID userId = UUID.randomUUID(), driverId = UUID.randomUUID(), rideId = UUID.randomUUID(), offerId = UUID.randomUUID();
        DriverProfile driver = driver(driverId, user(userId));
        User passenger = user(UUID.randomUUID());
        Ride ride = ride(passenger, rideId, RideStatus.DRIVER_ASSIGNED);
        ride.setDriver(driver);
        RideOffer offer = offer(offerId, ride, driver, RideOfferStatus.PENDING, LocalDateTime.now().minusSeconds(1));
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(offers.findByIdAndDriverId(offerId, driverId)).thenReturn(Optional.of(offer));
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(offers.save(offer)).thenReturn(offer);
        when(drivers.updateAvailabilityIfCurrent(driverId,
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.AVAILABLE)).thenReturn(1);
        when(history.transition(ride, RideStatus.MATCHING, userId)).thenAnswer(inv -> {
            ride.setStatus(RideStatus.MATCHING);
            return ride;
        });
        assertEquals(RideOfferStatus.EXPIRED, service.acceptOffer(userId, offerId).getStatus());
        assertNull(ride.getDriver());
        verify(events).publishEvent(any(RideRematchRequestedEvent.class));
    }

    @Test
    void rejectCurrentOfferReleasesDriverAndRequestsRematch() {
        UUID userId = UUID.randomUUID(), driverId = UUID.randomUUID(), rideId = UUID.randomUUID(), offerId = UUID.randomUUID();
        DriverProfile driver = driver(driverId, user(userId));
        User passenger = user(UUID.randomUUID());
        Ride ride = ride(passenger, rideId, RideStatus.DRIVER_ASSIGNED);
        ride.setDriver(driver);
        RideOffer offer = offer(offerId, ride, driver, RideOfferStatus.PENDING, LocalDateTime.now().plusMinutes(2));
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(offers.findByIdAndDriverId(offerId, driverId)).thenReturn(Optional.of(offer));
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(offers.save(offer)).thenReturn(offer);
        when(history.transition(ride, RideStatus.MATCHING, userId)).thenAnswer(inv -> {
            ride.setStatus(RideStatus.MATCHING);
            return ride;
        });
        var result = service.rejectOffer(userId, offerId);
        assertEquals(RideOfferStatus.REJECTED, result.getStatus());
        assertNull(ride.getDriver());
        verify(drivers).updateAvailabilityIfCurrent(driverId,
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.AVAILABLE);
        verify(events).publishEvent(any(RideRematchRequestedEvent.class));
    }

    @Test
    void rejectOfferForNonCurrentAssignmentDoesNotChangeDriverOrRematch() {
        UUID userId = UUID.randomUUID(), driverId = UUID.randomUUID(), rideId = UUID.randomUUID(), offerId = UUID.randomUUID();
        DriverProfile driver = driver(driverId, user(userId));
        Ride ride = ride(user(UUID.randomUUID()), rideId, RideStatus.ACCEPTED);
        RideOffer offer = offer(offerId, ride, driver, RideOfferStatus.PENDING, LocalDateTime.now().plusMinutes(2));
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(offers.findByIdAndDriverId(offerId, driverId)).thenReturn(Optional.of(offer));
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(offers.save(offer)).thenReturn(offer);
        assertEquals(RideOfferStatus.REJECTED, service.rejectOffer(userId, offerId).getStatus());
        verifyNoInteractions(events);
        verify(drivers, never()).updateAvailabilityIfCurrent(any(), any(), any());
    }

    @Test
    void rejectsUnknownOrAlreadyAnsweredOffers() {
        UUID userId = UUID.randomUUID(), driverId = UUID.randomUUID(), offerId = UUID.randomUUID();
        DriverProfile driver = driver(driverId, user(userId));
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(offers.findByIdAndDriverId(offerId, driverId)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.acceptOffer(userId, offerId)).getStatusCode());
        Ride ride = ride(user(UUID.randomUUID()), UUID.randomUUID(), RideStatus.ACCEPTED);
        RideOffer accepted = offer(offerId, ride, driver, RideOfferStatus.ACCEPTED, LocalDateTime.now().plusMinutes(1));
        when(offers.findByIdAndDriverId(offerId, driverId)).thenReturn(Optional.of(accepted));
        when(rides.findByIdForUpdate(ride.getId())).thenReturn(Optional.of(ride));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.rejectOffer(userId, offerId)).getStatusCode());
    }

    @Test
    void expiredOfferScanHandlesMissingRowsAndUnassignedExpiredOffer() {
        UUID offerId = UUID.randomUUID(), rideId = UUID.randomUUID();
        when(offers.findRideIdByOfferId(offerId)).thenReturn(Optional.empty());
        service.expireOfferIfPending(offerId);
        when(offers.findRideIdByOfferId(offerId)).thenReturn(Optional.of(rideId));
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.empty());
        service.expireOfferIfPending(offerId);
        User passenger = user(UUID.randomUUID());
        Ride ride = ride(passenger, rideId, RideStatus.COMPLETED);
        DriverProfile driver = mock(DriverProfile.class);
        RideOffer expired = offer(offerId, ride, driver, RideOfferStatus.PENDING, LocalDateTime.now().minusSeconds(1));
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(offers.findByIdForUpdate(offerId)).thenReturn(Optional.of(expired));
        service.expireOfferIfPending(offerId);
        assertEquals(RideOfferStatus.EXPIRED, expired.getStatus());
        verifyNoInteractions(events);
    }

    @Test
    void pendingOffersFilterExpiredAndPendingRideDetailsAreMapped() {
        UUID userId = UUID.randomUUID(), driverId = UUID.randomUUID(), rideId = UUID.randomUUID();
        DriverProfile driver = driver(driverId, user(userId));
        Ride ride = ride(user(UUID.randomUUID()), rideId, RideStatus.DRIVER_ASSIGNED);
        ride.setDriver(driver);
        ride.setVehicleCategory(com.ridenow.vehicle.enums.VehicleCategory.ECONOMY);
        ride.setPickupAddress("A");
        ride.setPickupLongitude(BigDecimal.ONE);
        ride.setDestinationAddress("B");
        ride.setDestinationLatitude(BigDecimal.TEN);
        ride.setDestinationLongitude(BigDecimal.ONE);
        ride.setEstimatedDistanceKm(BigDecimal.TEN);
        ride.setEstimatedDurationMinutes(12);
        ride.setEstimatedFare(new BigDecimal("50.00"));
        RideOffer current = offer(UUID.randomUUID(),
                ride,
                driver,
                RideOfferStatus.PENDING,
                LocalDateTime.now().plusMinutes(1));
        RideOffer old = offer(UUID.randomUUID(),
                ride,
                driver,
                RideOfferStatus.PENDING,
                LocalDateTime.now().minusMinutes(1));
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(offers.findByDriverIdAndStatus(driverId, RideOfferStatus.PENDING)).thenReturn(List.of(current, old));
        assertEquals(1, service.getPendingOffers(userId).size());
        when(offers.findByIdAndDriverId(current.getId(), driverId)).thenReturn(Optional.of(current));
        var details = service.getPendingOfferRide(userId, current.getId());
        assertEquals(rideId, details.getRideId());
        assertEquals("A", details.getPickupAddress());
        assertEquals(RideStatus.DRIVER_ASSIGNED, details.getStatus());
        when(offers.findByIdAndDriverId(old.getId(), driverId)).thenReturn(Optional.of(old));
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.getPendingOfferRide(userId, old.getId())).getStatusCode());
    }

    @Test
    void nearbyCandidateThatCannotBeReservedIsSkippedAndMissingDriverFails() {
        UUID passenger = UUID.randomUUID(), rideId = UUID.randomUUID(), driverId = UUID.randomUUID();
        Ride ride = ride(user(passenger), rideId, RideStatus.MATCHING);
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(nearby.findNearbyDrivers(any(), any(), anyDouble())).thenReturn(List.of(new NearbyDriverResponse(driverId,
                BigDecimal.ONE)));
        when(drivers.updateAvailabilityIfCurrent(driverId,
                DriverAvailabilityStatus.AVAILABLE,
                DriverAvailabilityStatus.RESERVED)).thenReturn(0);
        when(history.transition(eq(ride), any(RideStatus.class), eq(passenger))).thenAnswer(inv -> {
            ride.setStatus(inv.getArgument(1));
            return ride;
        });
        assertNull(service.findAndOfferDriver(passenger, rideId));
        verify(drivers, never()).findById(any());

        reset(nearby, drivers, history, offers);
        ride.setStatus(RideStatus.REQUESTED);
        when(rides.findByIdForUpdate(rideId)).thenReturn(Optional.of(ride));
        when(nearby.findNearbyDrivers(any(), any(), anyDouble())).thenReturn(List.of(new NearbyDriverResponse(driverId,
                BigDecimal.ONE)));
        when(drivers.updateAvailabilityIfCurrent(driverId,
                DriverAvailabilityStatus.AVAILABLE,
                DriverAvailabilityStatus.RESERVED)).thenReturn(1);
        when(drivers.findById(driverId)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.findAndOfferDriver(passenger, rideId)).getStatusCode());
    }

    private User user(UUID id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private DriverProfile driver(UUID id, User user) {
        DriverProfile d = mock(DriverProfile.class);
        when(d.getId()).thenReturn(id);
        return d;
    }

    private Ride ride(User p, UUID id, RideStatus status) {
        Ride r = new Ride();
        r.setId(id);
        r.setPassenger(p);
        r.setPickupLatitude(BigDecimal.ONE);
        r.setPickupLongitude(BigDecimal.ONE);
        r.setStatus(status);
        return r;
    }

    private RideOffer offer(UUID id, Ride ride, DriverProfile driver, RideOfferStatus status, LocalDateTime expiry) {
        RideOffer o = new RideOffer();
        ReflectionTestUtils.setField(o, "id", id);
        o.setRide(ride);
        o.setDriver(driver);
        o.setStatus(status);
        o.setExpiresAt(expiry);
        return o;
    }
}
