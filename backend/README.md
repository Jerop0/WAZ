# WADHAKKIR content backend

PHP 7.4 (no framework, no Composer dependencies) + MariaDB/MySQL. Serves the versioned content API
used by the Android app and an Arabic RTL dashboard for editors. See the root `README.md` for the
product-level picture; this file is the operator's guide.

## Layout

```
public/index.php      front controller (the only web-visible PHP)
src/                  Api, Dashboard, ContentService (the domain), Auth, MediaService, ...
migrations/           numbered, append-only SQL (bin/migrate.php applies each once)
bin/                  migrate, create-editor, publish-scheduled, export, import
tests/run.php         API/domain/security tests (needs a throwaway *_test database)
deploy/               deploy.sh + PROPOSED nginx / php-fpm / cron files (not installed)
```

## Isolation on the shared VPS

Everything lives under `/srv/wadhakkir` (`.env`, `app` -> `releases/<ts>`, `media`, `sessions`).
Database `wadhakkir_content` and user `wadhakkir_app@localhost` have no access to any other
database; MariaDB listens on `127.0.0.1` only. The deploy script never touches nginx, PHP-FPM, DNS
or other sites.

## Setup (what was done on this VPS)

```bash
# 1. database + user (as DB root)
mysql -e "CREATE DATABASE wadhakkir_content CHARACTER SET utf8mb4;
          CREATE USER 'wadhakkir_app'@'localhost' IDENTIFIED BY '<generated>';
          GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,INDEX,DROP ON wadhakkir_content.* TO 'wadhakkir_app'@'localhost';"
# 2. config outside Git (mode 600)
cp backend/.env.example /srv/wadhakkir/.env   # then fill in the real values
# 3. stage a release and migrate
backend/deploy/deploy.sh
# 4. first editor (password is prompted)
WADHAKKIR_ENV=/srv/wadhakkir/.env php /srv/wadhakkir/app/bin/create-editor.php you@example.org "Name" admin
```

Making it public (⏳ needs the owner): DNS record -> TLS certificate -> install
`deploy/nginx-wadhakkir-content.conf.example` (+ the dedicated FPM pool) -> `nginx -t` -> reload.
The dashboard refuses plain HTTP unless `APP_ENV=local`.

## Tests

```bash
WADHAKKIR_TEST_ENV=/srv/wadhakkir/.env.test php backend/tests/run.php
```

`WADHAKKIR_TEST_SHARD=2/4` runs one part of four, so the parts can run side by side on separate `*_test` databases.

The runner refuses to start unless `DB_NAME` ends in `_test` (it truncates every table).
Covers: migrations, versioning (v1.0 -> v1.1 -> v2.0), stable ids, ordering and paging of the change
log, ETags, atomic publication and rollback, tombstones, reposts vs plain edits, drafts, scheduling,
authentication (hashing, lockout, throttling, CSRF, HTTPS, roles), input validation and injection,
upload validation, path traversal, Range/ETag media serving, export/import.

## Publication model

Every visible change is one row of `content_changes` with a strictly increasing global revision,
written in the same transaction as the data it describes (the manifest row is locked
`FOR UPDATE` while the revision is allocated). Clients that read revision N can rely on everything up to
N being complete. Edits to a published post are held as a pending draft until "publish"; publishing
raises that post's revision, and only the "notify users" option (or a repost) makes it re-deliverable.
Old revisions are kept in `content_revisions` (full text) for audit; `content_changes` is the feed.

Lifecycle (`src/ContentLifecycle.php`, migration `003_deletion.sql`):
- **Archive and unpublish** keep everything and write a tombstone. **Restore** republishes with the
  next revision.
- **Permanent delete:**
  - removes the post row and its `content_revisions`;
  - writes a tombstone with `{"reason":"deleted"}`;
  - rewrites the post's earlier `content_changes` rows (and its reposts') into body-less tombstones,
    keeping their revision numbers so the log stays contiguous;
  - records a row in `deletion_records` (no body);
  - deletes media rows inside the transaction and files only after commit, and only for media that
    no post or draft references (a video takes its poster and stored original with it).
- **Topic deletion** requires `archive` or `delete` for its posts.

## Dashboard

Written for an owner who is not a programmer: no JSON, codes, UTC times or revision numbers on any page (a test checks
every page). `src/EditorialForms.php` turns the JSON fields and `{placeholders}` into labelled inputs and back; a field
the editor did not change is stored byte for byte as it was. `src/CairoTime.php` shows and reads Cairo time. The API is
unchanged and stays in UTC.

Notification lines (`src/LineBook.php`, `src/LineDashboard.php`, migration `008_notification_lines.sql`): every text of a
notification with its fixed number, type, times, source and history. `data/lines_bundled.json` is the app's own library, written
by `tools/content/build_review_files.py`; `GET /api/v1/lines` returns only what differs from it. `bin/adopt-old-pages.php` brings
the texts of the two old pages (names, intentions) into the lines once.

Scheduled posts: the first `/api/v1/manifest` request after the chosen time publishes them. The cron entry in
`deploy/cron.example` is optional.

## Production status

Deployed 2026-12-25: release `20261224210952` (the simple dashboard; record in `progress/TASK-dashboard-simple.md`). Earlier evidence, backups and rollback:
`docs/BACKEND_COMPATIBILITY_REPORT.md`. CI runs the media tests with FFmpeg (a skip fails the build) and parses every file on PHP 7.4.

## Portability

`bin/export.php > export.json` / `bin/import.php export.json` (empty target only, one transaction).
Accounts and password hashes are never exported. Media bytes are copied separately and URLs rewritten.
