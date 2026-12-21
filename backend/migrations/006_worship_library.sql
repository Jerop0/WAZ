-- Independent of the existing post sync cursor. Only enabled records enter the public snapshot.
CREATE TABLE IF NOT EXISTS worship_library (
  item_id CHAR(36) NOT NULL PRIMARY KEY,
  kind VARCHAR(16) NOT NULL,
  label VARCHAR(160) NOT NULL,
  detail TEXT NOT NULL,
  reference_text VARCHAR(500) NOT NULL,
  context_key VARCHAR(32) NOT NULL,
  post_ids TEXT NOT NULL,
  enabled TINYINT UNSIGNED NOT NULL DEFAULT 0,
  version INT UNSIGNED NOT NULL DEFAULT 1,
  KEY ix_worship_kind (kind, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
