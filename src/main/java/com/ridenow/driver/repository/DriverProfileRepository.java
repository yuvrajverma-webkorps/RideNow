package com.ridenow.driver.repository;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.driver.enums.DriverAvailabilityStatus;
import com.ridenow.driver.enums.DriverVerificationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DriverProfileRepository
        extends JpaRepository<DriverProfile, UUID> {

    Optional<DriverProfile> findByPhoneNumber(String phoneNumber);

    Optional<DriverProfile> findByLicenseNumber(String licenseNumber);

    Optional<DriverProfile> findByUserId(UUID userId);

    List<DriverProfile> findByVerificationStatusOrderByCreatedAtAsc(
            DriverVerificationStatus verificationStatus
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DriverProfile d WHERE d.id = :driverId")
    Optional<DriverProfile> findByIdForUpdate(@Param("driverId") UUID driverId);

    boolean existsByPhoneNumber(String phoneNumber);

    boolean existsByLicenseNumber(String licenseNumber);

    List<DriverProfile> findByIdInAndAvailabilityStatusAndVerificationStatus(
            List<UUID> ids,
            DriverAvailabilityStatus availabilityStatus,
            DriverVerificationStatus verificationStatus
    );

    @Modifying
    @Query("""
                UPDATE DriverProfile d
                SET d.availabilityStatus = :newStatus
                WHERE d.id = :driverId
                  AND d.availabilityStatus = :currentStatus
            """)
    int updateAvailabilityIfCurrent(
            @Param("driverId") UUID driverId,
            @Param("currentStatus") DriverAvailabilityStatus currentStatus,
            @Param("newStatus") DriverAvailabilityStatus newStatus
    );
}
