package com.ridenow.matching.controller;

import com.ridenow.matching.dto.NearbyDriverResponse;
import com.ridenow.matching.service.NearbyDriverService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/matching")
public class NearbyDriverController {

    private final NearbyDriverService nearbyDriverService;

    public NearbyDriverController(
            NearbyDriverService nearbyDriverService) {
        this.nearbyDriverService = nearbyDriverService;
    }

    @GetMapping("/nearby")
    public ResponseEntity<List<NearbyDriverResponse>> findNearbyDrivers(
            @RequestParam BigDecimal latitude,
            @RequestParam BigDecimal longitude,
            @RequestParam(defaultValue = "5") double radiusKm,
            Authentication authentication) {

        List<NearbyDriverResponse> drivers =
                nearbyDriverService.findNearbyDrivers(
                        latitude,
                        longitude,
                        radiusKm
                );

        return ResponseEntity.ok(drivers);
    }
}