package com.ridenow.matching.service;

import com.ridenow.matching.event.RideRematchRequestedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RideRematchPublisher {

    private static final Logger logger =
            LoggerFactory.getLogger(RideRematchPublisher.class);

    private final RideMatchingService rideMatchingService;

    public RideRematchPublisher(RideMatchingService rideMatchingService) {
        this.rideMatchingService = rideMatchingService;
    }

    @Order(Ordered.LOWEST_PRECEDENCE)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void rematchAfterCommit(RideRematchRequestedEvent event) {
        try {
            rideMatchingService.findAndOfferDriver(
                    event.passengerId(),
                    event.rideId()
            );
        } catch (RuntimeException exception) {
            logger.warn("Could not restart matching for ride {}", event.rideId(), exception);
        }
    }
}
