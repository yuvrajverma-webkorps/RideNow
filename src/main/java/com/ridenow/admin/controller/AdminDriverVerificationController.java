package com.ridenow.admin.controller;

import com.ridenow.admin.dto.DriverVerificationRequest;
import com.ridenow.admin.dto.DriverVerificationResponse;
import com.ridenow.admin.service.AdminDriverVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/drivers")
public class AdminDriverVerificationController {

    private final AdminDriverVerificationService verificationService;

    public AdminDriverVerificationController(
            AdminDriverVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @GetMapping("/pending")
    public ResponseEntity<List<DriverVerificationResponse>> getPendingDrivers() {
        return ResponseEntity.ok(verificationService.getPendingDrivers());
    }

    @PatchMapping("/{driverId}/verification")
    public ResponseEntity<DriverVerificationResponse> updateVerification(
            @PathVariable UUID driverId,
            @Valid @RequestBody DriverVerificationRequest request) {
        return ResponseEntity.ok(verificationService.updateVerification(
                driverId,
                request.getStatus()
        ));
    }
}
