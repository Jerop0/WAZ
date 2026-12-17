# Production backend compatibility (Ramadan and post media)

Checked 2026-12-17. No secrets are recorded here.

## Result

**Deployed on 2026-12-17 at 10:55 UTC.** Release `20261217105525` (backend of `main` `7d4466f`, identical to the tested
`23c6626` except the README). Migration 005 applied. PHP-FPM gracefully reloaded.

| Check after deployment | Result |
|---|---|
| `GET /api/v1/ramadan` | 200, JSON identical to the copy bundled in the app, Egypt 2027-02-08 `expected`, ETag, 304 on revalidation |
| `GET /api/v1/manifest`, `/changes` | 200, revision 186, paging and an empty delta from 186 correct |
| Content | 40 posts (now all in `POSTS`), 6 media files, revision 186: unchanged |
| `post_attachments` | table present, empty |
| Media | 200 with matching SHA-256, 206 for ranges, 304 for a known ETag (checked before the deployment, same code) |

Older `post` changes in the feed have no `attachments` field because they were published before 005; the app treats a missing
field as "no attachments". The next publication of a post includes it.

`amporia.net` returned HTTP 500 after the reload. Its own error log shows the same PHP parse error in
`/var/www/html/classes/configlua.php` since midnight, long before this deployment. Not related, not touched.

Backups: `/srv/wadhakkir/backups/20261217T040306Z-before-005` and `/srv/wadhakkir/backups/20261217T105524Z-before-005`.
Rollback: point `/srv/wadhakkir/app` back to `releases/20261208132821` and reload PHP-FPM; the new table does not disturb old code.

## Before the deployment (kept for the record)

Production ran `e6e74d0` without migration 005; `/api/v1/ramadan` returned 404.

## Fixed in `main` (`23c6626`)

- Content export left out `post_attachments`, so moving the platform would have lost every image and audio attachment.
- Import refused the `sha256` column, so no export that contained media could be restored.
- The app used its cached Ramadan dates even when the APK had newer ones.

Backend tests: 58 of 58 locally on the disposable database, and the GitHub "Backend tests" run #15 passed. New: upgrade
from a database before 005, audio attachment, dashboard attachment lifecycle with sign-in and CSRF, export round trip.

## Backup and rehearsal

- Backup: `/srv/wadhakkir/backups/20261217T040306Z-before-005` (database dump, media archive, checksums, previous release path). Root only.
- The dump was restored into the disposable `_test` database and all nine content tables matched by checksum.
- 005 was applied to that copy. Posts, revisions, media, change log, accounts and hadith were unchanged. Only the
  section of 17 posts and 3 topics became `POSTS`. The copy was then wiped by the test suite.

If editors publish anything before the deployment, take a new backup first.

## Runbook for the owner

```bash
cd /WAZ && git fetch origin && git status --short backend      # must print nothing for backend/
# 1. fresh backup (only if content changed since 2026-12-17)
B=/srv/wadhakkir/backups/$(date -u +%Y%m%dT%H%M%SZ)-before-005; umask 077; mkdir -p "$B"
mysqldump --single-transaction --routines --hex-blob wadhakkir_content | gzip > "$B/wadhakkir_content.sql.gz"
tar -C /srv/wadhakkir -czf "$B/media.tar.gz" media; readlink -f /srv/wadhakkir/app > "$B/live-release.txt"
# 2. release and migration (atomic switch; keeps the five latest releases)
umask 022; backend/deploy/deploy.sh
# 3. workers keep the old release until a graceful reload. This pool also serves the other sites.
systemctl reload php7.4-fpm
# 4. checks
readlink -f /srv/wadhakkir/app
mysql -N -e "SELECT MAX(version) FROM wadhakkir_content.schema_migrations"      # 005_attachments_ramadan
curl -s https://wazaker.amporia.net/api/v1/ramadan | head -c 600                  # status must stay "expected"
curl -s https://wazaker.amporia.net/api/v1/manifest
```

Rollback of the code: `ln -sfn /srv/wadhakkir/releases/20261208132821 /srv/wadhakkir/app.next && mv -Tf /srv/wadhakkir/app.next
/srv/wadhakkir/app`, then the same reload. The new table does not disturb the old code.

After the deployment, sign in to the dashboard and attach one image and one audio file to a test post, then check them on a phone.
