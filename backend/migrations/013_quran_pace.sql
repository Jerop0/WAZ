-- How fast a source of the Quran texts may be asked (src/QuranTexts.php). Shared by every phone and the collector. Additive only.
CREATE TABLE IF NOT EXISTS quran_pace (
  source      VARCHAR(48)   NOT NULL PRIMARY KEY,
  next_at     DECIMAL(14,3) NOT NULL DEFAULT 0,     -- no request before this moment
  rest_until  DECIMAL(14,3) NOT NULL DEFAULT 0,     -- the source said «too fast»
  phone_at    DECIMAL(14,3) NOT NULL DEFAULT 0      -- the last time a reader had to wait for the source
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
