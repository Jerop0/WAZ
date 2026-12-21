-- Editorial catalog: notification templates, intentions, divine names and benefits that the owner edits
-- in the dashboard and the app reads from GET /api/v1/catalog. Additive only: no existing table changes,
-- and the post change log is untouched, so every older client keeps syncing exactly as before.

-- One row per editorial item. `data` is the working copy (JSON, fields per kind, validated by
-- EditorialSchema); `published_data` is the copy the public catalog serves. Editing a published item
-- never changes what users see until it is published again.
CREATE TABLE IF NOT EXISTS editorial_items (
  item_id           VARCHAR(64)  NOT NULL PRIMARY KEY,        -- stable, never reused
  kind              VARCHAR(24)  NOT NULL,                    -- template | intention | name | benefit
  status            VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',    -- DRAFT | REVIEW | PUBLISHED | ARCHIVED
  title             VARCHAR(300) NOT NULL,
  data              MEDIUMTEXT   NOT NULL,
  published_data    MEDIUMTEXT   NULL,
  version           INT UNSIGNED NOT NULL DEFAULT 1,
  published_version INT UNSIGNED NOT NULL DEFAULT 0,
  fingerprint       CHAR(64)     NOT NULL,                    -- normalised main text, for duplicate warnings
  search_text       TEXT         NOT NULL,
  origin            VARCHAR(16)  NOT NULL DEFAULT 'editor',   -- editor | bundled
  created_by        INT UNSIGNED NULL,
  updated_by        INT UNSIGNED NULL,
  published_by      INT UNSIGNED NULL,
  created_at        DATETIME     NOT NULL,
  updated_at        DATETIME     NOT NULL,
  published_at      DATETIME     NULL,
  KEY ix_editorial_kind (kind, status, updated_at),
  KEY ix_editorial_fp (kind, fingerprint)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Every saved state, kept forever. Restoring an old version writes it again as a NEW version.
CREATE TABLE IF NOT EXISTS editorial_versions (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  item_id     VARCHAR(64)  NOT NULL,
  version     INT UNSIGNED NOT NULL,
  action      VARCHAR(24)  NOT NULL,                          -- create | save | publish | review | archive | restore | rollback | import
  status      VARCHAR(16)  NOT NULL,
  data        MEDIUMTEXT   NOT NULL,
  editor_id   INT UNSIGNED NULL,
  note        VARCHAR(500) NULL,
  created_at  DATETIME     NOT NULL,
  KEY ix_ev_item (item_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Derived index of the links inside each item's working copy, rebuilt on every save, so the dashboard
-- can show where a post, name, intention or benefit is used.
CREATE TABLE IF NOT EXISTS editorial_links (
  item_id      VARCHAR(64)  NOT NULL,
  role         VARCHAR(24)  NOT NULL,                         -- name | intention | benefit | post | hadith
  target_type  VARCHAR(16)  NOT NULL,                         -- item | post | hadith
  target_id    VARCHAR(64)  NOT NULL,
  sort_order   INT          NOT NULL DEFAULT 0,
  PRIMARY KEY (item_id, role, target_type, target_id),
  KEY ix_el_target (target_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Revision of the public catalog, advanced by every publish, unpublish and archive.
CREATE TABLE IF NOT EXISTS catalog_state (
  id          TINYINT UNSIGNED NOT NULL PRIMARY KEY,          -- always 1
  revision    BIGINT UNSIGNED  NOT NULL,
  updated_at  DATETIME         NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO catalog_state (id, revision, updated_at) VALUES (1, 0, UTC_TIMESTAMP());
