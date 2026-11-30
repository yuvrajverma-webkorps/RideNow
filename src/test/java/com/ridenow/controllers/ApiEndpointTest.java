package com.ridenow.controllers;

import com.ridenow.admin.service.AdminDriverVerificationService;
import com.ridenow.admin.service.AdminOperationsService;
import com.ridenow.common.response.WelcomeController;
import com.ridenow.config.SecurityConfig;
import com.ridenow.driver.service.DriverAvailabilityService;
import com.ridenow.driver.service.DriverProfileService;
import com.ridenow.driver.service.DriverRegistrationService;
import com.ridenow.fare.service.FareCalculationService;
import com.ridenow.location.service.DriverLocationService;
import com.ridenow.location.service.PassengerLocationService;
import com.ridenow.matching.service.NearbyDriverService;
import com.ridenow.matching.service.RideMatchingService;
import com.ridenow.ride.service.RideLifecycleService;
import com.ridenow.ride.service.RideService;
import com.ridenow.security.JwtService;
import com.ridenow.user.repository.UserRepository;
import com.ridenow.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.UserRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-level contract tests for every REST route exposed by the backend.
 */
@WebMvcTest(controllers = {
        WelcomeController.class, com.ridenow.auth.controller.AuthController.class,
        com.ridenow.user.controller.PassengerController.class, com.ridenow.user.controller.CurrentUserController.class,
        com.ridenow.driver.controller.DriverRegistrationController.class, com.ridenow.driver.controller.DriverProfileController.class,
        com.ridenow.driver.controller.DriverAvailabilityController.class, com.ridenow.driver.controller.DriverRideController.class,
        com.ridenow.admin.controller.AdminOperationsController.class, com.ridenow.admin.controller.AdminDriverVerificationController.class,
        com.ridenow.fare.controller.FareCalculationController.class, com.ridenow.matching.controller.RideMatchingController.class,
        com.ridenow.matching.controller.NearbyDriverController.class, com.ridenow.ride.controller.RideController.class,
        com.ridenow.ride.controller.RideLifecycleController.class, com.ridenow.location.controller.DriverLocationController.class,
        com.ridenow.location.controller.RideLocationController.class, com.ridenow.location.controller.PassengerLocationController.class
})
@Import(SecurityConfig.class)
class ApiEndpointTest {
    private static final UUID PASSENGER_ID = UUID.randomUUID(), DRIVER_ID = UUID.randomUUID(), ADMIN_ID = UUID.randomUUID();
    private static final UUID RIDE_ID = UUID.randomUUID(), OFFER_ID = UUID.randomUUID();

    @Autowired
    MockMvc mvc;
    @MockitoBean
    JwtService jwtService;
    @MockitoBean
    UserService userService;
    @MockitoBean
    UserRepository userRepository;
    @MockitoBean
    RideService rideService;
    @MockitoBean
    RideLifecycleService rideLifecycleService;
    @MockitoBean
    DriverRegistrationService driverRegistrationService;
    @MockitoBean
    DriverProfileService driverProfileService;
    @MockitoBean
    DriverAvailabilityService driverAvailabilityService;
    @MockitoBean
    AdminOperationsService adminOperationsService;
    @MockitoBean
    AdminDriverVerificationService adminDriverVerificationService;
    @MockitoBean
    FareCalculationService fareCalculationService;
    @MockitoBean
    RideMatchingService rideMatchingService;
    @MockitoBean
    NearbyDriverService nearbyDriverService;
    @MockitoBean
    DriverLocationService driverLocationService;
    @MockitoBean
    PassengerLocationService passengerLocationService;

    @BeforeEach
    void setUpRouteFixtures() {
        com.ridenow.user.entity.User passenger = new com.ridenow.user.entity.User();
        passenger.setEmail("rider@example.com");
        passenger.setUserRole(com.ridenow.user.enums.UserRole.PASSENGER);
        passenger.setAccountStatus(com.ridenow.user.enums.AccountStatus.ACTIVE);
        passenger.setFullName("Rider");
        passenger.setPhoneNumber("555-111-2222");
        org.springframework.test.util.ReflectionTestUtils.setField(passenger, "id", PASSENGER_ID);
        when(userRepository.findById(PASSENGER_ID)).thenReturn(Optional.of(passenger));
        when(userRepository.existsByPhoneNumberAndIdNot(anyString(), eq(PASSENGER_ID))).thenReturn(false);
        when(userService.registerPassenger(any())).thenReturn(passenger);
    }

    @Test
    void publicWelcomeAuthenticationRegistrationAndFareRoutesAreReachable()
            throws Exception {
        mvc.perform(get("/api/v1/welcome")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"rider@example.com\",\"password\":\"password123\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/passengers/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"rider@example.com\",\"password\":\"password123\"}")).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/drivers/register").contentType(MediaType.APPLICATION_JSON)
                .content(
                        "{\"email\":\"driver@example.com\",\"password\":\"password123\",\"fullName\":\"Driver One\",\"phoneNumber\":\"555-111-2222\",\"licenseNumber\":\"L-1\",\"vehicle\":{\"make\":\"Toyota\",\"model\":\"Camry\",\"color\":\"Blue\",\"licensePlate\":\"ABC123\",\"vehicleCategory\":\"ECONOMY\"}}")).andExpect(
                status().isCreated());
        mvc.perform(post("/api/v1/fares/estimate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"distanceInKm\":5,\"durationInMinutes\":15,\"vehicleCategory\":\"ECONOMY\"}")).andExpect(
                status().isOk());
        mvc.perform(post("/api/v1/passengers/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"bad\",\"password\":\"x\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void passengerProfileRideCreationAndRideHistoryRoutesRequirePassengerRole()
            throws Exception {
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me").with(passenger())).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/users/me").with(passenger()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Rider One\",\"phoneNumber\":\"555-111-2222\"}")).andExpect(status().isOk());
        String rideJson = "{\"pickupAddress\":\"A\",\"pickupLatitude\":40.7,\"pickupLongitude\":-73.9,\"destinationAddress\":\"B\",\"destinationLatitude\":40.8,\"destinationLongitude\":-73.8,\"estimatedDistanceKm\":5,\"estimatedDurationMinutes\":15,\"vehicleCategory\":\"ECONOMY\"}";
        mvc.perform(post("/api/v1/rides").with(passenger()).header("Idempotency-Key", "api-test-1").contentType(
                MediaType.APPLICATION_JSON).content(rideJson)).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/rides/{rideId}", RIDE_ID).with(passenger())).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/rides/{rideId}",
                RIDE_ID).with(passenger()).contentType(MediaType.APPLICATION_JSON).content(rideJson)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/rides?page=0&size=10").with(passenger())).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/rides/{rideId}/history",
                RIDE_ID).with(passenger())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/rides/{rideId}/history", RIDE_ID).with(passenger())).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/rides/{rideId}/cancel",
                RIDE_ID).with(passenger())).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/rides").with(user(DRIVER_ID.toString()).roles("DRIVER")).contentType(MediaType.APPLICATION_JSON).content(
                rideJson)).andExpect(status().isForbidden());
    }

    @Test
    void driverProfileAvailabilityRideAndLocationRoutesRequireDriverRole()
            throws Exception {
        mvc.perform(get("/api/v1/drivers/me").with(driver())).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/drivers/availability").with(driver()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"status\":\"AVAILABLE\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/drivers/rides/active").with(driver())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/drivers/rides/{rideId}", RIDE_ID).with(driver())).andExpect(status().isOk());
        mvc.perform(put("/api/v1/drivers/location").with(driver()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"latitude\":40.7,\"longitude\":-73.9}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/drivers/location").with(driver())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/drivers/rides/{rideId}/passenger-location",
                RIDE_ID).with(driver())).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/drivers/rides/{rideId}/arriving",
                RIDE_ID).with(driver())).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/drivers/rides/{rideId}/start",
                RIDE_ID).with(driver())).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/drivers/rides/{rideId}/complete",
                RIDE_ID).with(driver())).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/drivers/rides/{rideId}/cancel",
                RIDE_ID).with(driver())).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/drivers/availability").with(passenger()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"status\":\"AVAILABLE\"}")).andExpect(status().isForbidden());
    }

    @Test
    void matchingRideLocationAndPassengerSharingRoutesAreCovered()
            throws Exception {
        mvc.perform(get("/api/v1/matching/nearby?latitude=40.7&longitude=-73.9&radiusKm=5").with(passenger())).andExpect(
                status().isOk());
        mvc.perform(post("/api/v1/matching/rides/{rideId}/offers",
                RIDE_ID).with(passenger())).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/matching/offers/{offerId}/accept",
                OFFER_ID).with(driver())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/matching/offers/{offerId}/reject",
                OFFER_ID).with(driver())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/matching/offers/pending").with(driver())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/matching/offers/{offerId}/ride", OFFER_ID).with(driver())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/rides/{rideId}/driver-location",
                RIDE_ID).with(passenger())).andExpect(status().isOk());
        mvc.perform(put("/api/v1/rides/{rideId}/passenger-location",
                RIDE_ID).with(passenger()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"latitude\":40.7,\"longitude\":-73.9}")).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/rides/{rideId}/passenger-location",
                RIDE_ID).with(passenger())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/matching/nearby?latitude=40.7&longitude=-73.9")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminListAndDriverReviewRoutesRequireAdminRole()
            throws Exception {
        mvc.perform(get("/api/v1/admin/users").with(admin())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/rides").with(admin())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/drivers/pending").with(admin())).andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/drivers/{driverId}/verification", DRIVER_ID).with(admin()).contentType(
                MediaType.APPLICATION_JSON).content("{\"status\":\"APPROVED\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/users").with(passenger())).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/admin/drivers/{driverId}/verification", DRIVER_ID).with(admin()).contentType(
                MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    private UserRequestPostProcessor passenger() {
        return user(PASSENGER_ID.toString()).roles("PASSENGER");
    }

    private UserRequestPostProcessor driver() {
        return user(DRIVER_ID.toString()).roles("DRIVER");
    }

    private UserRequestPostProcessor admin() {
        return user(ADMIN_ID.toString()).roles("ADMIN");
    }
}
