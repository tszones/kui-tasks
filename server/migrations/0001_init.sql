CREATE TABLE IF NOT EXISTS accounts (
  id TEXT PRIMARY KEY,
  sync_key_hash TEXT UNIQUE NOT NULL,
  created_at INTEGER NOT NULL,
  last_seen_at INTEGER,
  sync_clock INTEGER NOT NULL DEFAULT 0,
  entity_count INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS entities (
  account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  kind TEXT NOT NULL CHECK (kind IN ('list', 'task')),
  id TEXT NOT NULL,
  updated_at INTEGER NOT NULL,
  deleted INTEGER NOT NULL DEFAULT 0 CHECK (deleted IN (0, 1)),
  json TEXT NOT NULL CHECK (json_valid(json)),
  changed_at INTEGER NOT NULL,
  PRIMARY KEY (account_id, kind, id)
);

CREATE INDEX IF NOT EXISTS entities_account_updated_at
  ON entities (account_id, updated_at);
CREATE INDEX IF NOT EXISTS entities_account_changed_at
  ON entities (account_id, changed_at);

-- Enforce the quota inside the write transaction, including concurrent requests.
-- Tombstones count toward the quota; existing entities can still be updated.
CREATE TRIGGER IF NOT EXISTS entities_check_quota
BEFORE INSERT ON entities
WHEN NOT EXISTS (
  SELECT 1 FROM entities
  WHERE account_id = NEW.account_id AND kind = NEW.kind AND id = NEW.id
) AND (SELECT entity_count FROM accounts WHERE id = NEW.account_id) >= 20000
BEGIN
  SELECT RAISE(ABORT, 'account_entity_limit');
END;

CREATE TRIGGER IF NOT EXISTS entities_count_insert
AFTER INSERT ON entities
BEGIN
  UPDATE accounts SET entity_count = entity_count + 1 WHERE id = NEW.account_id;
END;

CREATE TRIGGER IF NOT EXISTS entities_count_delete
AFTER DELETE ON entities
BEGIN
  UPDATE accounts SET entity_count = entity_count - 1 WHERE id = OLD.account_id;
END;
