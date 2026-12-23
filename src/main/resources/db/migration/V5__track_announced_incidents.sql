-- Set once the result is on Kafka. A crash between storing the result and announcing it is repaired when
-- the alert is delivered again.
ALTER TABLE incident ADD COLUMN announced_at timestamptz;
