package com.ridenow.ride.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.notification.event.RideStatusChangedEvent;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.entity.RideStatusHistory;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.ride.repository.RideStatusHistoryRepository;
import com.ridenow.user.entity.User;
import com.ridenow.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RideStatusHistoryServiceTest {
    @Mock
    RideRepository rides;
    @Mock
    RideStatusHistoryRepository histories;
    @Mock
    UserRepository users;
    @Mock
    ApplicationEventPublisher events;
    @InjectMocks
    RideStatusHistoryService service;

    @Test
    void transitionPersistsHistoryAndPublishesAfterTransitionEvent() {
        UUID actorId = UUID.randomUUID();
        User actor = new User();
        actor.generateId();
        User passenger = new User();
        passenger.generateId();
        Ride ride = new Ride();
        ride.generateId();
        ride.setPassenger(passenger);
        ride.setStatus(RideStatus.REQUESTED);
        when(users.findById(actorId)).thenReturn(Optional.of(actor));
        when(rides.save(ride)).thenReturn(ride);
        when(histories.save(any(RideStatusHistory.class))).thenAnswer(invocation -> {
            RideStatusHistory h = invocation.getArgument(0);
            h.prePersist();
            return h;
        });

        assertSame(ride, service.transition(ride, RideStatus.MATCHING, actorId));

        assertEquals(RideStatus.MATCHING, ride.getStatus());
        ArgumentCaptor<RideStatusHistory> history = ArgumentCaptor.forClass(RideStatusHistory.class);
        verify(histories).save(history.capture());
        assertEquals(RideStatus.REQUESTED, history.getValue().getPreviousStatus());
        assertEquals(RideStatus.MATCHING, history.getValue().getNewStatus());
        ArgumentCaptor<RideStatusChangedEvent> event = ArgumentCaptor.forClass(RideStatusChangedEvent.class);
        verify(events).publishEvent(event.capture());
        assertEquals(passenger.getId(), event.getValue().passengerUserId());
        assertEquals(RideStatus.MATCHING, event.getValue().update().getNewStatus());
    }

    @Test
    void unchangedStatusDoesNotWriteOrPublish() {
        Ride ride = new Ride();
        ride.setStatus(RideStatus.REQUESTED);
        assertSame(ride, service.transition(ride, RideStatus.REQUESTED, null));
        verifyNoInteractions(users, rides, histories, events);
    }

    @Test
    void missingActorReturnsNotFoundWithoutChangingRide() {
        UUID actor = UUID.randomUUID();
        when(users.findById(actor)).thenReturn(Optional.empty());
        Ride ride = new Ride();
        ride.setStatus(RideStatus.REQUESTED);
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.transition(ride, RideStatus.MATCHING, actor)).getStatusCode());
        assertEquals(RideStatus.REQUESTED, ride.getStatus());
        verifyNoInteractions(rides, histories, events);
    }

    @Test
    void systemTransitionAllowsNullActorAndIncludesAssignedDriverInEvent() {
        User passenger = new User();
        passenger.generateId();
        User driverUser = new User();
        driverUser.generateId();
        DriverProfile driver = new DriverProfile();
        driver.generateId();
        driver.setUser(driverUser);
        Ride ride = new Ride();
        ride.generateId();
        ride.setPassenger(passenger);
        ride.setDriver(driver);
        ride.setStatus(RideStatus.ACCEPTED);
        when(rides.save(ride)).thenReturn(ride);
        when(histories.save(any(RideStatusHistory.class))).thenAnswer(inv -> {
            RideStatusHistory h = inv.getArgument(0);
            h.prePersist();
            return h;
        });
        service.transition(ride, RideStatus.DRIVER_ARRIVING, null);
        ArgumentCaptor<RideStatusChangedEvent> event = ArgumentCaptor.forClass(RideStatusChangedEvent.class);
        verify(events).publishEvent(event.capture());
        assertEquals(driverUser.getId(), event.getValue().assignedDriverUserId());
        assertNull(event.getValue().update().getChangedBy());
        verifyNoInteractions(users);
    }
}
