-- Chunked, resumable video uploads. Each chunk is a small request (no PHP multipart limit, far below the
-- Cloudflare and nginx body limits); the assembled file is processed in the background (probe,
-- transcode when needed, poster) and becomes a media asset only when it is ready.
CREATE TABLE IF NOT EXISTS upload_sessions (
  upload_id      CHAR(36)     NOT NULL PRIMARY KEY,
  editor_id      INT UNSIGNED NULL,
  file_name      VARCHAR(255) NOT NULL,
  total_bytes    BIGINT UNSIGNED NOT NULL,
  received_bytes BIGINT UNSIGNED NOT NULL DEFAULT 0,
  status         VARCHAR(16)  NOT NULL DEFAULT 'receiving',  -- receiving | processing | ready | failed
  media_id       CHAR(36)     NULL,
  error          VARCHAR(300) NULL,
  created_at     DATETIME     NOT NULL,
  updated_at     DATETIME     NOT NULL,
  KEY ix_upload_status (status, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
