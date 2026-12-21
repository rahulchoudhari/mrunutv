#!/usr/bin/env bash
# Makes the MrunuTV release signing key once, on your own computer, and prints the four
# GitHub secrets to add (repo > Settings > Secrets and variables > Actions).
# Keep mrunutv-release.jks and its password safe: every future update must be signed with it.
set -euo pipefail
KEY="${1:-$HOME/mrunutv-release.jks}"
ALIAS="mrunutv"
[[ -e "$KEY" ]] && { echo "$KEY already exists. Use it, or pass another path." >&2; exit 1; }
# Find a working keytool. On a Mac, /usr/bin/keytool is only a stub when no Java is installed,
# so also look in JAVA_HOME, java_home, Android Studio's bundled JDK and Homebrew.
KEYTOOL=""
for k in \
  "${JAVA_HOME:+$JAVA_HOME/bin/keytool}" \
  "$(/usr/libexec/java_home 2>/dev/null)/bin/keytool" \
  "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool" \
  "$HOME/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool" \
  "/opt/homebrew/opt/openjdk@17/bin/keytool" "/opt/homebrew/opt/openjdk/bin/keytool" \
  "/usr/local/opt/openjdk@17/bin/keytool" "/usr/local/opt/openjdk/bin/keytool" \
  "$(command -v keytool 2>/dev/null)"; do
  if [[ -n "$k" && -x "$k" ]] && "$k" -help >/dev/null 2>&1; then KEYTOOL="$k"; break; fi
done
if [[ -z "$KEYTOOL" ]]; then
  echo "No Java found, and keytool needs one. Install it with:  brew install openjdk@17" >&2
  echo "(or install Android Studio, which includes Java), then run this again." >&2
  exit 1
fi

"$KEYTOOL" -genkeypair -v -keystore "$KEY" -alias "$ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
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
