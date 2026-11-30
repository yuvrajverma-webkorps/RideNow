
CREATE TABLE rides (

                       id CHAR(36) PRIMARY KEY,

                       passenger_id CHAR(36) NOT NULL,

                       driver_id CHAR(36) NULL,

                       vehicle_category VARCHAR(30) NOT NULL,

                       pickup_address VARCHAR(255) NOT NULL,
                       pickup_latitude DECIMAL(10, 7) NOT NULL,
                       pickup_longitude DECIMAL(10, 7) NOT NULL,

                       destination_address VARCHAR(255) NOT NULL,
                       destination_latitude DECIMAL(10, 7) NOT NULL,
                       destination_longitude DECIMAL(10, 7) NOT NULL,

                       estimated_distance_km DECIMAL(10, 2) NOT NULL,
                       estimated_duration_minutes INT NOT NULL,

                       estimated_fare DECIMAL(10, 2) NOT NULL,

                       status VARCHAR(40) NOT NULL DEFAULT 'REQUESTED',

                       created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

                       updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                           ON UPDATE CURRENT_TIMESTAMP,

                       CONSTRAINT fk_ride_passenger
                           FOREIGN KEY (passenger_id) REFERENCES users(id),

                       CONSTRAINT fk_ride_driver
                           FOREIGN KEY (driver_id) REFERENCES driver_profiles(id),

                       INDEX idx_ride_passenger (passenger_id),
                       INDEX idx_ride_driver (driver_id),
                       INDEX idx_ride_status (status),
                       INDEX idx_ride_created_at (created_at)
);
