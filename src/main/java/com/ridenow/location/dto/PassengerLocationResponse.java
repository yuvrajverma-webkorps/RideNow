package com.ridenow.location.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PassengerLocationResponse(
        UUID rideId,
        BigDecimal latitude,
        BigDecimal longitude,
        Instant updatedAt) {
}
