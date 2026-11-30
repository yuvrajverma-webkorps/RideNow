package com.ridenow.matching.service;

import com.ridenow.matching.event.RideRematchRequestedEvent;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.mockito.Mockito.*;

class RideRematchPublisherTest {
    @Test
    void performsRematchAfterRequest() {
        RideMatchingService matching = mock(RideMatchingService.class);
        RideRematchPublisher publisher = new RideRematchPublisher(matching);
        UUID passenger = UUID.randomUUID(), ride = UUID.randomUUID();
        publisher.rematchAfterCommit(new RideRematchRequestedEvent(passenger, ride));
        verify(matching).findAndOfferDriver(passenger, ride);
    }

    @Test
    void containsMatchingFailureSoEventListenerDoesNotPropagate() {
        RideMatchingService matching = mock(RideMatchingService.class);
        doThrow(new RuntimeException("no redis")).when(matching).findAndOfferDriver(any(), any());
        new RideRematchPublisher(matching).rematchAfterCommit(new RideRematchRequestedEvent(UUID.randomUUID(),
                UUID.randomUUID()));
        verify(matching).findAndOfferDriver(any(), any());
    }
}
