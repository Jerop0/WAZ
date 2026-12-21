#!/usr/bin/env bash
# Stages a release of the backend inside the isolated /srv/wadhakkir tree and migrates its database.
# It never touches nginx, PHP-FPM, DNS, or any other site. Idempotent; safe to re-run.
#   usage: backend/deploy/deploy.sh            (run from a checkout, as a user that can write /srv/wadhakkir)
set -euo pipefail
HERE="$(cd "$(dirname "$0")/.." && pwd)"
ROOT="${WADHAKKIR_ROOT:-/srv/wadhakkir}"
ENV_FILE="${WADHAKKIR_ENV:-$ROOT/.env}"
[ -f "$ENV_FILE" ] || { echo "missing $ENV_FILE (copy backend/.env.example there and fill it in)"; exit 1; }
STAMP="$(date -u +%Y%m%d%H%M%S)"
REL="$ROOT/releases/$STAMP"
mkdir -p "$REL" "$ROOT/media" "$ROOT/sessions"
# Code only: no tests, no .env, no uploads.
tar -C "$HERE" --exclude='./tests' --exclude='./.env*' -cf - . | tar -C "$REL" -xf -
WADHAKKIR_ENV="$ENV_FILE" php "$REL/bin/migrate.php"
WADHAKKIR_ENV="$ENV_FILE" php "$REL/bin/import-editorial.php"   # drafts only, once per item; never publishes or overwrites
ln -sfn "$REL" "$ROOT/app.next" && mv -Tf "$ROOT/app.next" "$ROOT/app"   # atomic switch
# Optionally keep only the 5 most recent releases for rollback. Ordered by the timestamped NAME,
# never by mtime: tar restores the checkout's old directory mtime, which once made the release just
# deployed look like the oldest and deleted it from under the live symlink. The live release is never removed.
# Pruning is opt-in (WADHAKKIR_PRUNE_RELEASES=1) so a rollback target is never removed by surprise.
if [ "${WADHAKKIR_PRUNE_RELEASES:-0}" = "1" ]; then
  ls -1d "$ROOT"/releases/* | sort -r | tail -n +6 | grep -vxF "$REL" | xargs -r rm -rf
else
  echo "old releases kept (set WADHAKKIR_PRUNE_RELEASES=1 to keep only the 5 newest)"
fi
echo "deployed $STAMP -> $ROOT/app"
echo "NEXT: gracefully reload PHP-FPM (systemctl reload php7.4-fpm) - running FPM workers keep the previous"
echo "      release resolved through the 'app' symlink (OPcache/realpath cache) until they are reloaded."
