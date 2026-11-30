package com.ridenow.fare.service;

import com.ridenow.fare.config.FareConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FareCalculationServiceTest {

    private FareCalculationService fareCalculationService;

    @BeforeEach
    void setUp() {
        fareCalculationService =
                new FareCalculationService(new FareConfig());
    }

    @Test
    void shouldCalculateEconomyFare() {

        BigDecimal fare = fareCalculationService.calculateFare(
                new BigDecimal("5"),
                new BigDecimal("15"),
                "ECONOMY"
        );

        assertEquals(new BigDecimal("130.00"), fare);
    }

    @Test
    void shouldCalculatePremiumFare() {

        BigDecimal fare = fareCalculationService.calculateFare(
                new BigDecimal("5"),
                new BigDecimal("15"),
                "PREMIUM"
        );

        assertEquals(new BigDecimal("195.00"), fare);
    }

    @Test
    void shouldCalculateXLFare() {

        BigDecimal fare = fareCalculationService.calculateFare(
                new BigDecimal("5"),
                new BigDecimal("15"),
                "XL"
        );

        assertEquals(new BigDecimal("260.00"), fare);
    }

    @Test
    void shouldApplyMinimumFare() {

        BigDecimal fare = fareCalculationService.calculateFare(
                new BigDecimal("0.5"),
                new BigDecimal("1"),
                "ECONOMY"
        );

        assertEquals(new BigDecimal("60.00"), fare);
    }

    @Test
    void shouldRejectZeroDistance() {

        assertThrows(IllegalArgumentException.class, () ->
                fareCalculationService.calculateFare(
                        BigDecimal.ZERO,
                        new BigDecimal("15"),
                        "ECONOMY"
                )
        );
    }
}
