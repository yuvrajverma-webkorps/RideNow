package com.ridenow.notification.service;

import com.ridenow.notification.dto.RideStatusUpdateMessage;
import com.ridenow.notification.event.RideStatusChangedEvent;
import com.ridenow.ride.enums.RideStatus;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.*;

class RideStatusUpdatePublisherTest {
    @Test
    void sendsStatusOnlyToPassengerWhenNoDriverAssigned() {
        SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
        RideStatusUpdatePublisher publisher = new RideStatusUpdatePublisher(messaging);
        UUID rideId = UUID.randomUUID(), passenger = UUID.randomUUID();
        RideStatusUpdateMessage update = new RideStatusUpdateMessage(rideId,
                RideStatus.REQUESTED,
                RideStatus.MATCHING,
                null,
                Instant.now());
        publisher.publishRideStatus(new RideStatusChangedEvent(update, passenger, null));
        verify(messaging).convertAndSendToUser(passenger.toString(), "/queue/rides/" + rideId, update);
        verifyNoMoreInteractions(messaging);
    }

    @Test
    void sendsStatusToPassengerAndDistinctAssignedDriver() {
        SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
        RideStatusUpdatePublisher publisher = new RideStatusUpdatePublisher(messaging);
        UUID rideId = UUID.randomUUID(), passenger = UUID.randomUUID(), driver = UUID.randomUUID();
        RideStatusUpdateMessage update = new RideStatusUpdateMessage(rideId,
                RideStatus.MATCHING,
                RideStatus.DRIVER_ASSIGNED,
                null,
                Instant.now());
        publisher.publishRideStatus(new RideStatusChangedEvent(update, passenger, driver));
        verify(messaging).convertAndSendToUser(passenger.toString(), "/queue/rides/" + rideId, update);
        verify(messaging).convertAndSendToUser(driver.toString(), "/queue/rides/" + rideId, update);
    }
}
