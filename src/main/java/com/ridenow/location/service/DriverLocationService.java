package com.ridenow.location.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.location.dto.DriverLocationResponse;
import com.ridenow.location.dto.DriverLocationUpdateRequest;
import com.ridenow.notification.dto.RideLocationUpdateMessage;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.geo.Point;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.EnumSet;
import java.util.UUID;

@Service
public class DriverLocationService {

    private static final String GEO_KEY = "ridenow:drivers:locations";
    private static final Duration LOCATION_TTL = Duration.ofMinutes(2);
    private static final EnumSet<DriverAvailabilityStatus> LOCATION_UPDATE_STATUSES =
            EnumSet.of(
                    DriverAvailabilityStatus.AVAILABLE,
                    DriverAvailabilityStatus.RESERVED,
                    DriverAvailabilityStatus.ON_TRIP
            );
    private static final List<RideStatus> TRACKED_RIDE_STATUSES = List.of(
            RideStatus.ACCEPTED,
            RideStatus.DRIVER_ARRIVING,
            RideStatus.IN_PROGRESS
    );

    private final StringRedisTemplate redisTemplate;
    private final DriverProfileRepository driverProfileRepository;
    private final RideRepository rideRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public DriverLocationService(
            StringRedisTemplate redisTemplate,
            DriverProfileRepository driverProfileRepository,
            RideRepository rideRepository,
            SimpMessagingTemplate messagingTemplate) {
        this.redisTemplate = redisTemplate;
        this.driverProfileRepository = driverProfileRepository;
        this.rideRepository = rideRepository;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional(readOnly = true)
    public DriverLocationResponse updateLocation(
            UUID userId,
            DriverLocationUpdateRequest request) {

        DriverProfile driver = getDriverProfile(userId);

        if (driver.getVerificationStatus() != DriverVerificationStatus.APPROVED) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Driver is not approved"
            );
        }

        if (!LOCATION_UPDATE_STATUSES.contains(driver.getAvailabilityStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Driver must be AVAILABLE or on an active ride to update location"
            );
        }

        UUID driverId = driver.getId();

        Point point = new Point(
                request.getLongitude().doubleValue(),
                request.getLatitude().doubleValue()
        );

        redisTemplate.opsForGeo().add(
                GEO_KEY,
                point,
                driverId.toString()
        );

        Instant updatedAt = Instant.now();

        redisTemplate.opsForValue().set(
                timestampKey(driverId),
                updatedAt.toString(),
                LOCATION_TTL
        );

        DriverLocationResponse response = new DriverLocationResponse(
                driverId,
                request.getLatitude(),
                request.getLongitude(),
                updatedAt
        );

        rideRepository.findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(
                        driverId,
                        TRACKED_RIDE_STATUSES
                )
                .ifPresent(ride -> publishRideLocation(ride, response));

        return response;
    }

    public DriverLocationResponse getLocation(UUID userId) {

        DriverProfile driver = getDriverProfile(userId);
        return getStoredLocation(driver.getId());
    }

    @Transactional(readOnly = true)
    public DriverLocationResponse getActiveRideDriverLocation(
            UUID passengerId,
            UUID rideId) {
        Ride ride = rideRepository.findByIdAndPassengerId(rideId, passengerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride not found"
                ));

        if (ride.getDriver() == null || !TRACKED_RIDE_STATUSES.contains(ride.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This ride does not have an active driver location"
            );
        }

        return getStoredLocation(ride.getDriver().getId());
    }

    private DriverLocationResponse getStoredLocation(UUID driverId) {

        List<Point> positions = redisTemplate.opsForGeo()
                .position(GEO_KEY, driverId.toString());

        if (positions == null || positions.isEmpty() || positions.get(0) == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Driver location not found"
            );
        }

        String timestamp = redisTemplate.opsForValue()
                .get(timestampKey(driverId));

        if (timestamp == null) {
            redisTemplate.opsForGeo().remove(GEO_KEY, driverId.toString());

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Driver location has expired"
            );
        }

        Instant updatedAt = Instant.parse(timestamp);

        if (updatedAt.isBefore(Instant.now().minus(LOCATION_TTL))) {
            redisTemplate.opsForGeo().remove(GEO_KEY, driverId.toString());

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Driver location is stale"
            );
        }

        Point position = positions.get(0);

        return new DriverLocationResponse(
                driverId,
                BigDecimal.valueOf(position.getY()),
                BigDecimal.valueOf(position.getX()),
                updatedAt
        );
    }

    private DriverProfile getDriverProfile(UUID userId) {
        return driverProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Driver profile not found"
                ));
    }

    private String timestampKey(UUID driverId) {
        return "ridenow:drivers:last_seen:" + driverId;
    }

    private void publishRideLocation(
            Ride ride,
            DriverLocationResponse location) {
        messagingTemplate.convertAndSendToUser(
                ride.getPassenger().getId().toString(),
                "/queue/rides/" + ride.getId(),
                new RideLocationUpdateMessage(
                        ride.getId(),
                        location.getDriverId(),
                        location.getLatitude(),
                        location.getLongitude(),
                        location.getUpdatedAt()
                )
        );
    }
}
