-- Daily IP digests provide upload quotas without storing raw IP addresses.
CREATE TABLE IF NOT EXISTS log_uploads (
  id TEXT PRIMARY KEY,
  day TEXT NOT NULL,
  source TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS log_uploads_day_source ON log_uploads(day, source);
