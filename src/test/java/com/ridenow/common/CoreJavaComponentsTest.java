package com.ridenow.common;

import com.ridenow.common.exception.GlobalExceptionHandler;
import com.ridenow.common.response.WelcomeController;
import com.ridenow.config.PasswordConfig;
import com.ridenow.fare.config.FareConfig;
import com.ridenow.fare.controller.FareCalculationController;
import com.ridenow.fare.dto.FareCalculationRequest;
import com.ridenow.fare.service.FareCalculationService;
import com.ridenow.vehicle.enums.VehicleCategory;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class CoreJavaComponentsTest {
    @Test
    void welcomeEndpointReturnsServiceGreeting() {
        assertFalse(new WelcomeController().welcome().isBlank());
    }

    @Test
    void fareControllerReturnsCalculatedFareAndInputs() {
        FareCalculationService service = new FareCalculationService(new FareConfig());
        FareCalculationController controller = new FareCalculationController(service);
        FareCalculationRequest request = new FareCalculationRequest();
        request.setDistanceInKm(new BigDecimal("5"));
        request.setDurationInMinutes(new BigDecimal("15"));
        request.setVehicleCategory("ECONOMY");
        var response = controller.calculateFare(request).getBody();
        assertNotNull(response);
        assertEquals(new BigDecimal("130.00"), response.getEstimatedFare());
        assertEquals("ECONOMY", response.getVehicleCategory());
    }

    @Test
    void globalExceptionHandlerReturnsConsistentClientErrors() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var conflict = handler.handleIllegalArgument(new IllegalArgumentException("bad input"));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals("bad input", conflict.getBody().get("message"));
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "request");
        result.addError(new FieldError("request", "email", "Email is required"));
        var validation = handler.handleValidation(new MethodArgumentNotValidException(null, result));
        assertEquals(HttpStatus.BAD_REQUEST, validation.getStatusCode());
        assertEquals("Email is required", validation.getBody().get("message"));
    }

    @Test
    void passwordEncoderHashesAndVerifiesWithoutStoringRawPassword() {
        var encoder = new PasswordConfig().passwordEncoder();
        String encoded = encoder.encode("a-long-test-password");
        assertNotEquals("a-long-test-password", encoded);
        assertTrue(encoder.matches("a-long-test-password", encoded));
        assertFalse(encoder.matches("wrong-password", encoded));
    }

    @Test
    void fareConfigSupportsCategoriesAndRejectsUnknownOnes() {
        FareConfig config = new FareConfig();
        assertEquals(new BigDecimal("1.0"), config.getCategoryMultiplier(VehicleCategory.ECONOMY.name()));
        assertEquals(new BigDecimal("1.5"), config.getCategoryMultiplier(VehicleCategory.PREMIUM.name()));
        assertThrows(IllegalArgumentException.class, () -> config.getCategoryMultiplier("UNKNOWN"));
    }
}
