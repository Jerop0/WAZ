-- Bundled-content adoption + hadith collection.
ALTER TABLE posts ADD COLUMN legacy_local_id INT NULL;
CREATE UNIQUE INDEX uq_posts_legacy ON posts (legacy_local_id);

CREATE TABLE IF NOT EXISTS hadith (
  hadith_id      CHAR(36)     NOT NULL PRIMARY KEY,
  collection     VARCHAR(200) NOT NULL,
  number_text    VARCHAR(40)  NULL,
  text           MEDIUMTEXT   NOT NULL,
  grade          VARCHAR(300) NULL,
  narrator       VARCHAR(300) NULL,
  source         VARCHAR(500) NULL,
  explanation    MEDIUMTEXT   NULL,
  topic_id       VARCHAR(64)  NULL,
  status         VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
  revision       INT UNSIGNED NOT NULL DEFAULT 0,
  checksum       CHAR(64)     NULL,
  sort_order     INT          NOT NULL DEFAULT 0,
  created_at     DATETIME     NOT NULL,
  updated_at     DATETIME     NOT NULL,
  KEY ix_hadith_collection (collection, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
