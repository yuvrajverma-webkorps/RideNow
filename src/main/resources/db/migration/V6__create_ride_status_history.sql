
CREATE TABLE ride_status_history (
                                     id CHAR(36) PRIMARY KEY,
                                     ride_id CHAR(36) NOT NULL,
                                     previous_status VARCHAR(40),
                                     new_status VARCHAR(40) NOT NULL,
                                     changed_by CHAR(36) NOT NULL,
                                     changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                     CONSTRAINT fk_history_ride
                                         FOREIGN KEY (ride_id) REFERENCES rides(id),

                                     CONSTRAINT fk_history_user
                                         FOREIGN KEY (changed_by) REFERENCES users(id),

                                     INDEX idx_history_ride (ride_id),
                                     INDEX idx_history_changed_at (changed_at)
);
