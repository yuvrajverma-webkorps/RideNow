package com.ridenow.controllers;

import com.ridenow.admin.controller.AdminDriverVerificationController;
import com.ridenow.admin.controller.AdminOperationsController;
import com.ridenow.admin.service.AdminDriverVerificationService;
import com.ridenow.admin.service.AdminOperationsService;
import com.ridenow.auth.controller.AuthController;
import com.ridenow.driver.controller.DriverAvailabilityController;
import com.ridenow.driver.controller.DriverProfileController;
import com.ridenow.driver.controller.DriverRegistrationController;
import com.ridenow.driver.controller.DriverRideController;
import com.ridenow.driver.dto.DriverAvailabilityResponse;
import com.ridenow.driver.dto.DriverProfileResponse;
import com.ridenow.driver.dto.DriverRegistrationRequest;
import com.ridenow.driver.dto.DriverRegistrationResponse;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.service.DriverAvailabilityService;
import com.ridenow.driver.service.DriverProfileService;
import com.ridenow.driver.service.DriverRegistrationService;
import com.ridenow.location.controller.DriverLocationController;
import com.ridenow.location.controller.PassengerLocationController;
import com.ridenow.location.controller.RideLocationController;
import com.ridenow.location.dto.DriverLocationResponse;
import com.ridenow.location.dto.DriverLocationUpdateRequest;
import com.ridenow.location.dto.PassengerLocationResponse;
import com.ridenow.location.dto.PassengerLocationUpdateRequest;
import com.ridenow.location.service.DriverLocationService;
import com.ridenow.location.service.PassengerLocationService;
import com.ridenow.matching.controller.NearbyDriverController;
import com.ridenow.matching.controller.RideMatchingController;
import com.ridenow.matching.dto.RideOfferResponse;
import com.ridenow.matching.enums.RideOfferStatus;
import com.ridenow.matching.service.RideMatchingService;
import com.ridenow.ride.controller.RideController;
import com.ridenow.ride.controller.RideLifecycleController;
import com.ridenow.ride.dto.RideRequestDTO;
import com.ridenow.ride.dto.RideResponseDTO;
import com.ridenow.ride.service.RideLifecycleService;
import com.ridenow.ride.service.RideService;
import com.ridenow.user.controller.CurrentUserController;
import com.ridenow.user.controller.PassengerController;
import com.ridenow.user.dto.LoginRequest;
import com.ridenow.user.dto.LoginResponse;
import com.ridenow.user.dto.PassengerProfileUpdateRequest;
import com.ridenow.user.dto.PassengerRegistrationRequest;
import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;
import com.ridenow.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ControllerContractTest {
    private Authentication auth(UUID id) {
        Authentication a = mock(Authentication.class);
        when(a.getName()).thenReturn(id.toString());
        return a;
    }

    @Test
    void authenticationAndPassengerRegistrationDelegateToUserService() {
        UserService users = mock(UserService.class);
        LoginRequest login = new LoginRequest();
        LoginResponse loginResult = new LoginResponse("jwt", "Bearer", 3600);
        when(users.login(login)).thenReturn(loginResult);
        assertEquals(loginResult, new AuthController(users).login(login).getBody());
        verify(users).login(login);
        User passenger = new User();
        passenger.generateId();
        passenger.setEmail("p@example.com");
        passenger.setUserRole(UserRole.PASSENGER);
        when(users.registerPassenger(any())).thenReturn(passenger);
        PassengerRegistrationRequest request = new PassengerRegistrationRequest();
        var response = new PassengerController(users).register(request);
        assertEquals(201, response.getStatusCode().value());
        assertEquals(passenger.getId(), response.getBody().getId());
    }

    @Test
    void currentUserReturnsAndUpdatesOwnProfileOnly() {
        UserRepository users = mock(UserRepository.class);
        UUID id = UUID.randomUUID();
        User user = new User();
        user.generateId();
        user.setEmail("p@example.com");
        user.setUserRole(UserRole.PASSENGER);
        user.setAccountStatus(AccountStatus.ACTIVE);
        when(users.findById(id)).thenReturn(java.util.Optional.of(user));
        when(users.existsByPhoneNumberAndIdNot("555-0100", id)).thenReturn(false);
        when(users.save(user)).thenReturn(user);
        CurrentUserController controller = new CurrentUserController(users);
        assertEquals(user.getId(), controller.getCurrentUser(auth(id)).get("id"));
        PassengerProfileUpdateRequest request = new PassengerProfileUpdateRequest();
        request.setFullName(" Rider ");
        request.setPhoneNumber(" 555-0100 ");
        Map<String, Object> updated = controller.updateCurrentUser(auth(id), request);
        assertEquals("Rider", updated.get("fullName"));
        assertEquals("555-0100", updated.get("phoneNumber"));
        verify(users).save(user);
    }

    @Test
    void currentUserHandlesMissingProfileAndDuplicatePhone() {
        UserRepository users = mock(UserRepository.class);
        UUID id = UUID.randomUUID();
        CurrentUserController controller = new CurrentUserController(users);
        when(users.findById(id)).thenReturn(java.util.Optional.empty());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.getCurrentUser(auth(id)));
        User user = new User();
        user.generateId();
        user.setEmail("p@example.com");
        user.setUserRole(UserRole.PASSENGER);
        user.setAccountStatus(AccountStatus.ACTIVE);
        when(users.findById(id)).thenReturn(java.util.Optional.of(user));
        assertEquals("", controller.getCurrentUser(auth(id)).get("fullName"));
        PassengerProfileUpdateRequest request = new PassengerProfileUpdateRequest();
        request.setFullName("R");
        request.setPhoneNumber("555");
        when(users.existsByPhoneNumberAndIdNot("555", id)).thenReturn(true);
        assertEquals(org.springframework.http.HttpStatus.CONFLICT,
                assertThrows(org.springframework.web.server.ResponseStatusException.class,
                        () -> controller.updateCurrentUser(auth(id), request)).getStatusCode());
        when(users.existsByPhoneNumberAndIdNot("555", id)).thenReturn(false);
        controller.updateCurrentUser(auth(id), request);
        assertEquals("R", user.getFullName());
    }

    @Test
    void driverAvailabilityUsesAuthenticatedUuidAndEnum() {
        DriverAvailabilityService service = mock(DriverAvailabilityService.class);
        UUID id = UUID.randomUUID();
        DriverAvailabilityResponse expected = new DriverAvailabilityResponse(UUID.randomUUID(),
                DriverAvailabilityStatus.AVAILABLE);
        when(service.updateAvailability(id, DriverAvailabilityStatus.AVAILABLE)).thenReturn(expected);
        assertSame(expected,
                new DriverAvailabilityController(service).updateAvailability(Map.of("status", "available"), auth(id)));
    }

    @Test
    void rideControllerUsesPassengerIdentityAndIdempotencyHeader() {
        RideService service = mock(RideService.class);
        UUID id = UUID.randomUUID();
        RideRequestDTO request = new RideRequestDTO();
        RideResponseDTO ride = new RideResponseDTO();
        when(service.requestRide(id, request, "once")).thenReturn(ride);
        var created = new RideController(service).requestRide(request, "once", auth(id));
        assertEquals(201, created.getStatusCode().value());
        assertSame(ride, created.getBody());
        verify(service).requestRide(id, request, "once");
        doNothing().when(service).hideCompletedRide(any(), any());
        assertEquals(204,
                new RideController(service).hideRideFromHistory(UUID.randomUUID(), auth(id)).getStatusCode().value());
    }

    @Test
    void driverRideControllerReturnsNoContentWhenNoActiveRide() {
        RideService service = mock(RideService.class);
        UUID id = UUID.randomUUID();
        when(service.getActiveDriverRide(id)).thenReturn(null);
        assertEquals(204, new DriverRideController(service).getActiveRide(auth(id)).getStatusCode().value());
        RideResponseDTO expected = new RideResponseDTO();
        when(service.getActiveDriverRide(id)).thenReturn(expected);
        assertSame(expected, new DriverRideController(service).getActiveRide(auth(id)).getBody());
        UUID ride = UUID.randomUUID();
        when(service.getAssignedRide(id, ride)).thenReturn(expected);
        assertSame(expected, new DriverRideController(service).getAssignedRide(auth(id), ride).getBody());
    }

    @Test
    void matchingControllerCreatesOfferOrReturnsNoContentAndAcceptsOffer() {
        RideMatchingService service = mock(RideMatchingService.class);
        RideMatchingController controller = new RideMatchingController(service);
        UUID passenger = UUID.randomUUID(), rideId = UUID.randomUUID();
        when(service.findAndOfferDriver(passenger, rideId)).thenReturn(null);
        assertEquals(204, controller.findDriver(rideId, auth(passenger)).getStatusCode().value());
        UUID driver = UUID.randomUUID(), offerId = UUID.randomUUID();
        RideOfferResponse offer = new RideOfferResponse(offerId,
                rideId,
                UUID.randomUUID(),
                RideOfferStatus.ACCEPTED,
                LocalDateTime.now());
        when(service.acceptOffer(driver, offerId)).thenReturn(offer);
        assertSame(offer, controller.acceptOffer(offerId, auth(driver)).getBody());
        verify(service).acceptOffer(driver, offerId);
        when(service.rejectOffer(driver, offerId)).thenReturn(offer);
        assertSame(offer, controller.rejectOffer(offerId, auth(driver)).getBody());
        when(service.getPendingOffers(driver)).thenReturn(List.of(offer));
        assertEquals(1, controller.getPendingOffers(auth(driver)).getBody().size());
        RideResponseDTO rideDetails = new RideResponseDTO();
        when(service.getPendingOfferRide(driver, offerId)).thenReturn(rideDetails);
        assertSame(rideDetails, controller.getPendingOfferRide(offerId, auth(driver)).getBody());
    }

    @Test
    void adminControllersDelegatePagingAndReviewInputs() {
        AdminOperationsService operations = mock(AdminOperationsService.class);
        when(operations.users(1, 15)).thenReturn(new PageImpl<>(List.of()));
        assertTrue(new AdminOperationsController(operations).users(1, 15).getBody().isEmpty());
        AdminDriverVerificationService verification = mock(AdminDriverVerificationService.class);
        when(verification.getPendingDrivers()).thenReturn(List.of());
        assertTrue(new AdminDriverVerificationController(verification).getPendingDrivers().getBody().isEmpty());
        UUID driverId = UUID.randomUUID();
        var request = new com.ridenow.admin.dto.DriverVerificationRequest();
        request.setStatus(com.ridenow.driver.enums.DriverVerificationStatus.APPROVED);
        var expected = new com.ridenow.admin.dto.DriverVerificationResponse(driverId,
                UUID.randomUUID(),
                "Driver",
                "d@example.com",
                "555",
                "L1",
                com.ridenow.driver.enums.DriverVerificationStatus.APPROVED,
                LocalDateTime.now());
        when(verification.updateVerification(driverId, request.getStatus())).thenReturn(expected);
        assertSame(expected,
                new AdminDriverVerificationController(verification).updateVerification(driverId, request).getBody());
    }

    @Test
    void passengerLocationControllerReturnsNoContentWhenDriverHasNoPassengerFix() {
        PassengerLocationService service = mock(PassengerLocationService.class);
        UUID driver = UUID.randomUUID(), ride = UUID.randomUUID();
        when(service.getForAssignedDriver(driver, ride)).thenReturn(null);
        assertEquals(204,
                new PassengerLocationController(service).getPassengerLocationForDriver(ride,
                        auth(driver)).getStatusCode().value());
        when(service.getForAssignedDriver(driver, ride)).thenReturn(new PassengerLocationResponse(ride,
                java.math.BigDecimal.ONE,
                java.math.BigDecimal.TEN,
                Instant.now()));
        assertEquals(200,
                new PassengerLocationController(service).getPassengerLocationForDriver(ride,
                        auth(driver)).getStatusCode().value());
        PassengerLocationUpdateRequest request = new PassengerLocationUpdateRequest();
        PassengerLocationResponse own = new PassengerLocationResponse(ride,
                java.math.BigDecimal.ONE,
                java.math.BigDecimal.TEN,
                Instant.now());
        when(service.updateLocation(driver, ride, request)).thenReturn(own);
        assertSame(own,
                new PassengerLocationController(service).updatePassengerLocation(ride,
                        request,
                        auth(driver)).getBody());
        doNothing().when(service).stopSharing(driver, ride);
        assertEquals(204,
                new PassengerLocationController(service).stopPassengerLocation(ride,
                        auth(driver)).getStatusCode().value());
    }

    @Test
    void nearbyControllerPassesCoordinatesAndRadius() {
        var nearby = mock(com.ridenow.matching.service.NearbyDriverService.class);
        var expected = List.of(new com.ridenow.matching.dto.NearbyDriverResponse(UUID.randomUUID(),
                java.math.BigDecimal.ONE));
        when(nearby.findNearbyDrivers(java.math.BigDecimal.ONE, java.math.BigDecimal.TEN, 8)).thenReturn(expected);
        assertSame(expected,
                new NearbyDriverController(nearby).findNearbyDrivers(java.math.BigDecimal.ONE,
                        java.math.BigDecimal.TEN,
                        8,
                        auth(UUID.randomUUID())).getBody());
    }

    @Test
    void driverLocationAndRideLocationControllersUseAuthenticatedUser() {
        DriverLocationService service = mock(DriverLocationService.class);
        UUID user = UUID.randomUUID(), ride = UUID.randomUUID();
        DriverLocationResponse location = new DriverLocationResponse(UUID.randomUUID(),
                java.math.BigDecimal.ONE,
                java.math.BigDecimal.TEN,
                Instant.now());
        when(service.updateLocation(eq(user), any())).thenReturn(location);
        when(service.getLocation(user)).thenReturn(location);
        when(service.getActiveRideDriverLocation(user, ride)).thenReturn(location);
        DriverLocationController controller = new DriverLocationController(service);
        assertSame(location, controller.updateLocation(new DriverLocationUpdateRequest(), auth(user)).getBody());
        assertSame(location, controller.getLocation(auth(user)).getBody());
        assertSame(location, new RideLocationController(service).getDriverLocation(ride, auth(user)).getBody());
    }

    @Test
    void driverProfileAndRegistrationControllersUseTheirServices() {
        UUID userId = UUID.randomUUID();
        DriverProfileService profiles = mock(DriverProfileService.class);
        DriverProfileResponse profile = new DriverProfileResponse(null, null, null, null, null, null, null, null);
        when(profiles.getCurrentProfile(userId)).thenReturn(profile);
        assertSame(profile, new DriverProfileController(profiles).getCurrentProfile(auth(userId)));
        DriverRegistrationService registrations = mock(DriverRegistrationService.class);
        DriverRegistrationRequest request = new DriverRegistrationRequest();
        DriverRegistrationResponse result = new DriverRegistrationResponse(userId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "driver@example.com",
                "Driver",
                com.ridenow.driver.enums.DriverVerificationStatus.PENDING);
        when(registrations.registerDriver(request)).thenReturn(result);
        var response = new DriverRegistrationController(registrations).registerDriver(request);
        assertEquals(201, response.getStatusCode().value());
        assertSame(result, response.getBody());
    }

    @Test
    void rideReadUpdateAndHistoryEndpointsDelegateToRideService() {
        RideService service = mock(RideService.class);
        RideController controller = new RideController(service);
        UUID passenger = UUID.randomUUID(), rideId = UUID.randomUUID();
        Authentication auth = auth(passenger);
        RideResponseDTO response = new RideResponseDTO();
        RideRequestDTO request = new RideRequestDTO();
        when(service.getRideById(passenger, rideId)).thenReturn(response);
        assertSame(response, controller.getRideById(rideId, auth).getBody());
        when(service.updateUnmatchedRide(passenger, rideId, request)).thenReturn(response);
        assertSame(response, controller.updateUnmatchedRide(rideId, request, auth).getBody());
        org.springframework.data.domain.Page<RideResponseDTO> page = new PageImpl<>(List.of(response));
        when(service.getPassengerRides(passenger, 2, 7)).thenReturn(page);
        assertSame(page, controller.getPassengerRides(2, 7, auth).getBody());
    }

    @Test
    void lifecycleControllerDelegatesAllRideActions() {
        RideLifecycleService service = mock(RideLifecycleService.class);
        RideLifecycleController controller = new RideLifecycleController(service);
        UUID user = UUID.randomUUID(), ride = UUID.randomUUID();
        Authentication authentication = auth(user);
        assertEquals(204, controller.markArriving(authentication, ride).getStatusCode().value());
        assertEquals(204, controller.startRide(authentication, ride).getStatusCode().value());
        assertEquals(204, controller.completeRide(authentication, ride).getStatusCode().value());
        assertEquals(204, controller.cancelByDriver(authentication, ride).getStatusCode().value());
        assertEquals(204, controller.cancelByPassenger(authentication, ride).getStatusCode().value());
        assertTrue(controller.getRideHistory(authentication, ride).getBody().isEmpty());
        verify(service).markArriving(user, ride);
        verify(service).startRide(user, ride);
        verify(service).completeRide(user, ride);
        verify(service).cancelByDriver(user, ride);
        verify(service).cancelByPassenger(user, ride);
        verify(service).getRideHistory(user, ride);
    }
}
