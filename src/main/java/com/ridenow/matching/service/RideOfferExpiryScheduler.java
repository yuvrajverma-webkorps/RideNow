package com.ridenow.matching.service;

import com.ridenow.matching.enums.RideOfferStatus;
import com.ridenow.matching.repository.RideOfferRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Component
public class RideOfferExpiryScheduler {

    private static final Logger logger =
            LoggerFactory.getLogger(RideOfferExpiryScheduler.class);

    private final RideOfferRepository rideOfferRepository;
    private final RideMatchingService rideMatchingService;

    public RideOfferExpiryScheduler(
            RideOfferRepository rideOfferRepository,
            RideMatchingService rideMatchingService) {
        this.rideOfferRepository = rideOfferRepository;
        this.rideMatchingService = rideMatchingService;
    }

    @Scheduled(fixedDelayString = "${application.matching.offer-expiry-scan-delay-ms:5000}")
    public void expireTimedOutOffers() {
        List<UUID> expiredOfferIds = rideOfferRepository
                .findTop100ByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(
                        RideOfferStatus.PENDING,
                        LocalDateTime.now()
                )
                .stream()
                .map(offer -> offer.getId())
                .toList();

        for (UUID offerId : expiredOfferIds) {
            try {
                rideMatchingService.expireOfferIfPending(offerId);
            } catch (RuntimeException exception) {
                logger.warn("Could not expire ride offer {}", offerId, exception);
            }
        }
    }
}
