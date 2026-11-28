CREATE TABLE IF NOT EXISTS push_devices (
  token TEXT PRIMARY KEY,
  account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS push_devices_account_id ON push_devices(account_id);
