-- The notification lines of the dashboard (src/LineBook.php). Additive only: no existing table changes and no
-- row is touched. The texts stay in editorial_items with their versions; these tables add what a line needs.

-- One row per line that was switched by hand, edited by hand, or written in the dashboard.
CREATE TABLE IF NOT EXISTS line_state (
  item_id     VARCHAR(64)  NOT NULL PRIMARY KEY,   -- editorial_items.item_id, or a line bundled in the app
  line_no     INT UNSIGNED NULL,                   -- number of a line written here (from 1001); bundled ones keep theirs
  is_on       TINYINT      NULL,                   -- 1 on, 0 off, NULL: as it is bundled or published
  edited      TINYINT      NOT NULL DEFAULT 0,     -- a person changed it: a later content import leaves it alone
  updated_by  INT UNSIGNED NULL,
  updated_at  DATETIME     NOT NULL,
  UNIQUE KEY ux_line_no (line_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- The order of the sections: scope "all", a moment ("after") or a moment and a prayer ("after:fajr").
CREATE TABLE IF NOT EXISTS line_layout (
  scope       VARCHAR(32)  NOT NULL PRIMARY KEY,
  sections    VARCHAR(120) NOT NULL,               -- comma separated, in order; a missing section is closed
  updated_by  INT UNSIGNED NULL,
  updated_at  DATETIME     NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
