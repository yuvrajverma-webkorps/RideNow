package com.ridenow.location.service;

import com.ridenow.location.dto.PassengerLocationResponse;
import com.ridenow.location.dto.PassengerLocationUpdateRequest;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PassengerLocationService {

    private static final Duration LOCATION_TTL = Duration.ofMinutes(2);
    private static final Set<RideStatus> LIVE_RIDE_STATUSES = Set.of(
            RideStatus.REQUESTED,
            RideStatus.MATCHING,
            RideStatus.DRIVER_ASSIGNED,
            RideStatus.ACCEPTED,
            RideStatus.DRIVER_ARRIVING,
            RideStatus.IN_PROGRESS
    );

    private final RideRepository rideRepository;
    private final StringRedisTemplate redisTemplate;

    public PassengerLocationService(
            RideRepository rideRepository,
            StringRedisTemplate redisTemplate) {
        this.rideRepository = rideRepository;
        this.redisTemplate = redisTemplate;
    }

    @Transactional
    public PassengerLocationResponse updateLocation(
            UUID passengerUserId,
            UUID rideId,
            PassengerLocationUpdateRequest request) {
        Ride ride = findPassengerRide(passengerUserId, rideId);
        requireLiveRide(ride);

        Instant updatedAt = Instant.now();
        String key = keyFor(rideId);
        redisTemplate.opsForHash().putAll(key, Map.of(
                "latitude", request.getLatitude().toPlainString(),
                "longitude", request.getLongitude().toPlainString(),
                "updatedAt", updatedAt.toString()
        ));
        redisTemplate.expire(key, LOCATION_TTL);

        return new PassengerLocationResponse(
                rideId,
                request.getLatitude(),
                request.getLongitude(),
                updatedAt
        );
    }

    @Transactional(readOnly = true)
    public PassengerLocationResponse getForAssignedDriver(
            UUID driverUserId,
            UUID rideId) {
        Ride ride = rideRepository.findByIdAndDriverUserId(rideId, driverUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Active ride not found"
                ));
        requireLiveRide(ride);

        Map<Object, Object> values = redisTemplate.opsForHash().entries(keyFor(rideId));
        if (values.isEmpty()) return null;

        try {
            return new PassengerLocationResponse(
                    rideId,
                    new BigDecimal((String) values.get("latitude")),
                    new BigDecimal((String) values.get("longitude")),
                    Instant.parse((String) values.get("updatedAt"))
            );
        } catch (RuntimeException exception) {
            redisTemplate.delete(keyFor(rideId));
            return null;
        }
    }

    @Transactional(readOnly = true)
    public void stopSharing(UUID passengerUserId, UUID rideId) {
        findPassengerRide(passengerUserId, rideId);
        redisTemplate.delete(keyFor(rideId));
    }

    private Ride findPassengerRide(UUID passengerUserId, UUID rideId) {
        return rideRepository.findByIdAndPassengerId(rideId, passengerUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride not found"
                ));
    }

    private void requireLiveRide(Ride ride) {
        if (!LIVE_RIDE_STATUSES.contains(ride.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live location sharing is available only while the ride is active"
            );
        }
    }

    private String keyFor(UUID rideId) {
        return "ridenow:passengers:ride:" + rideId + ":location";
    }
}
