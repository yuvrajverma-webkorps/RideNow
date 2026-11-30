package com.ridenow.admin.controller;

import com.ridenow.admin.dto.AdminRideResponse;
import com.ridenow.admin.dto.AdminUserResponse;
import com.ridenow.admin.service.AdminOperationsService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminOperationsController {
    private final AdminOperationsService service;

    public AdminOperationsController(AdminOperationsService service) {
        this.service = service;
    }

    @GetMapping("/users")
    public ResponseEntity<Page<AdminUserResponse>> users(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.users(page, size));
    }

    @GetMapping("/rides")
    public ResponseEntity<Page<AdminRideResponse>> rides(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.rides(page, size));
    }
}
