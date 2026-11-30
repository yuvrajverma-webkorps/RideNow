
package com.ridenow.vehicle.entity;

import com.ridenow.driver.entity.DriverProfile;
import com.ridenow.vehicle.enums.VehicleCategory;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", length = 36)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "driver_id", nullable = false)
    private DriverProfile driver;

    @Column(nullable = false, length = 100)
    private String make;

    @Column(nullable = false, length = 100)
    private String model;

    @Column(nullable = false, length = 50)
    private String color;

    @Column(name = "license_plate", nullable = false, unique = true)
    private String licensePlate;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_category", nullable = false)
    private VehicleCategory vehicleCategory;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void generateId() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    public Vehicle() {}

    public UUID getId() { return id; }
    public DriverProfile getDriver() { return driver; }
    public String getMake() { return make; }
    public String getModel() { return model; }
    public String getColor() { return color; }
    public String getLicensePlate() { return licensePlate; }
    public VehicleCategory getVehicleCategory() { return vehicleCategory; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void setDriver(DriverProfile driver) { this.driver = driver; }
    public void setMake(String make) { this.make = make; }
    public void setModel(String model) { this.model = model; }
    public void setColor(String color) { this.color = color; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }
    public void setVehicleCategory(VehicleCategory vehicleCategory) {
        this.vehicleCategory = vehicleCategory;
    }
}
