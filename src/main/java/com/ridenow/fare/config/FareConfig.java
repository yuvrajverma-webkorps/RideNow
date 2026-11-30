
package com.ridenow.fare.config;

import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
public class FareConfig {

    // Base fare charged for every ride
    public BigDecimal getBaseFare() {
        return new BigDecimal("40.00");
    }

    // Charge per kilometer
    public BigDecimal getPerKilometerRate() {
        return new BigDecimal("12.00");
    }

    // Charge per minute
    public BigDecimal getPerMinuteRate() {
        return new BigDecimal("2.00");
    }

    // Minimum amount charged for any ride
    public BigDecimal getMinimumFare() {
        return new BigDecimal("60.00");
    }

    // Vehicle category multipliers
    public BigDecimal getCategoryMultiplier(String category) {

        return switch (category.toUpperCase()) {
            case "ECONOMY" -> new BigDecimal("1.0");
            case "PREMIUM" -> new BigDecimal("1.5");
            case "XL" -> new BigDecimal("2.0");
            default -> throw new IllegalArgumentException(
                    "Invalid vehicle category"
            );
        };
    }
}
