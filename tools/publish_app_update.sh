#!/usr/bin/env bash
# Runs on the VPS. Takes the direct APK of an «Android Release» run, checks that it is ours and newer, and gives it to our server
# on the channel «جرّبها على هاتفي أولًا». The owner sends it to everyone from the dashboard. No key and no password is needed here.
#   usage: tools/publish_app_update.sh <run id> <news.txt> [--no-test-channel]      news.txt: «ما الجديد», three lines at most
set -euo pipefail
RUN="${1:?run id}"
NEWS="${2:?a file with «ما الجديد»}"
STATE=TEST
[ "${3:-}" = "--no-test-channel" ] && STATE=NEW

# The certificate of our release key: the hash that `apksigner verify --print-certs` gives for the signed 1.0.2.
OURS=1ddca7bfefdbaea4db87bbef438fa43e0531b7a7d5db304d38cf20035ebf5009
BT="${ANDROID_BUILD_TOOLS:-/opt/android-sdk/build-tools/35.0.0}"
GH="${GH:-/opt/github-cli/bin/gh}"
ROOT="${WADHAKKIR_ROOT:-/srv/wadhakkir}"
export WADHAKKIR_ENV="${WADHAKKIR_ENV:-$ROOT/.env}"
HERE="$(cd "$(dirname "$0")/.." && pwd)"
PHP_APP="${WADHAKKIR_APP:-$ROOT/app}"

fail() { echo "not published: $1" >&2; exit 1; }
[[ "$RUN" =~ ^[0-9]+$ ]] || fail "the run id is a number"
[ -s "$NEWS" ] || fail "$NEWS is empty"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
if [ -n "${APK_DIR:-}" ]; then cp "$APK_DIR"/*.apk "$WORK"/; else
  # Only a finished, green run of the release workflow on main.
  "$GH" run view "$RUN" -R Jerop0/WAZ --json workflowName,conclusion,headBranch \
    -q '[.workflowName,.conclusion,.headBranch]|join("|")' | grep -qx 'Android Release|success|main' || fail "run $RUN is not a green Android Release run on main"
  "$GH" run download "$RUN" -R Jerop0/WAZ -n wadhakkir-release -D "$WORK"
fi
shopt -s nullglob
apks=("$WORK"/*.apk)
[ "${#apks[@]}" -eq 1 ] || fail "${#apks[@]} APK files in the run"
APK="${apks[0]}"

CERTS="$("$BT/apksigner" verify --print-certs "$APK" | sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p' | sort -u)" || fail "the signature is not valid"
[ "$CERTS" = "$OURS" ] || fail "the certificate is not ours"
INFO="$("$BT/aapt2" dump badging "$APK")"
field() { sed -n "s/^package:.* $1='\([^']*\)'.*/\1/p" <<< "$INFO"; }
[ "$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<< "$INFO")" = com.wadhakkir ] || fail "the package is not com.wadhakkir"
grep -q "uses-permission: name='android.permission.REQUEST_INSTALL_PACKAGES'" <<< "$INFO" || fail "this is not the direct build: it could never update itself again"
grep -q "^application-debuggable" <<< "$INFO" && fail "a debug build"
CODE="$(field versionCode)"
NAME="$(field versionName)"
SDK="$(sed -n "s/^\(minSdkVersion\|sdkVersion\):'\([0-9]*\)'.*/\2/p" <<< "$INFO" | head -1)"
[ -n "$CODE" ] && [ -n "$NAME" ] && [ -n "$SDK" ] || fail "the version could not be read"

echo "run $RUN: $NAME ($CODE), Android SDK $SDK and newer, certificate ours"
# Compares the number with the earlier versions, copies the file, and only then writes the row that phones are given.
php "$PHP_APP/bin/publish-app.php" "$APK" "$CODE" "$NAME" "$SDK" "$STATE" "$NEWS"
chown -R www-data:www-data "$ROOT/app-files" 2>/dev/null || true
