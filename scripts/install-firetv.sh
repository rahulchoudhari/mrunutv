#!/usr/bin/env bash
# Installs MrunuTV on a Fire TV over Wi-Fi.
#
#   ./scripts/install-firetv.sh <fire-tv-ip> [path-to-apk] [--fresh]
#
# With no APK path, it downloads MrunuTV.apk from the latest GitHub Release of the repo in
# MRUNUTV_REPO (for example: export MRUNUTV_REPO=yourname/MrunuTv). A private repo needs the
# GitHub CLI (gh), signed in. --fresh uninstalls the old app first, which clears its saved
# provider, favourites and resume points; only needed when the signing key changed.
set -euo pipefail

usage() { echo "Usage: $0 <fire-tv-ip> [path-to-apk] [--fresh]" >&2; exit 1; }
[[ $# -ge 1 ]] || usage
TV_IP="$1"; shift
APK_PATH=""; FRESH=0
for arg in "$@"; do
  case "$arg" in
    --fresh) FRESH=1 ;;
    *) APK_PATH="$arg" ;;
  esac
done
DEVICE="${TV_IP}:5555"
PKG="com.mrunutv.player"

command -v adb >/dev/null 2>&1 || { echo "adb not found. Install Android platform-tools first." >&2; exit 1; }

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

adb -s "$DEVICE" shell am force-stop "$PKG" || true
if [[ $FRESH -eq 1 ]]; then adb -s "$DEVICE" uninstall "$PKG" || true; fi

if ! RESULT="$(adb -s "$DEVICE" install -r "$APK_PATH" 2>&1)"; then
  echo "$RESULT" >&2
  if grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE\|signatures do not match" <<<"$RESULT"; then
    echo "The app on the TV was signed with a different key. Run again with --fresh to replace it (this clears its saved settings)." >&2
  fi
  exit 1
fi
echo "$RESULT"
adb -s "$DEVICE" shell am start -n "$PKG/.MainActivity"
echo "MrunuTV is installed and open on the Fire TV."
