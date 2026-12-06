-- WADHAKKIR content platform schema (MariaDB 10.3 / MySQL 5.7+, utf8mb4).
-- Portable by design: plain tables, JSON kept as TEXT, no stored procedures or vendor features, so the
-- same model maps onto Cloudflare D1 (SQLite) later. Applied by bin/migrate.php, never edited in place:
-- every schema change is a new numbered file.

CREATE TABLE IF NOT EXISTS schema_migrations (
  version     VARCHAR(64) NOT NULL PRIMARY KEY,
  applied_at  DATETIME    NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS topics (
  topic_id        VARCHAR(64)  NOT NULL PRIMARY KEY,
  section         VARCHAR(32)  NOT NULL DEFAULT 'POSTS',
  title           VARCHAR(200) NOT NULL,
  description     TEXT NULL,
  current_version VARCHAR(16)  NOT NULL DEFAULT '1.0',
  status          VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',      -- DRAFT | PUBLISHED | ARCHIVED
  sort_order      INT          NOT NULL DEFAULT 0,
  created_at      DATETIME     NOT NULL,
  updated_at      DATETIME     NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS editor_accounts (
  id             INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  email          VARCHAR(190) NOT NULL,
  display_name   VARCHAR(120) NOT NULL,
  password_hash  VARCHAR(255) NOT NULL,
  role           VARCHAR(16)  NOT NULL DEFAULT 'editor',      -- admin | editor
  active         TINYINT(1)   NOT NULL DEFAULT 1,
  failed_logins  INT          NOT NULL DEFAULT 0,
  locked_until   DATETIME NULL,
  created_at     DATETIME     NOT NULL,
  last_login_at  DATETIME NULL,
  UNIQUE KEY uq_editor_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS media_assets (
  media_id           CHAR(36)     NOT NULL PRIMARY KEY,
  kind               VARCHAR(16)  NOT NULL,                  -- IMAGE | VIDEO
  original_name      VARCHAR(255) NOT NULL,
  mime               VARCHAR(100) NOT NULL,
  size_bytes         BIGINT UNSIGNED NOT NULL,
  sha256             CHAR(64)     NOT NULL,
  storage_key        VARCHAR(120) NOT NULL,                  -- opaque key inside the media root
  width              INT NULL,
  height             INT NULL,
  duration_sec       INT NULL,
  thumbnail_media_id CHAR(36) NULL,
  uploaded_by        INT UNSIGNED NULL,
  created_at         DATETIME     NOT NULL,
  KEY ix_media_sha (sha256)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS posts (
  post_id                CHAR(36)     NOT NULL PRIMARY KEY,   -- stable UUID, never reused
  topic_id               VARCHAR(64)  NOT NULL,
  section                VARCHAR(32)  NOT NULL DEFAULT 'POSTS',
  type                   VARCHAR(24)  NOT NULL DEFAULT 'ARTICLE',
  post_revision          INT UNSIGNED NOT NULL DEFAULT 0,      -- 0 until first publication
  title                  VARCHAR(300) NOT NULL,
  body                   MEDIUMTEXT   NOT NULL,
  category               VARCHAR(24)  NULL,                    -- adhkar|prayer|hereafter|work_rizq|intention
  language               VARCHAR(8)   NOT NULL DEFAULT 'ar',
  source                 VARCHAR(500) NULL,
  author                 VARCHAR(200) NULL,
  reference_text         VARCHAR(500) NULL,
  grade                  VARCHAR(200) NULL,
  thumbnail_media_id     CHAR(36) NULL,
  video_media_id         CHAR(36) NULL,
  video_url              VARCHAR(500) NULL,
  notification_eligible  TINYINT(1)   NOT NULL DEFAULT 1,
  status                 VARCHAR(16)  NOT NULL DEFAULT 'DRAFT', -- DRAFT | PUBLISHED | ARCHIVED
  sort_order             INT          NOT NULL DEFAULT 0,
  checksum               CHAR(64)     NULL,
  draft_payload          MEDIUMTEXT   NULL,                    -- pending edits of a published post
  created_by             INT UNSIGNED NULL,
  created_at             DATETIME     NOT NULL,
  updated_at             DATETIME     NOT NULL,
  published_at           DATETIME NULL,
  expires_at             DATETIME NULL,
  KEY ix_posts_topic (topic_id, status),
  KEY ix_posts_status (status, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS content_manifest (
  id          TINYINT UNSIGNED NOT NULL PRIMARY KEY,           -- always 1
  revision    BIGINT UNSIGNED  NOT NULL,
  updated_at  DATETIME         NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO content_manifest (id, revision, updated_at) VALUES (1, 0, UTC_TIMESTAMP());

-- Append-only, strictly increasing change log: one row per change, revision is the global sequence.
CREATE TABLE IF NOT EXISTS content_changes (
  revision        BIGINT UNSIGNED NOT NULL PRIMARY KEY,
  entity_type     VARCHAR(16)  NOT NULL,                       -- post | topic | repost | media
  entity_id       VARCHAR(64)  NOT NULL,
  operation       VARCHAR(16)  NOT NULL,                       -- upsert | tombstone
  entity_revision INT UNSIGNED NOT NULL DEFAULT 0,
  checksum        CHAR(64) NULL,
  payload         MEDIUMTEXT NULL,
  created_at      DATETIME     NOT NULL,
  KEY ix_changes_entity (entity_type, entity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS content_revisions (
  id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  post_id           CHAR(36)     NOT NULL,
  editor_id         INT UNSIGNED NULL,
  change_summary    VARCHAR(500) NOT NULL DEFAULT '',
  previous_revision INT UNSIGNED NOT NULL DEFAULT 0,
  current_revision  INT UNSIGNED NOT NULL,
  notify_users      TINYINT(1)   NOT NULL DEFAULT 0,
  title             VARCHAR(300) NOT NULL,
  body              MEDIUMTEXT   NOT NULL,
  created_at        DATETIME     NOT NULL,
  KEY ix_rev_post (post_id, current_revision)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS repost_events (
  event_id         CHAR(36)     NOT NULL PRIMARY KEY,
  post_id          CHAR(36)     NOT NULL,
  reason           VARCHAR(16)  NOT NULL DEFAULT 'repost',     -- repost | update
  editor_id        INT UNSIGNED NULL,
  change_revision  BIGINT UNSIGNED NULL,
  created_at       DATETIME     NOT NULL,
  KEY ix_repost_post (post_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS scheduled_publications (
  id          INT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  post_id     CHAR(36)     NOT NULL,
  publish_at  DATETIME     NOT NULL,                           -- UTC
  status      VARCHAR(16)  NOT NULL DEFAULT 'pending',         -- pending | done | cancelled | failed
  notify      TINYINT(1)   NOT NULL DEFAULT 0,
  created_by  INT UNSIGNED NULL,
  created_at  DATETIME     NOT NULL,
  done_at     DATETIME NULL,
  KEY ix_sched_due (status, publish_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS audit_logs (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  editor_id    INT UNSIGNED NULL,
  action       VARCHAR(48)  NOT NULL,
  entity_type  VARCHAR(16)  NULL,
  entity_id    VARCHAR(64)  NULL,
  details      VARCHAR(1000) NULL,
  ip           VARCHAR(45)  NULL,
  created_at   DATETIME     NOT NULL,
  KEY ix_audit_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS rate_limits (
  bucket       CHAR(64)     NOT NULL,
  window_start INT UNSIGNED NOT NULL,
  hits         INT UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY (bucket, window_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
