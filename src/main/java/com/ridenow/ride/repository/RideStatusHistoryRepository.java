
package com.ridenow.ride.repository;

import com.ridenow.ride.entity.RideStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RideStatusHistoryRepository
        extends JpaRepository<RideStatusHistory, UUID> {

    List<RideStatusHistory> findByRideIdOrderByChangedAtAsc(UUID rideId);
}
