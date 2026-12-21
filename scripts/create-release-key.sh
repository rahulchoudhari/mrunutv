#!/usr/bin/env bash
# Makes the MrunuTV release signing key once, on your own computer, and prints the four
# GitHub secrets to add (repo > Settings > Secrets and variables > Actions).
# Keep mrunutv-release.jks and its password safe: every future update must be signed with it.
set -euo pipefail
KEY="${1:-$HOME/mrunutv-release.jks}"
ALIAS="mrunutv"
[[ -e "$KEY" ]] && { echo "$KEY already exists. Use it, or pass another path." >&2; exit 1; }
command -v keytool >/dev/null 2>&1 || { echo "keytool not found. It comes with JDK 17." >&2; exit 1; }

keytool -genkeypair -v -keystore "$KEY" -alias "$ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=MrunuTV"
base64 < "$KEY" | tr -d '\n' > "$KEY.b64"

cat <<INFO

Key saved at: $KEY
Add these repository secrets on GitHub:
  MRUNUTV_KEYSTORE_BASE64   the contents of $KEY.b64   (then delete that .b64 file)
  MRUNUTV_KEYSTORE_PASSWORD the keystore password you just typed
  MRUNUTV_KEY_ALIAS         $ALIAS
  MRUNUTV_KEY_PASSWORD      the same password (keytool uses it for the key too)
On a Mac you can copy the first one with:  pbcopy < "$KEY.b64"
INFO
