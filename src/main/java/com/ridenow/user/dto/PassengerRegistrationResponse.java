
package com.ridenow.user.dto;

import com.ridenow.user.enums.UserRole;

import java.util.UUID;

public class PassengerRegistrationResponse {

    private UUID id;
    private String email;
    private UserRole userRole;

    public PassengerRegistrationResponse(
            UUID id,
            String email,
            UserRole userRole) {
        this.id = id;
        this.email = email;
        this.userRole = userRole;
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public UserRole getUserRole() {
        return userRole;
    }
}
