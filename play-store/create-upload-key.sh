#!/usr/bin/env bash
# The OWNER runs this once, on their own computer or the VPS. It creates the Google Play upload key and
# four values for GitHub. Nothing is printed, uploaded or committed.
#   usage: bash create-upload-key.sh [folder]      (default: ~/wadhakkir-signing)
set -euo pipefail
DIR="${1:-$HOME/wadhakkir-signing}"
command -v keytool >/dev/null || { echo "Install a JDK first (keytool is missing)."; exit 1; }
[ -e "$DIR/upload.jks" ] && { echo "$DIR/upload.jks already exists. It was not changed."; exit 1; }
if git -C "$(dirname "$DIR")" rev-parse --is-inside-work-tree >/dev/null 2>&1; then echo "Choose a folder outside any Git repository."; exit 1; fi
umask 077; mkdir -p "$DIR/github-secrets"
export WAZ_PASS="$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9')"
keytool -genkeypair -keystore "$DIR/upload.jks" -storetype PKCS12 -alias upload -keyalg RSA -keysize 4096 \
  -validity 10950 -storepass:env WAZ_PASS -keypass:env WAZ_PASS -dname "CN=WaZaker upload" >/dev/null 2>&1
cd "$DIR/github-secrets"
base64 < ../upload.jks | tr -d '\n' > WAZ_KEYSTORE_BASE64
printf %s "$WAZ_PASS" > WAZ_KEYSTORE_PASSWORD
printf %s "$WAZ_PASS" > WAZ_KEY_PASSWORD
printf %s upload > WAZ_KEY_ALIAS
echo "Done. Add each file in $DIR/github-secrets as a GitHub Actions secret with the same name."
echo "Then keep a private backup of $DIR. Losing it means asking Google to reset the upload key."
