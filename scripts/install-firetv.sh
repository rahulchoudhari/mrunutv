#!/usr/bin/env bash
# Installs MrunuTV on a Fire TV over Wi-Fi.
#
#   ./scripts/install-firetv.sh <fire-tv-ip> [path-to-apk] [--fresh]
#       [--host <server-url> --user <username> [--password <password>]]
#
# --host and --user set your IPTV provider on the TV, so you don't have to type it with the remote.
# Leave out --password to be asked for it, which keeps it out of your shell history. The values can
# also come from MRUNUTV_HOST, MRUNUTV_USER and MRUNUTV_PASSWORD.
#
# With no APK path, it downloads MrunuTV.apk from the latest GitHub Release of the repo in
# MRUNUTV_REPO (for example: export MRUNUTV_REPO=yourname/MrunuTv). A private repo needs the
# GitHub CLI (gh), signed in. --fresh uninstalls the old app first, which clears its saved
# provider, favourites and resume points; only needed when the signing key changed.
set -euo pipefail

usage() { echo "Usage: $0 <fire-tv-ip> [path-to-apk] [--fresh] [--host <url> --user <name> [--password <password>]]" >&2; exit 1; }
[[ $# -ge 1 ]] || usage
TV_IP="$1"; shift
APK_PATH=""; FRESH=0
HOST="${MRUNUTV_HOST:-}"; USERNAME_ARG="${MRUNUTV_USER:-}"; PASSWORD_ARG="${MRUNUTV_PASSWORD:-}"
while [[ $# -gt 0 ]]; do
  case "$1" in
    --fresh) FRESH=1; shift ;;
    --host|--user|--password)
      [[ $# -ge 2 && -n "$2" ]] || { echo "$1 needs a value." >&2; usage; }
      case "$1" in
        --host) HOST="$2" ;;
        --user) USERNAME_ARG="$2" ;;
        --password) PASSWORD_ARG="$2" ;;
      esac
      shift 2 ;;
    -*) echo "Unknown option: $1" >&2; usage ;;
    *) APK_PATH="$1"; shift ;;
  esac
done
SET_PROVIDER=0
if [[ -n "$HOST$USERNAME_ARG$PASSWORD_ARG" ]]; then
  [[ -n "$HOST" && -n "$USERNAME_ARG" ]] || { echo "To set the provider, give both --host and --user." >&2; exit 1; }
  if [[ -z "$PASSWORD_ARG" && -t 0 ]]; then
    read -rsp "IPTV password: " PASSWORD_ARG; echo
  fi
  [[ -n "$PASSWORD_ARG" ]] || { echo "No password given. Use --password or MRUNUTV_PASSWORD." >&2; exit 1; }
  SET_PROVIDER=1
fi
# Base64 keeps any character in a password safe on its way through the shells.
b64() { printf '%s' "$1" | base64 | tr -d '\r\n'; }
DEVICE="${TV_IP}:5555"
PKG="com.mrunutv.player"

# Use adb from PATH, the Android SDK, or a private copy in the project's .tools folder.
# The private copy is Google's platform-tools, downloaded once; nothing is installed system-wide.
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TOOLS_DIR="$PROJECT_ROOT/.tools"
if command -v adb >/dev/null 2>&1; then
  ADB="$(command -v adb)"
elif [[ -x "${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb" ]]; then
  ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
elif [[ -x "$TOOLS_DIR/platform-tools/adb" ]]; then
  ADB="$TOOLS_DIR/platform-tools/adb"
else
  case "$(uname -s)" in
    Darwin) OS=darwin ;;
    Linux) OS=linux ;;
    *) echo "Unsupported system for the automatic adb download. Install Android platform-tools." >&2; exit 1 ;;
  esac
  echo "adb not found. Downloading Google's platform-tools into $TOOLS_DIR (about 15 MB, once) ..."
  mkdir -p "$TOOLS_DIR"
  curl -fL -o "$TOOLS_DIR/platform-tools.zip" "https://dl.google.com/android/repository/platform-tools-latest-${OS}.zip"
  unzip -q -o "$TOOLS_DIR/platform-tools.zip" -d "$TOOLS_DIR"
  rm -f "$TOOLS_DIR/platform-tools.zip"
  ADB="$TOOLS_DIR/platform-tools/adb"
fi
adb() { "$ADB" "$@"; }

if [[ -z "$APK_PATH" ]]; then
  [[ -n "${MRUNUTV_REPO:-}" ]] || { echo "Give an APK path, or set MRUNUTV_REPO=owner/repo to download the latest release." >&2; exit 1; }
  APK_PATH="$(mktemp -d)/MrunuTV.apk"
  echo "Downloading the latest MrunuTV.apk from $MRUNUTV_REPO ..."
  if command -v gh >/dev/null 2>&1; then
    gh release download --repo "$MRUNUTV_REPO" --pattern MrunuTV.apk --output "$APK_PATH" --clobber
  else
    curl -fL -o "$APK_PATH" "https://github.com/${MRUNUTV_REPO}/releases/latest/download/MrunuTV.apk"
  fi
fi
[[ -f "$APK_PATH" ]] || { echo "APK not found at: $APK_PATH" >&2; exit 1; }

echo "Connecting to the Fire TV at $DEVICE ..."
OUT="$(adb connect "$DEVICE" 2>&1 || true)"; echo "$OUT"
if ! adb devices | grep -q "^${DEVICE}[[:space:]]*device"; then
  cat >&2 <<HINT
Couldn't connect to the Fire TV at $TV_IP.
  - Check the IP on the TV: Settings > My Fire TV > About > Network.
  - Turn on ADB debugging: Settings > My Fire TV > Developer Options.
  - "Connection refused" usually means ADB debugging is off. "Timed out" usually means a wrong IP,
    the TV asleep, or the computer on a different Wi-Fi network.
  - If the TV asks to allow debugging from this computer, choose Always allow, then run this again.
HINT
  exit 1
fi

echo "Stopping any running instance ..."
adb -s "$DEVICE" shell am force-stop "$PKG" || true
if [[ $FRESH -eq 1 ]]; then
  echo "Uninstalling existing app (--fresh) ..."
  adb -s "$DEVICE" uninstall "$PKG" || true
fi

APK_SIZE="$(du -h "$APK_PATH" | cut -f1 | tr -d '[:space:]')"
echo "Pushing and installing the APK (${APK_SIZE}); this can take 30-60 seconds ..."
# Some adb versions exit 0 even when the install fails, so check the output as well.
INSTALL_OK=1
RESULT="$(adb -s "$DEVICE" install -r "$APK_PATH" 2>&1)" || INSTALL_OK=0
if [[ $INSTALL_OK -eq 0 ]] || grep -qE "^Failure|INSTALL_FAILED" <<<"$RESULT"; then
  echo "$RESULT" >&2
  if grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE\|signatures do not match" <<<"$RESULT"; then
    echo "The app on the TV was signed with a different key. Run again with --fresh to replace it (this clears its saved settings)." >&2
  fi
  exit 1
fi
echo "$RESULT"
if [[ $SET_PROVIDER -eq 1 ]]; then
  echo "Setting your provider and launching MrunuTV ..."
  # am reports most errors in its output, not its exit code.
  OUT="$(adb -s "$DEVICE" shell am start -n "$PKG/.ProviderSetupActivity" \
    --es host_b64 "$(b64 "$HOST")" --es user_b64 "$(b64 "$USERNAME_ARG")" --es pass_b64 "$(b64 "$PASSWORD_ARG")" 2>&1)" || OUT="Error: $OUT"
  if grep -qE "Error|Exception" <<<"$OUT"; then
    adb -s "$DEVICE" shell am start -n "$PKG/.MainActivity" >/dev/null || true
    echo "MrunuTV is installed, but the provider couldn't be set. This needs a MrunuTV version that supports" >&2
    echo "--host; otherwise enter the provider on the TV in Settings > Source." >&2
    exit 1
  fi
else
  echo "Launching MrunuTV ..."
  adb -s "$DEVICE" shell am start -n "$PKG/.MainActivity"
fi
echo "MrunuTV is installed and open on the Fire TV."
