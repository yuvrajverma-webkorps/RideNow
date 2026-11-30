package com.ridenow.matching.service;

import com.ridenow.matching.entity.RideOffer;
import com.ridenow.matching.enums.RideOfferStatus;
import com.ridenow.matching.repository.RideOfferRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RideOfferExpirySchedulerTest {
    @Test
    void passesExpiredPendingOfferIdsToMatchingService() {
        RideOfferRepository offers = mock(RideOfferRepository.class);
        RideMatchingService matching = mock(RideMatchingService.class);
        RideOffer first = offer(), second = offer();
        when(offers.findTop100ByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(eq(RideOfferStatus.PENDING),
                any())).thenReturn(List.of(first, second));
        new RideOfferExpiryScheduler(offers, matching).expireTimedOutOffers();
        verify(matching).expireOfferIfPending(first.getId());
        verify(matching).expireOfferIfPending(second.getId());
    }

    @Test
    void continuesScanningWhenOneOfferExpiresWithAnError() {
        RideOfferRepository offers = mock(RideOfferRepository.class);
        RideMatchingService matching = mock(RideMatchingService.class);
        RideOffer first = offer(), second = offer();
        when(offers.findTop100ByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(eq(RideOfferStatus.PENDING),
                any())).thenReturn(List.of(first, second));
        doThrow(new RuntimeException("transient")).when(matching).expireOfferIfPending(first.getId());
        new RideOfferExpiryScheduler(offers, matching).expireTimedOutOffers();
        verify(matching).expireOfferIfPending(second.getId());
    }

    private RideOffer offer() {
        RideOffer offer = new RideOffer();
        offer.generateId();
        return offer;
    }
}
