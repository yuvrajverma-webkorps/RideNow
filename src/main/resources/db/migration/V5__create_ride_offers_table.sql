CREATE TABLE ride_offers (
                             id CHAR(36) PRIMARY KEY,
                             ride_id CHAR(36) NOT NULL,
                             driver_id CHAR(36) NOT NULL,
                             status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
                             expires_at TIMESTAMP NOT NULL,
                             created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                             updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                                 ON UPDATE CURRENT_TIMESTAMP,

                             CONSTRAINT fk_offer_ride
                                 FOREIGN KEY (ride_id) REFERENCES rides(id),

                             CONSTRAINT fk_offer_driver
                                 FOREIGN KEY (driver_id) REFERENCES driver_profiles(id),

                             CONSTRAINT uk_ride_offer_driver
                                 UNIQUE (ride_id, driver_id),

                             INDEX idx_offer_driver_status (driver_id, status),
                             INDEX idx_offer_ride_status (ride_id, status)
);