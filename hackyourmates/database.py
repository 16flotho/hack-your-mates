from contextlib import contextmanager
from pathlib import Path
import sqlite3
import threading


SCHEMA = """
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS accounts (
    id INTEGER PRIMARY KEY,
    display_name TEXT NOT NULL,
    email TEXT NOT NULL UNIQUE COLLATE NOCASE,
    password_hash TEXT NOT NULL,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS groups (
    id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    invite_code TEXT NOT NULL UNIQUE,
    created_by INTEGER NOT NULL REFERENCES accounts(id),
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS memberships (
    group_id INTEGER NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
    account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    consented_at TEXT,
    PRIMARY KEY (group_id, account_id)
);

CREATE TABLE IF NOT EXISTS lesson_completions (
    account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    lesson_slug TEXT NOT NULL,
    completed_at TEXT NOT NULL,
    PRIMARY KEY (account_id, lesson_slug)
);

CREATE TABLE IF NOT EXISTS exercises (
    id INTEGER PRIMARY KEY,
    group_id INTEGER NOT NULL REFERENCES groups(id),
    launcher_id INTEGER NOT NULL REFERENCES accounts(id),
    scenario_slug TEXT NOT NULL,
    scheduled_for TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('scheduled', 'sending', 'sent', 'partial', 'failed')),
    created_at TEXT NOT NULL,
    is_test INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS exercises_due ON exercises(status, scheduled_for);

CREATE TABLE IF NOT EXISTS exercise_messages (
    exercise_id INTEGER PRIMARY KEY REFERENCES exercises(id) ON DELETE CASCADE,
    subject TEXT NOT NULL,
    body TEXT NOT NULL,
    personalization_source TEXT NOT NULL CHECK (personalization_source IN ('ai', 'template')),
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS exercise_recipients (
    id INTEGER PRIMARY KEY,
    exercise_id INTEGER NOT NULL REFERENCES exercises(id) ON DELETE CASCADE,
    account_id INTEGER NOT NULL REFERENCES accounts(id),
    report_code TEXT NOT NULL UNIQUE,
    reveal_token TEXT NOT NULL UNIQUE,
    delivery_status TEXT NOT NULL CHECK (delivery_status IN ('scheduled', 'pending', 'sent', 'failed')),
    delivery_error TEXT,
    delivered_at TEXT,
    reported_at TEXT,
    clicked_at TEXT,
    outcome TEXT NOT NULL DEFAULT 'pending' CHECK (outcome IN ('pending', 'reported', 'clicked')),
    UNIQUE (exercise_id, account_id)
);

CREATE INDEX IF NOT EXISTS exercise_recipients_account ON exercise_recipients(account_id, exercise_id);

CREATE TABLE IF NOT EXISTS points (
    id INTEGER PRIMARY KEY,
    group_id INTEGER NOT NULL REFERENCES groups(id),
    exercise_id INTEGER NOT NULL REFERENCES exercises(id) ON DELETE CASCADE,
    recipient_id INTEGER NOT NULL REFERENCES exercise_recipients(id) ON DELETE CASCADE,
    account_id INTEGER NOT NULL REFERENCES accounts(id),
    kind TEXT NOT NULL CHECK (kind IN ('spotting', 'launcher')),
    created_at TEXT NOT NULL,
    UNIQUE (exercise_id, recipient_id, kind)
);

CREATE TABLE IF NOT EXISTS web_sessions (
    token_hash TEXT PRIMARY KEY,
    account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    csrf_token TEXT NOT NULL,
    expires_at TEXT NOT NULL
);
"""


class Database:
    def __init__(self, path):
        self.path = Path(path)
        self._lock = threading.Lock()
        self._initialized = False

    def initialize(self):
        with self._lock:
            if self._initialized:
                return
            self.path.parent.mkdir(parents=True, exist_ok=True)
            with self.connection() as connection:
                connection.executescript(SCHEMA)
                exercise_columns = {row["name"] for row in connection.execute("PRAGMA table_info(exercises)")}
                if "is_test" not in exercise_columns:
                    connection.execute("ALTER TABLE exercises ADD COLUMN is_test INTEGER NOT NULL DEFAULT 0")
            self._initialized = True

    @contextmanager
    def connection(self):
        connection = sqlite3.connect(self.path, timeout=10)
        connection.row_factory = sqlite3.Row
        connection.execute("PRAGMA foreign_keys = ON")
        connection.execute("PRAGMA busy_timeout = 10000")
        try:
            yield connection
            connection.commit()
        except Exception:
            connection.rollback()
            raise
        finally:
            connection.close()
