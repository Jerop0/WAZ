-- Ordered optional media attachments of a post (image or audio; the existing video path is unchanged).
-- A post may have zero or more; one may be the primary (cover) item shown on feed cards.
CREATE TABLE IF NOT EXISTS post_attachments (
  post_id     CHAR(36)     NOT NULL,
  media_id    CHAR(36)     NOT NULL,
  kind        VARCHAR(16)  NOT NULL,                  -- IMAGE | AUDIO
  sort_order  INT          NOT NULL DEFAULT 0,
  is_primary  TINYINT(1)   NOT NULL DEFAULT 0,
  alt_text    VARCHAR(500) NULL,
  caption     VARCHAR(500) NULL,
  transcript  MEDIUMTEXT   NULL,
  created_at  DATETIME     NOT NULL,
  PRIMARY KEY (post_id, media_id),
  KEY ix_attach_post (post_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- One Posts system: حسن الخلق and النية are topics inside the POSTS section, not separate sections.
UPDATE topics SET section = 'POSTS' WHERE section IN ('CHARACTER', 'INTENTION');
UPDATE posts SET section = 'POSTS' WHERE section IN ('CHARACTER', 'INTENTION');
