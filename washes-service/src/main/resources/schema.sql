CREATE TABLE IF NOT EXISTS washes (
  id BIGSERIAL PRIMARY KEY,
  driver_id BIGINT NOT NULL,
  car_number VARCHAR(20) NOT NULL,
  program VARCHAR(100) NOT NULL,
  price INTEGER NOT NULL CHECK (price >= 0),
  finished BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX IF NOT EXISTS washes_driver_idx ON washes(driver_id);
