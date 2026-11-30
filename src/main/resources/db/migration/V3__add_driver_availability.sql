ALTER TABLE driver_profiles
    ADD COLUMN availability_status VARCHAR(30)
        NOT NULL DEFAULT 'OFFLINE';