-- Per-user Anam avatars (made from the uploaded face photo) and per-user Anam
-- voices (imported from the person's ElevenLabs clone).
-- anam_status / anam_voice_status: none | creating | ready | failed
ALTER TABLE avatar_clones ADD COLUMN anam_avatar_id TEXT;
ALTER TABLE avatar_clones ADD COLUMN anam_status TEXT NOT NULL DEFAULT 'none';
ALTER TABLE avatar_clones ADD COLUMN anam_updated_at INTEGER;

ALTER TABLE voice_clones ADD COLUMN anam_voice_id TEXT;
ALTER TABLE voice_clones ADD COLUMN anam_voice_status TEXT NOT NULL DEFAULT 'none';
ALTER TABLE voice_clones ADD COLUMN anam_updated_at INTEGER;
