CREATE TABLE users (
                       id CHAR(36) PRIMARY KEY,

                       email VARCHAR(255) NOT NULL UNIQUE,

                       password_hash VARCHAR(255) NOT NULL,

                       user_role VARCHAR(30) NOT NULL,

                       account_status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',

                       created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
