-- Keep delivery routing separate from account login identities.
CREATE TABLE IF NOT EXISTS account_delivery_addresses (
  account_id TEXT PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
  email TEXT NOT NULL
);
