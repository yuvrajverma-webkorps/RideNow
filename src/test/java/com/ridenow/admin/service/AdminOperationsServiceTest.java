package com.ridenow.admin.service;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.ride.entity.Ride;
import com.ridenow.ride.enums.RideStatus;
import com.ridenow.ride.repository.RideRepository;
import com.ridenow.user.entity.User;
import com.ridenow.user.enums.AccountStatus;
import com.ridenow.user.enums.UserRole;
import com.ridenow.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminOperationsServiceTest {
    @Mock
    UserRepository users;
    @Mock
    RideRepository rides;
    @InjectMocks
    AdminOperationsService service;

    @Test
    void returnsMappedPagedUsersUsingCreatedDescendingSort() {
        User user = new User();
        user.generateId();
        user.setEmail("admin@example.com");
        user.setUserRole(UserRole.ADMIN);
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setFullName("Admin");
        user.setPhoneNumber("555");
        when(users.findAll(any(org.springframework.data.domain.Pageable.class))).thenReturn(new PageImpl<>(List.of(user)));
        var result = service.users(0, 25);
        assertEquals("admin@example.com", result.getContent().get(0).email());
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(users).findAll(page.capture());
        assertEquals(0, page.getValue().getPageNumber());
        assertEquals(25, page.getValue().getPageSize());
        assertTrue(page.getValue().getSort().getOrderFor("createdAt").isDescending());
    }

    @Test
    void returnsPagedRides() {
        User passenger = new User();
        passenger.generateId();
        Ride ride = new Ride();
        ride.generateId();
        ride.setPassenger(passenger);
        ride.setStatus(RideStatus.COMPLETED);
        DriverProfile driver = new DriverProfile();
        driver.generateId();
        ride.setDriver(driver);
        when(rides.findAll(any(org.springframework.data.domain.Pageable.class))).thenReturn(new PageImpl<>(List.of(ride)));
        var result = service.rides(2, 10);
        assertEquals(driver.getId(), result.getContent().get(0).driverId());
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(rides).findAll(page.capture());
        assertEquals(2, page.getValue().getPageNumber());
        assertEquals(10, page.getValue().getPageSize());
        when(rides.findAll(any(org.springframework.data.domain.Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        assertTrue(service.rides(0, 1).isEmpty());
    }

    @Test
    void rejectsInvalidPageAndPageSize() {
        for (int[] input : new int[][]{{-1, 10}, {0, 0}, {0, 101}}) {
            assertEquals(HttpStatus.BAD_REQUEST,
                    assertThrows(ResponseStatusException.class,
                            () -> service.users(input[0], input[1])).getStatusCode());
        }
        verifyNoInteractions(users);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class, () -> service.rides(0, 101)).getStatusCode());
        verifyNoInteractions(rides);
    }
}
