package com.ridenow.notification.service;

import com.ridenow.notification.event.RideStatusChangedEvent;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RideStatusUpdatePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public RideStatusUpdatePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @Order(Ordered.HIGHEST_PRECEDENCE)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishRideStatus(RideStatusChangedEvent event) {
        String destination = "/queue/rides/" + event.update().getRideId();
        messagingTemplate.convertAndSendToUser(
                event.passengerUserId().toString(),
                destination,
                event.update()
        );

        if (event.assignedDriverUserId() != null
                && !event.assignedDriverUserId().equals(event.passengerUserId())) {
            messagingTemplate.convertAndSendToUser(
                    event.assignedDriverUserId().toString(),
                    destination,
                    event.update()
            );
        }
    }
}
