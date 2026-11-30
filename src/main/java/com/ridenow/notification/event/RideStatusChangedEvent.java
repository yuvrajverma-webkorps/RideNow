package com.ridenow.notification.event;

import com.ridenow.notification.dto.RideStatusUpdateMessage;

import java.util.UUID;

public record RideStatusChangedEvent(
        RideStatusUpdateMessage update,
        UUID passengerUserId,
        UUID assignedDriverUserId) {
}
