package com.ridenow.matching.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.matching.dto.NearbyDriverResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NearbyDriverServiceTest {
    @Mock
    StringRedisTemplate redis;
    @Mock
    DriverProfileRepository drivers;
    @Mock
    GeoOperations<String, String> geo;
    @Mock
    ValueOperations<String, String> values;
    @InjectMocks
    NearbyDriverService service;

    @Test
    void validatesCoordinateAndRadiusBoundsBeforeQueryingRedis() {
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.findNearbyDrivers(null, BigDecimal.ZERO, 5)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.findNearbyDrivers(BigDecimal.valueOf(91), BigDecimal.ZERO, 5)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.findNearbyDrivers(BigDecimal.ZERO, BigDecimal.valueOf(-181), 5)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.findNearbyDrivers(BigDecimal.ZERO, BigDecimal.ZERO, 0)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.findNearbyDrivers(BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                Double.POSITIVE_INFINITY)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.findNearbyDrivers(BigDecimal.ZERO, BigDecimal.ZERO, 101)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.findNearbyDrivers(BigDecimal.ZERO, BigDecimal.ZERO, Double.NaN)).getStatusCode());
        verifyNoInteractions(redis, drivers);
    }

    @Test
    void returnsOnlyFreshApprovedAvailableDriversSortedByDistance() {
        UUID farther = UUID.randomUUID(), closer = UUID.randomUUID();
        DriverProfile first = driverWithId(farther);
        DriverProfile second = driverWithId(closer);
        GeoResults<GeoLocation<String>> results = new GeoResults<>(List.of(
                new GeoResult<>(new GeoLocation<>(farther.toString(), new Point(-73.0, 40.0)),
                        new Distance(7.0, Metrics.KILOMETERS)),
                new GeoResult<>(new GeoLocation<>(closer.toString(), new Point(-73.1, 40.1)),
                        new Distance(2.0, Metrics.KILOMETERS))));
        when(redis.opsForGeo()).thenReturn(geo);
        when(geo.radius(eq("ridenow:drivers:locations"), any(org.springframework.data.geo.Circle.class))).thenReturn(
                results);
        when(drivers.findByIdInAndAvailabilityStatusAndVerificationStatus(anyList(),
                eq(DriverAvailabilityStatus.AVAILABLE),
                eq(DriverVerificationStatus.APPROVED))).thenReturn(List.of(first, second));
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("ridenow:drivers:last_seen:" + first.getId())).thenReturn(Instant.now().toString());
        when(values.get("ridenow:drivers:last_seen:" + second.getId())).thenReturn(Instant.now().toString());
        List<NearbyDriverResponse> response = service.findNearbyDrivers(BigDecimal.valueOf(40),
                BigDecimal.valueOf(-73),
                10);
        assertEquals(2, response.size());
        assertEquals(closer, response.get(0).getDriverId());
        assertEquals(new BigDecimal("2.00"), response.get(0).getDistanceInKm());
    }

    @Test
    void emptyGeoIndexReturnsEmptyWithoutDatabaseLookup() {
        when(redis.opsForGeo()).thenReturn(geo);
        when(geo.radius(eq("ridenow:drivers:locations"), any(org.springframework.data.geo.Circle.class))).thenReturn(
                null);
        assertTrue(service.findNearbyDrivers(BigDecimal.ZERO, BigDecimal.ZERO, 5).isEmpty());
        verifyNoInteractions(drivers);
    }

    @Test
    void expiredLocationsArePrunedAndFreshDriversReturned() {
        UUID expired = UUID.randomUUID(), missing = UUID.randomUUID();
        GeoResults<GeoLocation<String>> results = new GeoResults<>(List.of(
                new GeoResult<>(new GeoLocation<>(expired.toString(), new Point(1, 1)),
                        new Distance(1, Metrics.KILOMETERS)),
                new GeoResult<>(new GeoLocation<>(missing.toString(), new Point(2, 2)),
                        new Distance(2, Metrics.KILOMETERS))));
        DriverProfile expiredDriver = driverWithId(expired), missingDriver = driverWithId(missing);
        when(redis.opsForGeo()).thenReturn(geo);
        when(geo.radius(eq("ridenow:drivers:locations"), any(org.springframework.data.geo.Circle.class))).thenReturn(
                results);
        when(drivers.findByIdInAndAvailabilityStatusAndVerificationStatus(anyList(), any(), any())).thenReturn(List.of(
                expiredDriver,
                missingDriver));
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("ridenow:drivers:last_seen:" + expired)).thenReturn(Instant.now().minusSeconds(121).toString());
        when(values.get("ridenow:drivers:last_seen:" + missing)).thenReturn(null);
        assertTrue(service.findNearbyDrivers(BigDecimal.ZERO, BigDecimal.ZERO, 5).isEmpty());
        verify(geo).remove("ridenow:drivers:locations", expired.toString());
        verify(geo).remove("ridenow:drivers:locations", missing.toString());
    }

    private DriverProfile driverWithId(UUID id) {
        DriverProfile driver = mock(DriverProfile.class);
        when(driver.getId()).thenReturn(id);
        return driver;
    }
}
