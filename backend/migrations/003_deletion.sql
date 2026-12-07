-- Permanent deletion: a durable, minimal record of every permanently deleted post, topic or media file.
-- It keeps WHAT was removed, by whom and when (and the title so an administrator can recognise it),
-- never the deleted body text. Clients learn about deletions through the change log (`tombstone`
-- with payload {"reason":"deleted"}); this table is the server-side audit of them.
CREATE TABLE IF NOT EXISTS deletion_records (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  entity_type    VARCHAR(16)  NOT NULL,                        -- post | topic | media
  entity_id      VARCHAR(64)  NOT NULL,
  topic_id       VARCHAR(64)  NULL,
  title          VARCHAR(300) NULL,
  last_revision  INT UNSIGNED NOT NULL DEFAULT 0,
  change_revision BIGINT UNSIGNED NULL,                        -- the tombstone in content_changes, if any
  media_removed  INT UNSIGNED NOT NULL DEFAULT 0,
  details        VARCHAR(500) NULL,
  deleted_by     INT UNSIGNED NULL,
  deleted_at     DATETIME     NOT NULL,
  KEY ix_deletion_entity (entity_type, entity_id),
  KEY ix_deletion_time (deleted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
