
package com.ridenow.ride.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.ride.dto.RideStatusHistoryResponse;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.ride.repository.RideStatusHistoryRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class RideLifecycleService {

    private final RideRepository rideRepository;
    private final RideStatusHistoryRepository historyRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final RideStatusHistoryService rideStatusHistoryService;

    public RideLifecycleService(
            RideRepository rideRepository,
            RideStatusHistoryRepository historyRepository,
            DriverProfileRepository driverProfileRepository,
            RideStatusHistoryService rideStatusHistoryService
    ) {
        this.rideRepository = rideRepository;
        this.historyRepository = historyRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.rideStatusHistoryService = rideStatusHistoryService;
    }

    @Transactional
    public void markArriving(UUID userId, UUID rideId) {

        DriverProfile driver = getDriver(userId);
        Ride ride = getLockedRide(rideId);

        verifyAssignedDriver(ride, driver);

        if (ride.getStatus() != RideStatus.ACCEPTED) {
            throw conflict("Only an accepted ride can be marked as arriving");
        }

        changeStatus(ride, RideStatus.DRIVER_ARRIVING, userId);
    }

    @Transactional
    public void startRide(UUID userId, UUID rideId) {

        DriverProfile driver = getDriver(userId);
        Ride ride = getLockedRide(rideId);

        verifyAssignedDriver(ride, driver);

        if (ride.getStatus() != RideStatus.DRIVER_ARRIVING) {
            throw conflict("Driver must be arriving before starting the ride");
        }

        updateDriverAvailability(
                driver.getId(),
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.ON_TRIP
        );

        changeStatus(ride, RideStatus.IN_PROGRESS, userId);
    }

    @Transactional
    public void completeRide(UUID userId, UUID rideId) {

        DriverProfile driver = getDriver(userId);
        Ride ride = getLockedRide(rideId);

        verifyAssignedDriver(ride, driver);

        if (ride.getStatus() != RideStatus.IN_PROGRESS) {
            throw conflict("Only an in-progress ride can be completed");
        }

        updateDriverAvailability(
                driver.getId(),
                DriverAvailabilityStatus.ON_TRIP,
                DriverAvailabilityStatus.AVAILABLE
        );

        changeStatus(ride, RideStatus.COMPLETED, userId);
    }

    @Transactional
    public void cancelByPassenger(UUID userId, UUID rideId) {

        Ride ride = getLockedRide(rideId);

        if (!ride.getPassenger().getId().equals(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot cancel another passenger's ride"
            );
        }

        if (!isCancellable(ride.getStatus())) {
            throw conflict("This ride cannot be cancelled");
        }

        releaseAssignedDriver(ride);

        changeStatus(
                ride,
                RideStatus.CANCELLED_BY_PASSENGER,
                userId
        );
    }

    @Transactional
    public void cancelByDriver(UUID userId, UUID rideId) {

        DriverProfile driver = getDriver(userId);
        Ride ride = getLockedRide(rideId);

        verifyAssignedDriver(ride, driver);

        if (!isCancellable(ride.getStatus())
                || ride.getStatus() == RideStatus.REQUESTED
                || ride.getStatus() == RideStatus.MATCHING
                || ride.getStatus() == RideStatus.NO_DRIVER_AVAILABLE) {
            throw conflict("This ride cannot be cancelled by the driver");
        }

        updateDriverAvailability(
                driver.getId(),
                DriverAvailabilityStatus.RESERVED,
                DriverAvailabilityStatus.AVAILABLE
        );

        changeStatus(
                ride,
                RideStatus.CANCELLED_BY_DRIVER,
                userId
        );
    }

    @Transactional(readOnly = true)
    public List<RideStatusHistoryResponse> getRideHistory(
            UUID userId,
            UUID rideId
    ) {

        Ride ride = rideRepository.findById(rideId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride not found"
                ));

        if (!ride.getPassenger().getId().equals(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot view another passenger's ride history"
            );
        }

        return historyRepository
                .findByRideIdOrderByChangedAtAsc(rideId)
                .stream()
                .map(history -> new RideStatusHistoryResponse(
                        rideId,
                        history.getPreviousStatus(),
                        history.getNewStatus(),
                        history.getChangedBy() == null ? null : history.getChangedBy().getId(),
                        history.getChangedAt()
                ))
                .toList();
    }

    private void changeStatus(
            Ride ride,
            RideStatus newStatus,
            UUID userId
    ) {
        rideStatusHistoryService.transition(ride, newStatus, userId);
    }

    private void releaseAssignedDriver(Ride ride) {

        if (ride.getDriver() != null) {
            updateDriverAvailability(
                    ride.getDriver().getId(),
                    DriverAvailabilityStatus.RESERVED,
                    DriverAvailabilityStatus.AVAILABLE
            );
        }
    }

    private void updateDriverAvailability(
            UUID driverId,
            DriverAvailabilityStatus currentStatus,
            DriverAvailabilityStatus newStatus
    ) {

        int updated = driverProfileRepository.updateAvailabilityIfCurrent(
                driverId,
                currentStatus,
                newStatus
        );

        if (updated != 1) {
            throw conflict(
                    "Driver availability changed. Please refresh and try again"
            );
        }
    }

    private DriverProfile getDriver(UUID userId) {

        return driverProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Driver profile not found"
                ));
    }

    private Ride getLockedRide(UUID rideId) {

        return rideRepository.findByIdForUpdate(rideId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride not found"
                ));
    }

    private void verifyAssignedDriver(
            Ride ride,
            DriverProfile driver
    ) {

        if (ride.getDriver() == null
                || !ride.getDriver().getId().equals(driver.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not the driver assigned to this ride"
            );
        }
    }

    private boolean isCancellable(RideStatus status) {

        return status == RideStatus.REQUESTED
                || status == RideStatus.MATCHING
                || status == RideStatus.DRIVER_ASSIGNED
                || status == RideStatus.ACCEPTED
                || status == RideStatus.DRIVER_ARRIVING;
    }

    private ResponseStatusException conflict(String message) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }
}
