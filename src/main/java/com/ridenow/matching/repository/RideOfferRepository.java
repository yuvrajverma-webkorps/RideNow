package com.ridenow.matching.repository;

import com.ridenow.matching.entity.RideOffer;
import com.ridenow.matching.enums.RideOfferStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RideOfferRepository
        extends JpaRepository<RideOffer, UUID> {

    Optional<RideOffer> findByIdAndDriverId(
            UUID offerId,
            UUID driverId
    );

    boolean existsByRideIdAndDriverId(
            UUID rideId,
            UUID driverId
    );

    Optional<RideOffer> findByRideIdAndStatus(
            UUID rideId,
            RideOfferStatus status
    );

    List<RideOffer> findByDriverIdAndStatus(
            UUID driverId,
            RideOfferStatus status
    );

    List<RideOffer> findTop100ByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(
            RideOfferStatus status,
            LocalDateTime expiresAt
    );

    @Query("SELECT o.ride.id FROM RideOffer o WHERE o.id = :offerId")
    Optional<UUID> findRideIdByOfferId(@Param("offerId") UUID offerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM RideOffer o WHERE o.id = :offerId")
    Optional<RideOffer> findByIdForUpdate(@Param("offerId") UUID offerId);
}
