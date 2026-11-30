package com.ridenow.matching.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.matching.dto.NearbyDriverResponse;

import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NearbyDriverService {

    private static final String GEO_KEY = "ridenow:drivers:locations";
    private static final int MAX_RADIUS_KM = 100;

    private final StringRedisTemplate redisTemplate;
    private final DriverProfileRepository driverProfileRepository;

    public NearbyDriverService(
            StringRedisTemplate redisTemplate,
            DriverProfileRepository driverProfileRepository) {
        this.redisTemplate = redisTemplate;
        this.driverProfileRepository = driverProfileRepository;
    }

    public List<NearbyDriverResponse> findNearbyDrivers(
            BigDecimal latitude,
            BigDecimal longitude,
            double radiusKm) {

        if (latitude == null || longitude == null
                || latitude.compareTo(BigDecimal.valueOf(-90)) < 0
                || latitude.compareTo(BigDecimal.valueOf(90)) > 0
                || longitude.compareTo(BigDecimal.valueOf(-180)) < 0
                || longitude.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid geographical coordinates"
            );
        }

        if (!Double.isFinite(radiusKm)
                || radiusKm <= 0
                || radiusKm > MAX_RADIUS_KM) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Search radius must be greater than 0 and at most 100 km"
            );
        }

        Circle searchArea = new Circle(
                new Point(longitude.doubleValue(), latitude.doubleValue()),
                new Distance(radiusKm, Metrics.KILOMETERS)
        );

        GeoResults<GeoLocation<String>> geoResults =
                redisTemplate.opsForGeo().radius(GEO_KEY, searchArea);

        if (geoResults == null || geoResults.getContent().isEmpty()) {
            return List.of();
        }

        List<UUID> nearbyDriverIds = new ArrayList<>();

        Map<UUID, BigDecimal> distances = new HashMap<>();

        // Collect driver profile IDs and their distances from Redis.
        for (GeoResult<GeoLocation<String>> result : geoResults) {

            UUID driverId = UUID.fromString(
                    result.getContent().getName()
            );

            nearbyDriverIds.add(driverId);

            distances.put(
                    driverId,
                    BigDecimal.valueOf(result.getDistance().getValue())
                            .setScale(2, java.math.RoundingMode.HALF_UP)
            );
        }

        // Fetch only approved and available drivers from MySQL.
        List<DriverProfile> availableDrivers =
                driverProfileRepository
                        .findByIdInAndAvailabilityStatusAndVerificationStatus(
                                nearbyDriverIds,
                                DriverAvailabilityStatus.AVAILABLE,
                                DriverVerificationStatus.APPROVED
                        );

        List<NearbyDriverResponse> response = new ArrayList<>();

        for (DriverProfile driver : availableDrivers) {

            UUID driverId = driver.getId();

            String timestampKey =
                    "ridenow:drivers:last_seen:" + driverId;

            String timestamp = redisTemplate.opsForValue()
                    .get(timestampKey);

            // Ignore locations whose freshness timestamp has expired.
            if (timestamp == null) {
                redisTemplate.opsForGeo().remove(
                        GEO_KEY,
                        driverId.toString()
                );
                continue;
            }

            Instant updatedAt = Instant.parse(timestamp);

            if (updatedAt.isBefore(Instant.now().minusSeconds(120))) {
                redisTemplate.opsForGeo().remove(
                        GEO_KEY,
                        driverId.toString()
                );
                continue;
            }

            response.add(
                    new NearbyDriverResponse(
                            driverId,
                            distances.get(driverId)
                    )
            );
        }

        // Return closest drivers first.
        response.sort((first, second) ->
                first.getDistanceInKm().compareTo(second.getDistanceInKm())
        );

        return response;
    }
}
