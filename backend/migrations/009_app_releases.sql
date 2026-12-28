-- The versions of the Android app that come from us (src/AppReleases.php). Additive only. The APK files stay outside the web
-- root; a row is written after its file is in place, so a phone is never offered a file that is not there.
CREATE TABLE IF NOT EXISTS app_releases (
  version_code  INT UNSIGNED NOT NULL PRIMARY KEY,
  version_name  VARCHAR(40)  NOT NULL,
  min_sdk       INT UNSIGNED NOT NULL,
  size_bytes    INT UNSIGNED NOT NULL,
  sha256        CHAR(64)     NOT NULL,
  notes_ar      TEXT         NOT NULL,              -- «ما الجديد», one line each, three at most
  state         VARCHAR(8)   NOT NULL,              -- NEW, TEST (the owner's phone), ALL, STOPPED
  created_at    DATETIME     NOT NULL,
  updated_at    DATETIME     NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
