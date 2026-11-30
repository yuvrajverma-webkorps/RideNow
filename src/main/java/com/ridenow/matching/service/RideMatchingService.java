package com.ridenow.matching.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.repository.DriverProfileRepository;
import com.ridenow.matching.dto.NearbyDriverResponse;
import com.ridenow.matching.dto.RideOfferResponse;
import com.ridenow.ride.dto.RideResponseDTO;
import com.ridenow.matching.entity.RideOffer;
import com.ridenow.matching.enums.RideOfferStatus;
import com.ridenow.matching.event.RideRematchRequestedEvent;
import com.ridenow.matching.repository.RideOfferRepository;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.ride.service.RideStatusHistoryService;
import com.ridenow.user.enums.UserRole;

import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class RideMatchingService {

    private static final int OFFER_TIMEOUT_SECONDS = 300;

    private final RideRepository rideRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final RideOfferRepository rideOfferRepository;
    private final NearbyDriverService nearbyDriverService;
    private final RideStatusHistoryService rideStatusHistoryService;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher eventPublisher;

    public RideMatchingService(
            RideRepository rideRepository,
            DriverProfileRepository driverProfileRepository,
            RideOfferRepository rideOfferRepository,
            NearbyDriverService nearbyDriverService,
            RideStatusHistoryService rideStatusHistoryService,
            EntityManager entityManager,
            ApplicationEventPublisher eventPublisher) {

        this.rideRepository = rideRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.rideOfferRepository = rideOfferRepository;
        this.nearbyDriverService = nearbyDriverService;
        this.rideStatusHistoryService = rideStatusHistoryService;
        this.entityManager = entityManager;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public RideOfferResponse findAndOfferDriver(
            UUID passengerId,
            UUID rideId) {

        Ride ride = rideRepository.findByIdForUpdate(rideId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride not found"
                ));

        if (!ride.getPassenger().getId().equals(passengerId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Ride not found"
            );
        }

        if (ride.getStatus() != RideStatus.REQUESTED
                && ride.getStatus() != RideStatus.MATCHING
                && ride.getStatus() != RideStatus.NO_DRIVER_AVAILABLE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ride cannot be matched in its current status"
            );
        }

        rideStatusHistoryService.transition(
                ride,
                RideStatus.MATCHING,
                passengerId
        );

        Map<UUID, NearbyDriverResponse> candidatesById = new LinkedHashMap<>();
        for (double radiusKm : List.of(5.0, 10.0, 20.0, 50.0, 100.0)) {
            nearbyDriverService.findNearbyDrivers(
                            ride.getPickupLatitude(),
                            ride.getPickupLongitude(),
                            radiusKm
                    )
                    .forEach(candidate -> candidatesById.putIfAbsent(
                            candidate.getDriverId(), candidate));
        }
        List<NearbyDriverResponse> nearbyDrivers = candidatesById.values().stream()
                .sorted((first, second) -> first.getDistanceInKm()
                        .compareTo(second.getDistanceInKm()))
                .toList();

        for (NearbyDriverResponse candidate : nearbyDrivers) {

            UUID driverId = candidate.getDriverId();

            // Reserve only if the driver is still AVAILABLE.
            int reserved = driverProfileRepository.updateAvailabilityIfCurrent(
                    driverId,
                    DriverAvailabilityStatus.AVAILABLE,
                    DriverAvailabilityStatus.RESERVED
            );

            if (reserved == 0) {
                continue;
            }

            DriverProfile driver = driverProfileRepository.findById(driverId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Driver profile not found"
                    ));

            RideOffer offer = new RideOffer();
            offer.setRide(ride);
            offer.setDriver(driver);
            offer.setStatus(RideOfferStatus.PENDING);
            offer.setExpiresAt(
                    LocalDateTime.now().plusSeconds(OFFER_TIMEOUT_SECONDS)
            );

            RideOffer savedOffer = rideOfferRepository.save(offer);

            ride.setDriver(driver);
            rideStatusHistoryService.transition(
                    ride,
                    RideStatus.DRIVER_ASSIGNED,
                    passengerId
            );

            return toResponse(savedOffer);
        }

        ride.setDriver(null);
        rideStatusHistoryService.transition(
                ride,
                RideStatus.NO_DRIVER_AVAILABLE,
                passengerId
        );

        return null;
    }

    @Transactional
    public RideOfferResponse acceptOffer(UUID userId, UUID offerId) {

        DriverProfile driver = getDriver(userId);

        RideOffer offer = rideOfferRepository
                .findByIdAndDriverId(offerId, driver.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride offer not found"
                ));

        Ride ride = rideRepository.findByIdForUpdate(
                offer.getRide().getId()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Ride not found"
        ));

        entityManager.refresh(offer);

        if (offer.getStatus() != RideOfferStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This offer is no longer pending"
            );
        }

        if (offer.getExpiresAt().isBefore(LocalDateTime.now())) {
            expireOffer(offer, ride, userId);
            return toResponse(rideOfferRepository.save(offer));
        }

        if (ride.getStatus() != RideStatus.DRIVER_ASSIGNED
                || ride.getDriver() == null
                || !ride.getDriver().getId().equals(driver.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This driver is no longer assigned to the ride"
            );
        }

        offer.setStatus(RideOfferStatus.ACCEPTED);
        rideStatusHistoryService.transition(
                ride,
                RideStatus.ACCEPTED,
                userId
        );

        return toResponse(rideOfferRepository.save(offer));
    }

    @Transactional
    public RideOfferResponse rejectOffer(UUID userId, UUID offerId) {

        DriverProfile driver = getDriver(userId);

        RideOffer offer = rideOfferRepository
                .findByIdAndDriverId(offerId, driver.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Ride offer not found"
                ));

        Ride ride = rideRepository.findByIdForUpdate(
                offer.getRide().getId()
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Ride not found"
        ));

        entityManager.refresh(offer);

        if (offer.getStatus() != RideOfferStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This offer is no longer pending"
            );
        }

        offer.setStatus(RideOfferStatus.REJECTED);

        if (ride.getStatus() == RideStatus.DRIVER_ASSIGNED
                && ride.getDriver() != null
                && ride.getDriver().getId().equals(driver.getId())) {

            driverProfileRepository.updateAvailabilityIfCurrent(
                    driver.getId(),
                    DriverAvailabilityStatus.RESERVED,
                    DriverAvailabilityStatus.AVAILABLE
            );
            ride.setDriver(null);
            rideStatusHistoryService.transition(
                    ride,
                    RideStatus.MATCHING,
                    userId
            );
            requestRematch(ride);
        }

        return toResponse(rideOfferRepository.save(offer));
    }

    @Transactional
    public void expireOfferIfPending(UUID offerId) {
        UUID rideId = rideOfferRepository.findRideIdByOfferId(offerId)
                .orElse(null);
        if (rideId == null) {
            return;
        }

        Ride ride = rideRepository.findByIdForUpdate(rideId)
                .orElse(null);
        if (ride == null) {
            return;
        }

        RideOffer offer = rideOfferRepository.findByIdForUpdate(offerId)
                .orElse(null);
        if (offer == null
                || offer.getStatus() != RideOfferStatus.PENDING
                || offer.getExpiresAt().isAfter(LocalDateTime.now())) {
            return;
        }

        expireOffer(offer, ride, null);
    }

    private void expireOffer(RideOffer offer, Ride ride, UUID changedById) {
        offer.setStatus(RideOfferStatus.EXPIRED);

        boolean isCurrentAssignment = ride.getStatus() == RideStatus.DRIVER_ASSIGNED
                && ride.getDriver() != null
                && ride.getDriver().getId().equals(offer.getDriver().getId());

        if (isCurrentAssignment) {
            driverProfileRepository.updateAvailabilityIfCurrent(
                    offer.getDriver().getId(),
                    DriverAvailabilityStatus.RESERVED,
                    DriverAvailabilityStatus.AVAILABLE
            );
            ride.setDriver(null);
            rideStatusHistoryService.transition(
                    ride,
                    RideStatus.MATCHING,
                    changedById
            );
            requestRematch(ride);
        }
    }

    private void requestRematch(Ride ride) {
        eventPublisher.publishEvent(new RideRematchRequestedEvent(
                ride.getPassenger().getId(),
                ride.getId()
        ));
    }

    private DriverProfile getDriver(UUID userId) {
        return driverProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Driver profile not found"
                ));
    }

    private RideOfferResponse toResponse(RideOffer offer) {
        return new RideOfferResponse(
                offer.getId(),
                offer.getRide().getId(),
                offer.getDriver().getId(),
                offer.getStatus(),
                offer.getExpiresAt()
        );
    }

    @Transactional(readOnly = true)
    public List<RideOfferResponse> getPendingOffers(UUID userId) {

        DriverProfile driver = getDriver(userId);

        return rideOfferRepository.findByDriverIdAndStatus(
                        driver.getId(),
                        RideOfferStatus.PENDING
                )
                .stream()
                .filter(offer -> offer.getExpiresAt().isAfter(LocalDateTime.now()))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RideResponseDTO getPendingOfferRide(UUID userId, UUID offerId) {
        DriverProfile driver = getDriver(userId);
        RideOffer offer = rideOfferRepository.findByIdAndDriverId(offerId, driver.getId())
                .filter(candidate -> candidate.getStatus() == RideOfferStatus.PENDING
                        && candidate.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Pending ride offer not found"));
        Ride ride = offer.getRide();
        RideResponseDTO response = new RideResponseDTO();
        response.setRideId(ride.getId());
        response.setPassengerId(ride.getPassenger().getId());
        response.setDriverId(driver.getId());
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
}
