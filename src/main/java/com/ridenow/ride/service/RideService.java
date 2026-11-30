package com.ridenow.ride.service;

import com.ridenow.fare.service.FareCalculationService;
import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.ride.dto.RideRequestDTO;
import com.ridenow.ride.dto.RideResponseDTO;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.List;

@Service
public class RideService {

    private final RideRepository rideRepository;
    private final UserRepository userRepository;
    private final FareCalculationService fareCalculationService;
    private final RideStatusHistoryService rideStatusHistoryService;
    private final DriverProfileRepository driverProfileRepository;

    public RideService(
            RideRepository rideRepository,
            UserRepository userRepository,
            FareCalculationService fareCalculationService,
            RideStatusHistoryService rideStatusHistoryService,
            DriverProfileRepository driverProfileRepository) {

        this.rideRepository = rideRepository;
        this.userRepository = userRepository;
        this.fareCalculationService = fareCalculationService;
        this.rideStatusHistoryService = rideStatusHistoryService;
        this.driverProfileRepository = driverProfileRepository;
    }

    @Transactional
    public RideResponseDTO requestRide(UUID passengerId, RideRequestDTO request, String idempotencyKey) {

        if (idempotencyKey != null) {
            idempotencyKey = idempotencyKey.trim();
            if (idempotencyKey.isEmpty() || idempotencyKey.length() > 64) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Idempotency-Key must contain 1 to 64 characters");
            }
        }

        // 1. Find passenger
        User passenger = userRepository.findByIdForUpdate(passengerId)
                .orElseThrow(() -> new IllegalArgumentException("Passenger not found"));

        // 2. Verify role
        if (passenger.getUserRole() != UserRole.PASSENGER) {
            throw new IllegalArgumentException("Only passengers can request rides");
        }

        // 3. Verify account is active
        if (passenger.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Passenger account is not active");
        }

        if (idempotencyKey != null) {
            var previousRequest = rideRepository.findByPassengerIdAndIdempotencyKey(
                    passengerId, idempotencyKey);
            if (previousRequest.isPresent()) {
                Ride existingRide = previousRequest.get();
                if (!sameRequest(existingRide, request)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key was already used for a different ride request");
                }
                return mapToResponse(existingRide);
            }
        }

        // 4. Calculate fare on the server
        BigDecimal fare = fareCalculationService.calculateFare(
                request.getEstimatedDistanceKm(),
                BigDecimal.valueOf(request.getEstimatedDurationMinutes()),
                request.getVehicleCategory().name()
        );

        // 5. Create ride
        Ride ride = new Ride();

        ride.setPassenger(passenger);
        ride.setIdempotencyKey(idempotencyKey);
        ride.setVehicleCategory(request.getVehicleCategory());

        ride.setPickupAddress(request.getPickupAddress());
        ride.setPickupLatitude(request.getPickupLatitude());
        ride.setPickupLongitude(request.getPickupLongitude());

        ride.setDestinationAddress(request.getDestinationAddress());
        ride.setDestinationLatitude(request.getDestinationLatitude());
        ride.setDestinationLongitude(request.getDestinationLongitude());

        ride.setEstimatedDistanceKm(request.getEstimatedDistanceKm());
        ride.setEstimatedDurationMinutes(request.getEstimatedDurationMinutes());
        ride.setEstimatedFare(fare);

        // Save the initial REQUESTED state and its first history entry.
        // A new Ride defaults to REQUESTED; clear it so transition() persists it
        // and records the initial status instead of treating it as a no-op.
        ride.setStatus(null);
        Ride savedRide = rideStatusHistoryService.transition(
                ride,
                RideStatus.REQUESTED,
                passengerId
        );

        // 7. Return response
        return mapToResponse(savedRide);
    }

    private boolean sameRequest(Ride ride, RideRequestDTO request) {
        return ride.getVehicleCategory() == request.getVehicleCategory()
                && java.util.Objects.equals(ride.getPickupAddress(), request.getPickupAddress())
                && sameNumber(ride.getPickupLatitude(), request.getPickupLatitude())
                && sameNumber(ride.getPickupLongitude(), request.getPickupLongitude())
                && java.util.Objects.equals(ride.getDestinationAddress(), request.getDestinationAddress())
                && sameNumber(ride.getDestinationLatitude(), request.getDestinationLatitude())
                && sameNumber(ride.getDestinationLongitude(), request.getDestinationLongitude())
                && sameNumber(ride.getEstimatedDistanceKm(), request.getEstimatedDistanceKm())
                && java.util.Objects.equals(ride.getEstimatedDurationMinutes(), request.getEstimatedDurationMinutes());
    }

    private boolean sameNumber(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : second != null && first.compareTo(second) == 0;
    }

    private RideResponseDTO mapToResponse(Ride ride) {

        RideResponseDTO response = new RideResponseDTO();

        response.setRideId(ride.getId());
        response.setPassengerId(ride.getPassenger().getId());

        response.setDriverId(
                ride.getDriver() != null ? ride.getDriver().getId() : null
        );

        response.setVehicleCategory(ride.getVehicleCategory());

        response.setPickupAddress(ride.getPickupAddress());
        response.setPickupLatitude(ride.getPickupLatitude());
        response.setPickupLongitude(ride.getPickupLongitude());

        response.setDestinationAddress(ride.getDestinationAddress());
        response.setDestinationLatitude(ride.getDestinationLatitude());
        response.setDestinationLongitude(ride.getDestinationLongitude());

        response.setEstimatedDistanceKm(ride.getEstimatedDistanceKm());
        response.setEstimatedDurationMinutes(ride.getEstimatedDurationMinutes());
        response.setEstimatedFare(ride.getEstimatedFare());

        response.setStatus(ride.getStatus());
        response.setCreatedAt(ride.getCreatedAt());

        return response;
    }
    @Transactional(readOnly = true)
    public RideResponseDTO getRideById(UUID passengerId, UUID rideId) {

        Ride ride = rideRepository.findByIdAndPassengerId(rideId, passengerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride not found"
                ));

        return mapToResponse(ride);
    }


    @Transactional(readOnly = true)
    public Page<RideResponseDTO> getPassengerRides(
            UUID passengerId,
            int page,
            int size) {

        if (page < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page number cannot be negative"
            );
        }

        if (size < 1 || size > 50) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and 50"
            );
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        return rideRepository.findByPassengerIdAndHiddenFromPassengerFalse(passengerId, pageable)
                .map(this::mapToResponse);
    }

    @Transactional
    public RideResponseDTO updateUnmatchedRide(UUID passengerId, UUID rideId, RideRequestDTO request) {
        Ride ride = rideRepository.findByIdForUpdate(rideId)
                .filter(candidate -> candidate.getPassenger().getId().equals(passengerId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ride not found"));

        if (ride.getDriver() != null
                || (ride.getStatus() != RideStatus.REQUESTED
                && ride.getStatus() != RideStatus.NO_DRIVER_AVAILABLE)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only a ride without an assigned driver can be edited");
        }

        BigDecimal fare = fareCalculationService.calculateFare(
                request.getEstimatedDistanceKm(),
                BigDecimal.valueOf(request.getEstimatedDurationMinutes()),
                request.getVehicleCategory().name());
        ride.setPickupAddress(request.getPickupAddress());
        ride.setPickupLatitude(request.getPickupLatitude());
        ride.setPickupLongitude(request.getPickupLongitude());
        ride.setDestinationAddress(request.getDestinationAddress());
        ride.setDestinationLatitude(request.getDestinationLatitude());
        ride.setDestinationLongitude(request.getDestinationLongitude());
        ride.setEstimatedDistanceKm(request.getEstimatedDistanceKm());
        ride.setEstimatedDurationMinutes(request.getEstimatedDurationMinutes());
        ride.setEstimatedFare(fare);
        ride.setVehicleCategory(request.getVehicleCategory());

        if (ride.getStatus() == RideStatus.NO_DRIVER_AVAILABLE) {
            rideStatusHistoryService.transition(ride, RideStatus.REQUESTED, passengerId);
        }
        return mapToResponse(rideRepository.save(ride));
    }

    @Transactional
    public void hideCompletedRide(UUID passengerId, UUID rideId) {
        Ride ride = rideRepository.findByIdForUpdate(rideId)
                .filter(candidate -> candidate.getPassenger().getId().equals(passengerId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ride not found"));
        boolean canHide = ride.getStatus() == RideStatus.COMPLETED
                || ride.getStatus() == RideStatus.CANCELLED_BY_PASSENGER
                || ride.getStatus() == RideStatus.CANCELLED_BY_DRIVER
                || ride.getStatus() == RideStatus.NO_DRIVER_AVAILABLE;
        if (!canHide) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cancel or finish this ride before removing it from your history");
        }
        ride.setHiddenFromPassenger(true);
        rideRepository.save(ride);
    }

    @Transactional(readOnly = true)
    public RideResponseDTO getAssignedRide(UUID userId, UUID rideId) {
        DriverProfile driver = driverProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Driver profile not found"));
        Ride ride = rideRepository.findById(rideId)
                .filter(candidate -> candidate.getDriver() != null
                        && candidate.getDriver().getId().equals(driver.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ride not found"));
        return mapToResponse(ride);
    }

    @Transactional(readOnly = true)
    public RideResponseDTO getActiveDriverRide(UUID userId) {
        DriverProfile driver = driverProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Driver profile not found"));
        List<RideStatus> activeStatuses = List.of(
                RideStatus.DRIVER_ASSIGNED, RideStatus.ACCEPTED,
                RideStatus.DRIVER_ARRIVING, RideStatus.IN_PROGRESS);
        return rideRepository.findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(
                        driver.getId(), activeStatuses)
                .map(this::mapToResponse)
                .orElse(null);
    }
}
