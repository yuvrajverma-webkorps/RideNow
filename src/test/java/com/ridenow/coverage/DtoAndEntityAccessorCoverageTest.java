package com.ridenow.coverage;

import com.ridenow.admin.dto.AdminRideResponse;
import com.ridenow.admin.dto.AdminUserResponse;
import com.ridenow.admin.dto.DriverVerificationResponse;
import com.ridenow.driver.dto.DriverRegistrationResponse;
import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import com.ridenow.fare.dto.FareCalculationResponse;
import com.ridenow.location.dto.DriverLocationResponse;
import com.ridenow.location.dto.DriverLocationUpdateRequest;
import com.ridenow.location.dto.PassengerLocationResponse;
import com.ridenow.location.dto.PassengerLocationUpdateRequest;
import com.ridenow.matching.dto.DriverOfferActionRequest;
import com.ridenow.matching.dto.RideOfferResponse;
import com.ridenow.matching.enums.RideOfferStatus;
import com.ridenow.notification.dto.RideLocationUpdateMessage;
import com.ridenow.notification.dto.RideStatusUpdateMessage;
import com.ridenow.ride.dto.RideResponseDTO;
import com.ridenow.ride.dto.RideStatusHistoryResponse;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.entity.RideStatusHistory;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.user.dto.PassengerRegistrationResponse;
import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.vehicle.entity.Vehicle;
import com.ridenow.vehicle.enums.VehicleCategory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DtoAndEntityAccessorCoverageTest {
    @Test
    void requestAndResponseDtoPropertiesRoundTrip() {
        FareCalculationResponse fare = new FareCalculationResponse(BigDecimal.ONE,
                BigDecimal.TEN,
                "ECONOMY",
                BigDecimal.valueOf(50));
        assertEquals(BigDecimal.ONE, fare.getDistanceInKm());
        assertEquals(BigDecimal.TEN, fare.getDurationInMinutes());
        assertEquals("ECONOMY", fare.getVehicleCategory());
        assertEquals(BigDecimal.valueOf(50), fare.getEstimatedFare());
        DriverLocationUpdateRequest dl = new DriverLocationUpdateRequest();
        dl.setLatitude(BigDecimal.ONE);
        dl.setLongitude(BigDecimal.TEN);
        assertEquals(BigDecimal.ONE, dl.getLatitude());
        assertEquals(BigDecimal.TEN, dl.getLongitude());
        PassengerLocationUpdateRequest pl = new PassengerLocationUpdateRequest();
        pl.setLatitude(BigDecimal.ONE);
        pl.setLongitude(BigDecimal.TEN);
        assertEquals(BigDecimal.ONE, pl.getLatitude());
        assertEquals(BigDecimal.TEN, pl.getLongitude());
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        DriverLocationResponse dr = new DriverLocationResponse(id, BigDecimal.ONE, BigDecimal.TEN, now);
        assertEquals(id, dr.getDriverId());
        assertEquals(BigDecimal.ONE, dr.getLatitude());
        assertEquals(BigDecimal.TEN, dr.getLongitude());
        assertEquals(now, dr.getUpdatedAt());
        PassengerLocationResponse pr = new PassengerLocationResponse(id, BigDecimal.ONE, BigDecimal.TEN, now);
        assertEquals(id, pr.rideId());
        assertEquals(now, pr.updatedAt());
        RideStatusHistoryResponse hr = new RideStatusHistoryResponse(id,
                RideStatus.REQUESTED,
                RideStatus.ACCEPTED,
                id,
                now);
        assertEquals(id, hr.getRideId());
        assertEquals(RideStatus.REQUESTED, hr.getPreviousStatus());
        assertEquals(RideStatus.ACCEPTED, hr.getNewStatus());
        assertEquals(id, hr.getChangedBy());
        assertEquals(now, hr.getChangedAt());
        RideResponseDTO ride = new RideResponseDTO();
        ride.setRideId(id);
        ride.setPassengerId(id);
        ride.setDriverId(id);
        ride.setVehicleCategory(VehicleCategory.XL);
        ride.setPickupAddress("p");
        ride.setPickupLatitude(BigDecimal.ONE);
        ride.setPickupLongitude(BigDecimal.TEN);
        ride.setDestinationAddress("d");
        ride.setDestinationLatitude(BigDecimal.TEN);
        ride.setDestinationLongitude(BigDecimal.ONE);
        ride.setEstimatedDistanceKm(BigDecimal.TEN);
        ride.setEstimatedDurationMinutes(3);
        ride.setEstimatedFare(BigDecimal.ONE);
        ride.setStatus(RideStatus.ACCEPTED);
        ride.setCreatedAt(LocalDateTime.now());
        assertEquals(id, ride.getRideId());
        assertEquals(id, ride.getPassengerId());
        assertEquals(id, ride.getDriverId());
        assertEquals(VehicleCategory.XL, ride.getVehicleCategory());
        assertEquals("p", ride.getPickupAddress());
        assertEquals(BigDecimal.ONE, ride.getPickupLatitude());
        assertEquals(BigDecimal.TEN, ride.getPickupLongitude());
        assertEquals("d", ride.getDestinationAddress());
        assertEquals(BigDecimal.TEN, ride.getDestinationLatitude());
        assertEquals(BigDecimal.ONE, ride.getDestinationLongitude());
        assertEquals(BigDecimal.TEN, ride.getEstimatedDistanceKm());
        assertEquals(3, ride.getEstimatedDurationMinutes());
        assertEquals(BigDecimal.ONE, ride.getEstimatedFare());
        assertEquals(RideStatus.ACCEPTED, ride.getStatus());
        assertNotNull(ride.getCreatedAt());
    }

    @Test
    void immutableResponsesExposeAllProperties() {
        UUID id = UUID.randomUUID();
        LocalDateTime time = LocalDateTime.now();
        DriverVerificationResponse verification = new DriverVerificationResponse(id,
                id,
                "N",
                "e",
                "p",
                "l",
                DriverVerificationStatus.APPROVED,
                time);
        assertEquals(id, verification.getDriverId());
        assertEquals(id, verification.getUserId());
        assertEquals("N", verification.getFullName());
        assertEquals("e", verification.getEmail());
        assertEquals("p", verification.getPhoneNumber());
        assertEquals("l", verification.getLicenseNumber());
        assertEquals(DriverVerificationStatus.APPROVED, verification.getVerificationStatus());
        assertEquals(time, verification.getCreatedAt());
        AdminUserResponse adminUser = new AdminUserResponse(id,
                "e",
                UserRole.ADMIN,
                AccountStatus.ACTIVE,
                "N",
                "p",
                time);
        assertEquals(id, adminUser.id());
        assertEquals("e", adminUser.email());
        assertEquals(UserRole.ADMIN, adminUser.role());
        assertEquals(AccountStatus.ACTIVE, adminUser.accountStatus());
        assertEquals("N", adminUser.fullName());
        assertEquals("p", adminUser.phoneNumber());
        assertEquals(time, adminUser.createdAt());
        AdminRideResponse adminRide = new AdminRideResponse(id, id, null, RideStatus.COMPLETED, BigDecimal.TEN, time);
        assertEquals(id, adminRide.rideId());
        assertEquals(id, adminRide.passengerId());
        assertNull(adminRide.driverId());
        assertEquals(RideStatus.COMPLETED, adminRide.status());
        assertEquals(BigDecimal.TEN, adminRide.estimatedFare());
        assertEquals(time, adminRide.createdAt());
        RideOfferResponse offer = new RideOfferResponse(id, id, id, RideOfferStatus.ACCEPTED, time);
        assertEquals(id, offer.getOfferId());
        assertEquals(id, offer.getRideId());
        assertEquals(id, offer.getDriverId());
        assertEquals(RideOfferStatus.ACCEPTED, offer.getStatus());
        assertEquals(time, offer.getExpiresAt());
        DriverRegistrationResponse registration = new DriverRegistrationResponse(id,
                id,
                id,
                "e",
                "N",
                DriverVerificationStatus.PENDING);
        assertEquals(id, registration.getUserId());
        assertEquals(id, registration.getDriverId());
        assertEquals(id, registration.getVehicleId());
        assertEquals("e", registration.getEmail());
        assertEquals("N", registration.getFullName());
        assertEquals(DriverVerificationStatus.PENDING, registration.getVerificationStatus());
        PassengerRegistrationResponse passenger = new PassengerRegistrationResponse(id, "e", UserRole.PASSENGER);
        assertEquals(id, passenger.getId());
        assertEquals("e", passenger.getEmail());
        assertEquals(UserRole.PASSENGER, passenger.getUserRole());
        RideStatusUpdateMessage status = new RideStatusUpdateMessage(id,
                RideStatus.REQUESTED,
                RideStatus.ACCEPTED,
                id,
                Instant.now());
        assertEquals("STATUS", status.getType());
        assertEquals(id, status.getRideId());
        assertEquals(RideStatus.REQUESTED, status.getPreviousStatus());
        assertEquals(RideStatus.ACCEPTED, status.getNewStatus());
        assertEquals(id, status.getChangedBy());
        assertNotNull(status.getChangedAt());
        RideLocationUpdateMessage location = new RideLocationUpdateMessage(id,
                id,
                BigDecimal.ONE,
                BigDecimal.TEN,
                Instant.now());
        assertEquals("LOCATION", location.getType());
        assertEquals(id, location.getRideId());
        assertEquals(id, location.getDriverId());
        assertEquals(BigDecimal.ONE, location.getLatitude());
        assertEquals(BigDecimal.TEN, location.getLongitude());
        assertNotNull(location.getUpdatedAt());
        DriverOfferActionRequest action = new DriverOfferActionRequest();
        assertNotNull(action);
    }

    @Test
    void entitiesGenerateIdsAndExposeState() {
        User user = new User();
        user.setEmail("e");
        user.setFullName("N");
        user.setPhoneNumber("P");
        user.setPasswordHash("H");
        user.setUserRole(UserRole.PASSENGER);
        user.setAccountStatus(AccountStatus.BLOCKED);
        user.generateId();
        assertNotNull(user.getId());
        assertEquals("e", user.getEmail());
        assertEquals("N", user.getFullName());
        assertEquals("P", user.getPhoneNumber());
        assertEquals("H", user.getPasswordHash());
        assertEquals(UserRole.PASSENGER, user.getUserRole());
        assertEquals(AccountStatus.BLOCKED, user.getAccountStatus());
        assertNull(user.getCreatedAt());
        DriverProfile driver = new DriverProfile();
        driver.setUser(user);
        driver.setFullName("D");
        driver.setPhoneNumber("P");
        driver.setLicenseNumber("L");
        driver.setVerificationStatus(DriverVerificationStatus.REJECTED);
        driver.setAvailabilityStatus(DriverAvailabilityStatus.ON_TRIP);
        driver.generateId();
        assertNotNull(driver.getId());
        assertSame(user, driver.getUser());
        assertEquals("D", driver.getFullName());
        assertEquals("P", driver.getPhoneNumber());
        assertEquals("L", driver.getLicenseNumber());
        assertEquals(DriverVerificationStatus.REJECTED, driver.getVerificationStatus());
        assertEquals(DriverAvailabilityStatus.ON_TRIP, driver.getAvailabilityStatus());
        assertNull(driver.getCreatedAt());
        Vehicle vehicle = new Vehicle();
        vehicle.setDriver(driver);
        vehicle.setMake("M");
        vehicle.setModel("M");
        vehicle.setColor("C");
        vehicle.setLicensePlate("P");
        vehicle.setVehicleCategory(VehicleCategory.PREMIUM);
        vehicle.generateId();
        assertNotNull(vehicle.getId());
        assertSame(driver, vehicle.getDriver());
        assertEquals("M", vehicle.getMake());
        assertEquals("M", vehicle.getModel());
        assertEquals("C", vehicle.getColor());
        assertEquals("P", vehicle.getLicensePlate());
        assertEquals(VehicleCategory.PREMIUM, vehicle.getVehicleCategory());
        assertNull(vehicle.getCreatedAt());
        Ride ride = new Ride();
        ride.setPassenger(user);
        ride.setDriver(driver);
        ride.setVehicleCategory(VehicleCategory.ECONOMY);
        ride.setPickupAddress("p");
        ride.setPickupLatitude(BigDecimal.ONE);
        ride.setPickupLongitude(BigDecimal.TEN);
        ride.setDestinationAddress("d");
        ride.setDestinationLatitude(BigDecimal.TEN);
        ride.setDestinationLongitude(BigDecimal.ONE);
        ride.setEstimatedDistanceKm(BigDecimal.TEN);
        ride.setEstimatedDurationMinutes(2);
        ride.setEstimatedFare(BigDecimal.ONE);
        ride.setIdempotencyKey("k");
        ride.setHiddenFromPassenger(true);
        ride.setStatus(RideStatus.COMPLETED);
        ride.generateId();
        assertNotNull(ride.getId());
        assertSame(user, ride.getPassenger());
        assertSame(driver, ride.getDriver());
        assertEquals(VehicleCategory.ECONOMY, ride.getVehicleCategory());
        assertTrue(ride.isHiddenFromPassenger());
        assertEquals(RideStatus.COMPLETED, ride.getStatus());
        assertNull(ride.getCreatedAt());
        assertNull(ride.getUpdatedAt());
        RideStatusHistory history = new RideStatusHistory();
        history.setRide(ride);
        history.setPreviousStatus(RideStatus.ACCEPTED);
        history.setNewStatus(RideStatus.COMPLETED);
        history.setChangedBy(user);
        history.prePersist();
        assertNotNull(history.getId());
        assertSame(ride, history.getRide());
        assertEquals(RideStatus.ACCEPTED, history.getPreviousStatus());
        assertEquals(RideStatus.COMPLETED, history.getNewStatus());
        assertSame(user, history.getChangedBy());
        assertNotNull(history.getChangedAt());
    }
}
