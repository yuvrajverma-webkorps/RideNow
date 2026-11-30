package com.ridenow.admin.dto;

import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;

import java.time.LocalDateTime;
import java.util.UUID;

public record AdminUserResponse(UUID id, String email, UserRole role,
                                AccountStatus accountStatus, String fullName,
                                String phoneNumber, LocalDateTime createdAt) {
}
