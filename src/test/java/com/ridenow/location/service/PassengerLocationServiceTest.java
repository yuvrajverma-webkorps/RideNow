package com.ridenow.location.service;

import com.ridenow.location.dto.PassengerLocationUpdateRequest;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PassengerLocationServiceTest {
    @Mock
    RideRepository rides;
    @Mock
    StringRedisTemplate redis;
    @Mock
    HashOperations<String, Object, Object> hashes;
    @InjectMocks
    PassengerLocationService service;

    @Test
    void storesAndReturnsLivePassengerCoordinatesForTheirRide() {
        UUID passengerId = UUID.randomUUID(), rideId = UUID.randomUUID();
        Ride ride = ride(passengerId, rideId, RideStatus.ACCEPTED);
        when(rides.findByIdAndPassengerId(rideId, passengerId)).thenReturn(Optional.of(ride));
        when(redis.opsForHash()).thenReturn(hashes);
        PassengerLocationUpdateRequest request = new PassengerLocationUpdateRequest();
        request.setLatitude(new BigDecimal("40.75"));
        request.setLongitude(new BigDecimal("-73.99"));
        var result = service.updateLocation(passengerId, rideId, request);
        assertEquals(rideId, result.rideId());
        assertEquals(new BigDecimal("40.75"), result.latitude());
        verify(hashes).putAll(eq("ridenow:passengers:ride:" + rideId + ":location"),
                argThat(data -> data.get("longitude").equals("-73.99")));
        verify(redis).expire(eq("ridenow:passengers:ride:" + rideId + ":location"), any(java.time.Duration.class));
    }

    @Test
    void refusesPassengerLocationForAnotherOrFinishedRide() {
        UUID p = UUID.randomUUID(), r = UUID.randomUUID();
        when(rides.findByIdAndPassengerId(r, p)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.updateLocation(p, r, request())).getStatusCode());
        when(rides.findByIdAndPassengerId(r, p)).thenReturn(Optional.of(ride(p, r, RideStatus.COMPLETED)));
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ResponseStatusException.class,
                        () -> service.updateLocation(p, r, request())).getStatusCode());
        verifyNoInteractions(redis);
    }

    @Test
    void assignedDriverCanReadPassengerPositionAndMalformedDataIsRemoved() {
        UUID driver = UUID.randomUUID(), rideId = UUID.randomUUID();
        Ride ride = ride(UUID.randomUUID(), rideId, RideStatus.IN_PROGRESS);
        when(rides.findByIdAndDriverUserId(rideId, driver)).thenReturn(Optional.of(ride));
        when(redis.opsForHash()).thenReturn(hashes);
        when(hashes.entries("ridenow:passengers:ride:" + rideId + ":location")).thenReturn(Map.of("latitude",
                "40.5",
                "longitude",
                "-73.8",
                "updatedAt",
                Instant.now().toString()));
        var response = service.getForAssignedDriver(driver, rideId);
        assertEquals(new BigDecimal("40.5"), response.latitude());
        when(hashes.entries("ridenow:passengers:ride:" + rideId + ":location")).thenReturn(Map.of("latitude", "bad"));
        assertNull(service.getForAssignedDriver(driver, rideId));
        verify(redis).delete("ridenow:passengers:ride:" + rideId + ":location");
    }

    @Test
    void missingDriverRideIsNotFoundAndStopSharingDeletesOnlyOwnedRide() {
        UUID driver = UUID.randomUUID(), passenger = UUID.randomUUID(), rideId = UUID.randomUUID();
        when(rides.findByIdAndDriverUserId(rideId, driver)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.getForAssignedDriver(driver, rideId)).getStatusCode());
        when(rides.findByIdAndPassengerId(rideId, passenger)).thenReturn(Optional.of(ride(passenger,
                rideId,
                RideStatus.ACCEPTED)));
        service.stopSharing(passenger, rideId);
        verify(redis).delete("ridenow:passengers:ride:" + rideId + ":location");
    }

    private Ride ride(UUID passenger, UUID id, RideStatus status) {
        User user = new User();
        user.generateId();
        Ride ride = new Ride();
        ride.setId(id);
        ride.setPassenger(user);
        ride.setStatus(status);
        return ride;
    }

    private PassengerLocationUpdateRequest request() {
        PassengerLocationUpdateRequest r = new PassengerLocationUpdateRequest();
        r.setLatitude(BigDecimal.ONE);
        r.setLongitude(BigDecimal.ONE);
        return r;
    }
}
