CREATE TABLE IF NOT EXISTS installations (
  installation_id TEXT PRIMARY KEY,
  app_version TEXT NOT NULL,
  version_code INTEGER NOT NULL,
  android_version TEXT NOT NULL,
  api_level INTEGER NOT NULL,
  manufacturer TEXT NOT NULL,
  model TEXT NOT NULL,
  screen_class TEXT NOT NULL,
  language TEXT NOT NULL,
  region TEXT NOT NULL,
  first_seen_at TEXT NOT NULL,
  last_seen_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS telemetry_events (
  event_id TEXT PRIMARY KEY,
  installation_id TEXT NOT NULL,
  event_type TEXT NOT NULL CHECK (event_type IN ('first_run', 'version_change', 'daily')),
  app_version TEXT NOT NULL,
  version_code INTEGER NOT NULL,
  local_day TEXT NOT NULL,
  received_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (installation_id) REFERENCES installations(installation_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS daily_activity (
  installation_id TEXT NOT NULL,
  active_day TEXT NOT NULL,
  app_version TEXT NOT NULL,
  version_code INTEGER NOT NULL,
  PRIMARY KEY (installation_id, active_day),
  FOREIGN KEY (installation_id) REFERENCES installations(installation_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_daily_activity_day_version
  ON daily_activity(active_day, version_code);

CREATE INDEX IF NOT EXISTS idx_telemetry_events_type_version
  ON telemetry_events(event_type, version_code);
