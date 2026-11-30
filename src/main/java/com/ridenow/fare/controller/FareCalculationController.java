package com.ridenow.fare.controller;

import com.ridenow.fare.dto.FareCalculationRequest;
import com.ridenow.fare.dto.FareCalculationResponse;
import com.ridenow.fare.service.FareCalculationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/fares")
public class FareCalculationController {

    private final FareCalculationService fareCalculationService;

    public FareCalculationController(
            FareCalculationService fareCalculationService) {
        this.fareCalculationService = fareCalculationService;
    }

    @PostMapping("/estimate")
    public ResponseEntity<FareCalculationResponse> calculateFare(
            @Valid @RequestBody FareCalculationRequest request) {

        BigDecimal estimatedFare =
                fareCalculationService.calculateFare(
                        request.getDistanceInKm(),
                        request.getDurationInMinutes(),
                        request.getVehicleCategory()
                );

        FareCalculationResponse response =
                new FareCalculationResponse(
                        request.getDistanceInKm(),
                        request.getDurationInMinutes(),
                        request.getVehicleCategory(),
                        estimatedFare
                );

        return ResponseEntity.ok(response);
    }
}
