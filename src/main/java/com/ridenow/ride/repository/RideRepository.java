package com.ridenow.ride.repository;

import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface RideRepository extends JpaRepository<Ride, UUID> {

    Optional<Ride> findByIdAndPassengerId(UUID rideId, UUID passengerId);

    @Query("""
            SELECT r FROM Ride r
            JOIN r.driver d
            WHERE r.id = :rideId AND d.user.id = :driverUserId
            """)
    Optional<Ride> findByIdAndDriverUserId(
            @Param("rideId") UUID rideId,
            @Param("driverUserId") UUID driverUserId
    );

    Optional<Ride> findByPassengerIdAndIdempotencyKey(UUID passengerId, String idempotencyKey);

    Page<Ride> findByPassengerIdAndHiddenFromPassengerFalse(UUID passengerId, Pageable pageable);

    Optional<Ride> findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(
            UUID driverId,
            Collection<RideStatus> statuses
    );

    @Query("""
            SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END
            FROM Ride r
            LEFT JOIN r.driver d
            WHERE r.id = :rideId
              AND (r.passenger.id = :userId OR d.user.id = :userId)
            """)
    boolean isRideParticipant(
            @Param("rideId") UUID rideId,
            @Param("userId") UUID userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Ride r WHERE r.id = :rideId")
    Optional<Ride> findByIdForUpdate(@Param("rideId") UUID rideId);

}
