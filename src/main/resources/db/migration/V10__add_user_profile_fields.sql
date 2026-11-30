ALTER TABLE users
    ADD COLUMN full_name VARCHAR(150) NULL,
    ADD COLUMN phone_number VARCHAR(30) NULL,
    ADD UNIQUE KEY uk_users_phone_number (phone_number);
