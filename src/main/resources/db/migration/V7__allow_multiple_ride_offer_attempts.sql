ALTER TABLE ride_offers
DROP INDEX uk_ride_offer_driver;

CREATE INDEX idx_ride_offer_driver
    ON ride_offers (ride_id, driver_id);