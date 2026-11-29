-- Demo call media rendered ahead of time (script, cloned-voice audio and lip-synced
-- video), so a Uni crew call to the demo owner can ring the moment it is launched.
-- One row per launcher -> recipient pair in a group; replaced when the launcher's
-- face, voice or call context changes, and deleted when consent is withdrawn.
-- status: scripting | rendering | ready | failed
CREATE TABLE IF NOT EXISTS prepared_calls (
  id TEXT PRIMARY KEY,
  launcher_id TEXT NOT NULL,
  recipient_id TEXT NOT NULL,
  group_id TEXT NOT NULL,
  avatar_clone_id TEXT NOT NULL,
  voice_clone_id TEXT NOT NULL,
  context_hash TEXT NOT NULL,
  script TEXT,
  audio_kv_key TEXT,
  video_job_id TEXT,
  video_kv_key TEXT,
  status TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  UNIQUE (launcher_id, recipient_id, group_id)
);

CREATE INDEX IF NOT EXISTS idx_prepared_calls_status ON prepared_calls (status);
