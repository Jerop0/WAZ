-- The approval of every text (src/Approvals.php). Additive only: no existing table changes and no row is touched.

-- What a person decided about a text he had in front of him. Rows are only added; the newest one of a text counts.
CREATE TABLE IF NOT EXISTS text_approvals (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  text_type     VARCHAR(16)  NOT NULL,             -- line | post | hadith | dhikr | fasting | other
  text_id       VARCHAR(64)  NOT NULL,
  state         VARCHAR(16)  NOT NULL,             -- approved | mistake | undone | fixed
  fingerprint   CHAR(64)     NOT NULL,             -- of everything people read of the text at that moment
  checks        VARCHAR(40)  NOT NULL DEFAULT '',  -- read,source,wording
  wrong         VARCHAR(40)  NOT NULL DEFAULT '',  -- what is wrong, for a mistake
  note          VARCHAR(2000) NOT NULL DEFAULT '',
  waits         TINYINT      NOT NULL DEFAULT 0,   -- approved, but a changed ayah, hadith or scholar's word still waits for the scholar
  hid           TINYINT      NOT NULL DEFAULT 0,   -- the text was also taken away from people
  account_id    INT UNSIGNED NULL,
  account_name  VARCHAR(120) NOT NULL DEFAULT '',  -- the name as it was
  account_role  VARCHAR(16)  NOT NULL DEFAULT '',
  created_at    DATETIME     NOT NULL,
  KEY ix_ta_text (text_type, text_id, id),
  KEY ix_ta_day (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Earlier texts of posts and hadiths, and the proposed corrections of the texts that are only inside the app.
CREATE TABLE IF NOT EXISTS text_versions (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  text_type     VARCHAR(16)  NOT NULL,
  text_id       VARCHAR(64)  NOT NULL,
  action        VARCHAR(16)  NOT NULL,             -- first | save | restore
  data          MEDIUMTEXT   NOT NULL,
  account_id    INT UNSIGNED NULL,
  account_name  VARCHAR(120) NOT NULL DEFAULT '',
  created_at    DATETIME     NOT NULL,
  KEY ix_tv_text (text_type, text_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Small things the dashboard remembers: the owner's switches (account 0), and for an account which explanations it has seen.
CREATE TABLE IF NOT EXISTS dashboard_state (
  account_id    INT UNSIGNED NOT NULL,
  name          VARCHAR(64)  NOT NULL,
  value         MEDIUMTEXT   NOT NULL,
  updated_at    DATETIME     NOT NULL,
  PRIMARY KEY (account_id, name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
