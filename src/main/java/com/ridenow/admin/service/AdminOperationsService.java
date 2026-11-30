package com.ridenow.admin.service;

import com.ridenow.admin.dto.AdminRideResponse;
import com.ridenow.admin.dto.AdminUserResponse;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminOperationsService {
    private final UserRepository users;
    private final RideRepository rides;

    public AdminOperationsService(UserRepository users, RideRepository rides) {
        this.users = users;
        this.rides = rides;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> users(int page, int size) {
        Pageable pageable = page(page, size);
        return users.findAll(pageable).map(user -> new AdminUserResponse(
                user.getId(), user.getEmail(), user.getUserRole(), user.getAccountStatus(),
                user.getFullName(), user.getPhoneNumber(), user.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public Page<AdminRideResponse> rides(int page, int size) {
        Pageable pageable = page(page, size);
        return rides.findAll(pageable).map(ride -> new AdminRideResponse(
                ride.getId(), ride.getPassenger().getId(),
                ride.getDriver() == null ? null : ride.getDriver().getId(),
                ride.getStatus(), ride.getEstimatedFare(), ride.getCreatedAt()));
    }

    private Pageable page(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and page size must be between 1 and 100");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
