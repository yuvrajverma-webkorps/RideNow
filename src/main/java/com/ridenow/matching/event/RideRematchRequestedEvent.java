package com.ridenow.matching.event;

import java.util.UUID;

public record RideRematchRequestedEvent(UUID passengerId, UUID rideId) {
}
