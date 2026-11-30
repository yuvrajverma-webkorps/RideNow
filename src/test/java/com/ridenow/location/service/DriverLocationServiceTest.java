package com.ridenow.location.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.location.dto.DriverLocationUpdateRequest;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverLocationServiceTest {
    @Mock
    StringRedisTemplate redis;
    @Mock
    DriverProfileRepository drivers;
    @Mock
    RideRepository rides;
    @Mock
    SimpMessagingTemplate messaging;
    @Mock
    GeoOperations<String, String> geo;
    @Mock
    ValueOperations<String, String> values;
    @InjectMocks
    DriverLocationService service;

    @Test
    void approvedOnlineDriverLocationIsStoredAndReturned() {
        UUID userId = UUID.randomUUID();
        DriverProfile driver = driver(DriverVerificationStatus.APPROVED, DriverAvailabilityStatus.AVAILABLE);
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(redis.opsForGeo()).thenReturn(geo);
        when(redis.opsForValue()).thenReturn(values);
        when(rides.findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(eq(driver.getId()), anyList())).thenReturn(
                Optional.empty());
        DriverLocationUpdateRequest request = new DriverLocationUpdateRequest();
        request.setLatitude(new BigDecimal("40.7"));
        request.setLongitude(new BigDecimal("-73.9"));
        var saved = service.updateLocation(userId, request);
        assertEquals(new BigDecimal("40.7"), saved.getLatitude());
        verify(geo).add(eq("ridenow:drivers:locations"), any(Point.class), eq(driver.getId().toString()));
        verify(values).set(eq("ridenow:drivers:last_seen:" + driver.getId()),
                anyString(),
                eq(java.time.Duration.ofMinutes(2)));
        when(geo.position("ridenow:drivers:locations", driver.getId().toString())).thenReturn(List.of(new Point(-73.9,
                40.7)));
        when(values.get("ridenow:drivers:last_seen:" + driver.getId())).thenReturn(Instant.now().toString());
        var loaded = service.getLocation(userId);
        assertEquals(new BigDecimal("40.7"), loaded.getLatitude());
        assertEquals(new BigDecimal("-73.9"), loaded.getLongitude());
    }

    @Test
    void onlyApprovedOnlineOrActiveTripDriverMayUpdateLocation() {
        UUID userId = UUID.randomUUID();
        DriverProfile driver = driver(DriverVerificationStatus.PENDING, DriverAvailabilityStatus.AVAILABLE);
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> service.updateLocation(userId, request())).getStatusCode());
        driver.setVerificationStatus(DriverVerificationStatus.APPROVED);
        driver.setAvailabilityStatus(DriverAvailabilityStatus.OFFLINE);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.updateLocation(userId, request())).getStatusCode());
        verifyNoInteractions(redis);
    }

    @Test
    void missingOrExpiredLocationReturnsNotFoundAndRemovesExpiredGeoPoint() {
        UUID userId = UUID.randomUUID();
        DriverProfile driver = driver(DriverVerificationStatus.APPROVED, DriverAvailabilityStatus.AVAILABLE);
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(redis.opsForGeo()).thenReturn(geo);
        when(geo.position("ridenow:drivers:locations", driver.getId().toString())).thenReturn(List.of());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getLocation(userId)).getStatusCode());
        when(geo.position("ridenow:drivers:locations", driver.getId().toString())).thenReturn(List.of(new Point(1, 2)));
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("ridenow:drivers:last_seen:" + driver.getId())).thenReturn(null);
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getLocation(userId)).getStatusCode());
        verify(geo).remove("ridenow:drivers:locations", driver.getId().toString());
    }

    @Test
    void staleStoredLocationIsRemovedAndActiveRideLookupChecksOwnershipAndState() {
        UUID passengerId = UUID.randomUUID(), rideId = UUID.randomUUID();
        DriverProfile driver = driver(DriverVerificationStatus.APPROVED, DriverAvailabilityStatus.AVAILABLE);
        when(drivers.findByUserId(passengerId)).thenReturn(Optional.of(driver));
        when(redis.opsForGeo()).thenReturn(geo);
        when(redis.opsForValue()).thenReturn(values);
        when(geo.position("ridenow:drivers:locations", driver.getId().toString())).thenReturn(List.of(new Point(2, 1)));
        when(values.get("ridenow:drivers:last_seen:" + driver.getId())).thenReturn(Instant.now().minusSeconds(180).toString());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getLocation(passengerId)).getStatusCode());
        verify(geo).remove("ridenow:drivers:locations", driver.getId().toString());

        Ride ride = new Ride();
        ride.setId(rideId);
        ride.setPassenger(new User());
        when(rides.findByIdAndPassengerId(rideId, passengerId)).thenReturn(Optional.of(ride));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.getActiveRideDriverLocation(passengerId, rideId)).getStatusCode());
        ride.setDriver(driver);
        ride.setStatus(RideStatus.COMPLETED);
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.getActiveRideDriverLocation(passengerId, rideId)).getStatusCode());
        ride.setStatus(RideStatus.IN_PROGRESS);
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.getActiveRideDriverLocation(passengerId, rideId)).getStatusCode());
    }

    @Test
    void locationUpdatePublishesToPassengerForTrackedRideAndMissingDriverFails() {
        UUID userId = UUID.randomUUID();
        DriverProfile driver = driver(DriverVerificationStatus.APPROVED, DriverAvailabilityStatus.ON_TRIP);
        when(drivers.findByUserId(userId)).thenReturn(Optional.of(driver));
        when(redis.opsForGeo()).thenReturn(geo);
        when(redis.opsForValue()).thenReturn(values);
        Ride ride = new Ride();
        ride.setId(UUID.randomUUID());
        User passenger = new User();
        passenger.generateId();
        ride.setPassenger(passenger);
        when(rides.findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(eq(driver.getId()), anyList())).thenReturn(
                Optional.of(ride));
        service.updateLocation(userId, request());
        verify(messaging).convertAndSendToUser(eq(passenger.getId().toString()),
                contains(ride.getId().toString()),
                any());
        UUID unknown = UUID.randomUUID();
        when(drivers.findByUserId(unknown)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.getLocation(unknown)).getStatusCode());
    }

    private DriverProfile driver(DriverVerificationStatus verification, DriverAvailabilityStatus availability) {
        DriverProfile d = new DriverProfile();
        d.generateId();
        d.setVerificationStatus(verification);
        d.setAvailabilityStatus(availability);
        return d;
    }

    private DriverLocationUpdateRequest request() {
        DriverLocationUpdateRequest r = new DriverLocationUpdateRequest();
        r.setLatitude(BigDecimal.ZERO);
        r.setLongitude(BigDecimal.ZERO);
        return r;
    }
}
