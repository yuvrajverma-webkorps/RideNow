package com.ridenow.admin.dto;

import com.ridenow.ride.enums.RideStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record AdminRideResponse(UUID rideId, UUID passengerId, UUID driverId,
                                RideStatus status, BigDecimal estimatedFare,
                                LocalDateTime createdAt) {
}
