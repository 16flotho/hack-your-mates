CREATE TABLE IF NOT EXISTS video_consents (
  id TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  group_id TEXT NOT NULL,
  consented_at INTEGER NOT NULL,
  text_version TEXT NOT NULL,
  revoked_at INTEGER
);

CREATE TABLE IF NOT EXISTS avatar_clones (
  id TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  provider TEXT NOT NULL,
  sample_kv_key TEXT NOT NULL,
  mime_type TEXT NOT NULL DEFAULT 'video/mp4',
  status TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  deleted_at INTEGER
);

ALTER TABLE calls ADD COLUMN call_type TEXT NOT NULL DEFAULT 'audio';
ALTER TABLE calls ADD COLUMN video_kv_key TEXT;
ALTER TABLE calls ADD COLUMN video_job_id TEXT;
ALTER TABLE calls ADD COLUMN video_status TEXT NOT NULL DEFAULT 'none';

CREATE INDEX IF NOT EXISTS idx_video_consents_account_group ON video_consents (account_id, group_id);
CREATE INDEX IF NOT EXISTS idx_avatar_clones_account_id ON avatar_clones (account_id);
