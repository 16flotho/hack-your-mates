CREATE TABLE IF NOT EXISTS accounts (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  email TEXT UNIQUE NOT NULL,
  phone TEXT,
  password_hash TEXT,
  is_simulated INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions (
  token TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS groups (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  invite_code TEXT UNIQUE NOT NULL,
  owner_id TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS group_memberships (
  account_id TEXT NOT NULL,
  group_id TEXT NOT NULL,
  joined_at INTEGER NOT NULL,
  exercise_consented_at INTEGER,
  PRIMARY KEY (account_id, group_id)
);

CREATE TABLE IF NOT EXISTS voice_consents (
  id TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  group_id TEXT NOT NULL,
  consented_at INTEGER NOT NULL,
  text_version TEXT NOT NULL,
  revoked_at INTEGER
);

CREATE TABLE IF NOT EXISTS interviews (
  id TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  group_id TEXT NOT NULL,
  answers_json TEXT NOT NULL,
  transcript TEXT NOT NULL,
  context_json TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS voice_clones (
  id TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  provider TEXT NOT NULL,
  voice_id TEXT NOT NULL,
  status TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  deleted_at INTEGER
);

CREATE TABLE IF NOT EXISTS lesson_completions (
  account_id TEXT NOT NULL,
  lesson_slug TEXT NOT NULL,
  completed_at INTEGER NOT NULL,
  PRIMARY KEY (account_id, lesson_slug)
);

CREATE TABLE IF NOT EXISTS exercises (
  id TEXT PRIMARY KEY,
  group_id TEXT NOT NULL,
  launcher_id TEXT NOT NULL,
  scenario TEXT NOT NULL,
  channels TEXT NOT NULL,
  is_test_run INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS exercise_messages (
  id TEXT PRIMARY KEY,
  exercise_id TEXT NOT NULL,
  recipient_id TEXT NOT NULL,
  token TEXT UNIQUE NOT NULL,
  report_code TEXT NOT NULL,
  from_name TEXT NOT NULL,
  from_address TEXT NOT NULL,
  subject TEXT NOT NULL,
  body_json TEXT NOT NULL,
  red_flags_json TEXT NOT NULL,
  delivery_status TEXT NOT NULL,
  outcome TEXT NOT NULL DEFAULT 'pending',
  revealed_at INTEGER,
  reported_at INTEGER,
  simulated_outcome TEXT,
  simulated_outcome_at INTEGER,
  found_flags_json TEXT NOT NULL DEFAULT '[]'
);

CREATE TABLE IF NOT EXISTS calls (
  id TEXT PRIMARY KEY,
  exercise_id TEXT NOT NULL,
  recipient_id TEXT NOT NULL,
  caller_name TEXT NOT NULL,
  script TEXT NOT NULL,
  audio_r2_key TEXT,
  status TEXT NOT NULL DEFAULT 'pending',
  created_at INTEGER NOT NULL,
  answered_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_sessions_account_id ON sessions (account_id);
CREATE INDEX IF NOT EXISTS idx_group_memberships_group_id ON group_memberships (group_id);
CREATE INDEX IF NOT EXISTS idx_voice_consents_account_group ON voice_consents (account_id, group_id);
CREATE INDEX IF NOT EXISTS idx_interviews_account_group ON interviews (account_id, group_id);
CREATE INDEX IF NOT EXISTS idx_voice_clones_account_id ON voice_clones (account_id);
CREATE INDEX IF NOT EXISTS idx_exercises_group_id ON exercises (group_id);
CREATE INDEX IF NOT EXISTS idx_exercise_messages_exercise_id ON exercise_messages (exercise_id);
CREATE INDEX IF NOT EXISTS idx_exercise_messages_report_code ON exercise_messages (report_code);
CREATE INDEX IF NOT EXISTS idx_exercise_messages_recipient_id ON exercise_messages (recipient_id);
CREATE INDEX IF NOT EXISTS idx_calls_recipient_status ON calls (recipient_id, status);
CREATE INDEX IF NOT EXISTS idx_calls_exercise_id ON calls (exercise_id);
