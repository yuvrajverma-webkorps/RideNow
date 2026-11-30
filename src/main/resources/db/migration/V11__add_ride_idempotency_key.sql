ALTER TABLE rides
    ADD COLUMN idempotency_key VARCHAR(64) NULL,
    ADD UNIQUE KEY uk_rides_passenger_idempotency (passenger_id, idempotency_key);
