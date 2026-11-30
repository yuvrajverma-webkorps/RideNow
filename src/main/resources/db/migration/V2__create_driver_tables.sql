
CREATE TABLE driver_profiles (
                                 id CHAR(36) PRIMARY KEY,
                                 user_id CHAR(36) NOT NULL UNIQUE,
                                 full_name VARCHAR(150) NOT NULL,
                                 phone_number VARCHAR(20) NOT NULL UNIQUE,
                                 license_number VARCHAR(100) NOT NULL UNIQUE,
                                 verification_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
                                 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                 CONSTRAINT fk_driver_user
                                     FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE vehicles (
                          id CHAR(36) PRIMARY KEY,
                          driver_id CHAR(36) NOT NULL,
                          make VARCHAR(100) NOT NULL,
                          model VARCHAR(100) NOT NULL,
                          color VARCHAR(50) NOT NULL,
                          license_plate VARCHAR(30) NOT NULL UNIQUE,
                          vehicle_category VARCHAR(30) NOT NULL,
                          created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

                          CONSTRAINT fk_vehicle_driver
                              FOREIGN KEY (driver_id) REFERENCES driver_profiles(id)
);
