package com.ridenow.ride.service;

import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.entity.RideStatusHistory;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.notification.event.RideStatusChangedEvent;
import com.ridenow.notification.dto.RideStatusUpdateMessage;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.ride.repository.RideStatusHistoryRepository;
import com.ridenow.user.entity.User;
import com.ridenow.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class RideStatusHistoryService {

    private final RideRepository rideRepository;
    private final RideStatusHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public RideStatusHistoryService(
            RideRepository rideRepository,
            RideStatusHistoryRepository historyRepository,
            UserRepository userRepository,
            ApplicationEventPublisher eventPublisher) {
        this.rideRepository = rideRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Ride transition(Ride ride, RideStatus newStatus, UUID changedById) {
        RideStatus previousStatus = ride.getStatus();
        if (previousStatus == newStatus) {
            return ride;
        }

        User changedBy = changedById == null
                ? null
                : userRepository.findById(changedById)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found"
                        ));

        ride.setStatus(newStatus);
        Ride savedRide = rideRepository.save(ride);

        RideStatusHistory history = new RideStatusHistory();
        history.setRide(savedRide);
        history.setPreviousStatus(previousStatus);
        history.setNewStatus(newStatus);
        history.setChangedBy(changedBy);
        RideStatusHistory savedHistory = historyRepository.save(history);

        UUID assignedDriverUserId = savedRide.getDriver() == null
                ? null
                : savedRide.getDriver().getUser().getId();

        eventPublisher.publishEvent(new RideStatusChangedEvent(
                new RideStatusUpdateMessage(
                        savedRide.getId(),
                        previousStatus,
                        newStatus,
                        changedBy == null ? null : changedBy.getId(),
                        savedHistory.getChangedAt()
                ),
                savedRide.getPassenger().getId(),
                assignedDriverUserId
        ));

        return savedRide;
    }
}
