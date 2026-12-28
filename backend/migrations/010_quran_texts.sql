-- The texts of the Quran page (src/QuranTexts.php): each is asked from its source once and then given to every phone from here.
-- Additive only.
CREATE TABLE IF NOT EXISTS quran_texts (
  work        VARCHAR(48)  NOT NULL,
  place       VARCHAR(16)  NOT NULL,                -- "67", "67:1", "67:1:2" or "p350"
  found       TINYINT      NOT NULL,                -- 0: the source says that it has nothing here
  body        MEDIUMTEXT   NOT NULL,                -- exactly as the source sent it
  word        VARCHAR(120) NOT NULL DEFAULT '',     -- the word that the answer is about
  version     VARCHAR(40)  NOT NULL DEFAULT '',
  fetched_at  DATETIME     NOT NULL,
  PRIMARY KEY (work, place)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- What the dashboard changes, and how each source has been answering.
CREATE TABLE IF NOT EXISTS quran_sources (
  name        VARCHAR(48)  NOT NULL PRIMARY KEY,    -- a book, a translation, a voice, or "source:surah"
  is_on       TINYINT      NOT NULL DEFAULT 1,
  address     VARCHAR(200) NOT NULL DEFAULT '',
  version     VARCHAR(40)  NOT NULL DEFAULT '',
  ok_at       DATETIME     NULL,
  failed_at   DATETIME     NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
