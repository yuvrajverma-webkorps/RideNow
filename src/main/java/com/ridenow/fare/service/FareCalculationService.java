
package com.ridenow.fare.service;

import com.ridenow.fare.config.FareConfig;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class FareCalculationService {

    private final FareConfig fareConfig;

    public FareCalculationService(FareConfig fareConfig) {
        this.fareConfig = fareConfig;
    }

    public BigDecimal calculateFare(
            BigDecimal distanceInKm,
            BigDecimal durationInMinutes,
            String vehicleCategory) {

        if (distanceInKm == null || distanceInKm.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Distance must be greater than zero");
        }

        if (durationInMinutes == null || durationInMinutes.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Duration must be greater than zero");
        }

        BigDecimal baseFare = fareConfig.getBaseFare();

        BigDecimal distanceFare = distanceInKm.multiply(
                fareConfig.getPerKilometerRate()
        );

        BigDecimal timeFare = durationInMinutes.multiply(
                fareConfig.getPerMinuteRate()
        );

        BigDecimal totalFare = baseFare
                .add(distanceFare)
                .add(timeFare);

        BigDecimal multiplier =
                fareConfig.getCategoryMultiplier(vehicleCategory);

        totalFare = totalFare.multiply(multiplier);

        if (totalFare.compareTo(fareConfig.getMinimumFare()) < 0) {
            totalFare = fareConfig.getMinimumFare();
        }

        return totalFare.setScale(2, RoundingMode.HALF_UP);
    }
}
