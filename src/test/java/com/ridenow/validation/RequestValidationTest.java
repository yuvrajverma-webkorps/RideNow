package com.ridenow.validation;

import com.ridenow.admin.dto.DriverVerificationRequest;
import com.ridenow.driver.dto.DriverRegistrationRequest;
import com.ridenow.fare.dto.FareCalculationRequest;
import com.ridenow.location.dto.DriverLocationUpdateRequest;
import com.ridenow.location.dto.PassengerLocationUpdateRequest;
import com.ridenow.ride.dto.RideRequestDTO;
import com.ridenow.user.dto.LoginRequest;
import com.ridenow.user.dto.PassengerProfileUpdateRequest;
import com.ridenow.user.dto.PassengerRegistrationRequest;
import com.ridenow.vehicle.dto.VehicleRegistrationRequest;
import com.ridenow.vehicle.enums.VehicleCategory;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestValidationTest {
    private static jakarta.validation.ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void openValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void passengerRegistrationRequiresEmailAndEightCharacterPassword() {
        PassengerRegistrationRequest request = new PassengerRegistrationRequest();
        request.setEmail("bad");
        request.setPassword("short");
        assertTrue(validator.validate(request).size() >= 2);
        request.setEmail("rider@example.com");
        request.setPassword("password123");
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void driverRegistrationValidatesNestedVehicleFields() {
        DriverRegistrationRequest request = new DriverRegistrationRequest();
        request.setEmail("driver@example.com");
        request.setPassword("password123");
        request.setFullName("Driver");
        request.setPhoneNumber("5550100");
        request.setLicenseNumber("L1");
        request.setVehicle(new VehicleRegistrationRequest());
        assertTrue(validator.validate(request).size() >= 5);
    }

    @Test
    void rideRequestEnforcesCoordinateAndPositiveTripBounds() {
        RideRequestDTO request = new RideRequestDTO();
        request.setPickupAddress("A");
        request.setPickupLatitude(BigDecimal.valueOf(91));
        request.setPickupLongitude(BigDecimal.ZERO);
        request.setDestinationAddress("B");
        request.setDestinationLatitude(BigDecimal.ZERO);
        request.setDestinationLongitude(BigDecimal.ZERO);
        request.setEstimatedDistanceKm(BigDecimal.ZERO);
        request.setEstimatedDurationMinutes(0);
        request.setVehicleCategory(VehicleCategory.ECONOMY);
        assertTrue(validator.validate(request).size() >= 3);
    }

    @Test
    void fareAndLiveLocationPayloadsRejectInvalidValues() {
        FareCalculationRequest fare = new FareCalculationRequest();
        fare.setDistanceInKm(BigDecimal.ZERO);
        fare.setDurationInMinutes(BigDecimal.ONE);
        fare.setVehicleCategory("ECONOMY");
        assertFalse(validator.validate(fare).isEmpty());
        DriverLocationUpdateRequest driver = new DriverLocationUpdateRequest();
        driver.setLatitude(BigDecimal.valueOf(-91));
        driver.setLongitude(BigDecimal.ZERO);
        assertFalse(validator.validate(driver).isEmpty());
        PassengerLocationUpdateRequest passenger = new PassengerLocationUpdateRequest();
        passenger.setLatitude(BigDecimal.ZERO);
        passenger.setLongitude(BigDecimal.valueOf(181));
        assertFalse(validator.validate(passenger).isEmpty());
    }

    @Test
    void loginProfileAndVerificationRequestsRequireValidFields() {
        LoginRequest login = new LoginRequest();
        login.setEmail("not-an-email");
        login.setPassword("");
        assertTrue(validator.validate(login).size() >= 2);
        PassengerProfileUpdateRequest profile = new PassengerProfileUpdateRequest();
        profile.setFullName(" ");
        profile.setPhoneNumber("abc");
        assertTrue(validator.validate(profile).size() >= 2);
        DriverVerificationRequest review = new DriverVerificationRequest();
        assertFalse(validator.validate(review).isEmpty());
    }
}
