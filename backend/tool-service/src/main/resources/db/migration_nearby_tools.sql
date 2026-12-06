-- Safe migration for Location-Based Nearby Tools (20 KM Radius)
-- Preserves all existing records in Neon PostgreSQL

ALTER TABLE tools ADD COLUMN IF NOT EXISTS city VARCHAR(100);
ALTER TABLE tools ADD COLUMN IF NOT EXISTS state VARCHAR(100);
ALTER TABLE tools ADD COLUMN IF NOT EXISTS pincode VARCHAR(20);
ALTER TABLE tools ADD COLUMN IF NOT EXISTS address VARCHAR(300);
ALTER TABLE tools ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION;
ALTER TABLE tools ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_tools_lat_lng ON tools (latitude, longitude);
CREATE INDEX IF NOT EXISTS idx_tools_status_available ON tools (status, available);
