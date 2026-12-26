# MrunuTV

An IPTV player for Fire TV and Android TV, built with Kotlin, Jetpack Compose and AndroidX Media3. It works with any Xtream Codes provider: Live TV, Movies and Series, with a home screen of Continue Watching and Recently Added rows, poster browsing, full-screen search, favourites, a language filter, audio and subtitle choice, a catalog that syncs itself every 12 hours, and updates from inside the app.

MrunuTV comes with no provider built in. You enter your own server, username and password on first launch.

Website: **[rahulchoudhari.github.io/mrunutv](https://rahulchoudhari.github.io/mrunutv/)**. What changed in each version is in the [Changelog](CHANGELOG.md). MrunuTV is free; if you enjoy it, you can [buy me a coffee ☕](#buy-me-a-coffee-).

## Install on a Fire TV

### 1. Prepare the Fire TV (once)

1. Open **Settings > My Fire TV > Developer Options**. If you don't see Developer Options, open **Settings > My Fire TV > About** and press OK on the device name 7 times.
2. Turn on **ADB debugging**.
3. To install with the Downloader app, also turn on **Install unknown apps** for Downloader.
4. So MrunuTV can install its own updates: on Fire OS 7 and later, the first update asks you to turn on **Install unknown apps** for MrunuTV; on older Fire TVs, turn on **Apps from Unknown Sources** in Developer Options.
5. Note the Fire TV's IP address under **Settings > My Fire TV > About > Network**.

### 2. Install the app

Choose one of these. Each one installs the latest release from this repo.

**From the Fire TV, with no computer**

1. Install **Downloader** from the Amazon Appstore.
2. In Downloader, open `https://github.com/rahulchoudhari/mrunutv/releases/latest/download/MrunuTV.apk` and press Install.

**From a Mac or Linux computer** on the same Wi-Fi as the TV

```bash
git clone https://github.com/rahulchoudhari/mrunutv.git
cd mrunutv
MRUNUTV_REPO=rahulchoudhari/mrunutv ./scripts/install-firetv.sh <fire-tv-ip>
```

**From a Windows computer** on the same Wi-Fi as the TV (PowerShell)

```powershell
git clone https://github.com/rahulchoudhari/mrunutv.git
cd mrunutv
powershell -ExecutionPolicy Bypass -File .\scripts\install-firetv.ps1 -TvIp <fire-tv-ip> -Repo rahulchoudhari/mrunutv
```

The scripts need only `adb`. If the computer doesn't have it, they download Google's platform-tools once into the project's `.tools` folder; nothing is installed system-wide. The first time, the TV asks whether to allow debugging from the computer: choose **Always allow** and run the script again.

**Set your provider at the same time** (optional), so you don't have to type it with the remote:

```bash
MRUNUTV_REPO=rahulchoudhari/mrunutv ./scripts/install-firetv.sh <fire-tv-ip> --host http://example.com:8080 --user myname
```

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\install-firetv.ps1 -TvIp <fire-tv-ip> -Repo rahulchoudhari/mrunutv -ProviderHost http://example.com:8080 -ProviderUser myname
```

The script asks for the password. To pass it as an argument, add `--password '...'` (Mac, Linux) or `-ProviderPassword '...'` (Windows); it then stays in your shell history.

To install an APK you already downloaded, pass its path instead: `./scripts/install-firetv.sh <fire-tv-ip> ~/Downloads/MrunuTV.apk`

### 3. First launch

MrunuTV opens a **Welcome** screen. Enter the server address, username and password from your IPTV provider and press **Save & Reload**. They're saved only on the TV, and you can change them later in **Settings > Source**.

## Using MrunuTV

- **Home** shows a rotating banner of new titles, then Continue Watching (Movies and Series), then Recently Added. Each row ends with a View All card.
- **Continue Watching:** a finished episode is replaced by the next one ("Up next"). Hold **OK** (or press **Menu**) on a card to remove it.
- **Settings > Languages:** pick the languages you watch. Home shows only those; Movies, Series and Search show them first, with a **Languages: Mine / All** switch. Titles with no language always show.
- **Settings > Appearance** changes the skin, highlight color and text size; **Settings > Source** changes your provider.
- **Back** twice on the home screen closes the app.

## Updating

From 23.0.8 on, MrunuTV updates itself: once a day it checks for a new release and shows **Update available**. Choose **Update now**, then press **Install** on the Fire TV screen that opens. You can also check any time in **Settings > Updates**. Your provider, favourites and resume points are kept.

To update an older version, install the new release the same way as the first time.

If the install fails with "signatures do not match", the app on the TV was signed with a different key (for example a build from before 23.0). Add `--fresh` on Mac or Linux, or `-Fresh` on Windows, to replace it. This clears the app's saved settings once.

## Troubleshooting

| What you see | What it usually means |
| --- | --- |
| `Connection refused` | ADB debugging is off on the TV, or the IP belongs to another device. |
| `Operation timed out` | Wrong IP, the TV is asleep, or the computer is on a different Wi-Fi network. |
| `unauthorized` | Accept the "Allow USB debugging" prompt on the TV, then run the script again. |
| Update downloads but no Install screen appears, or it says installing is blocked | Allow MrunuTV to install apps (see step 4 of "Prepare the Fire TV"), then choose **Update now** again. |
| Old or blurry icon on the Fire TV home screen | Restart the Fire TV once (Settings > My Fire TV > Restart); it caches app images. |

## For maintainers

### Releases are built by GitHub Actions

A push to `main` that changes the app (`app/` or the Gradle build files) runs `.github/workflows/release.yml`. Changes to the README, CHANGELOG, website (`docs/`), scripts or the workflow itself don't make a release; to build anyway, run the workflow from the **Actions** tab. The workflow installs Java 17, uses the runner's Android SDK and Gradle 8.11.1, builds a signed APK, and publishes it as a new GitHub Release named `v23.0.<build number>`, marked Latest. A tag such as `v24.0` makes a release with that exact version. Raise `BASE_VERSION` in the workflow when you start a new major version.

GitHub's servers can't reach a TV on your home network, so installing always happens from the TV or from a computer at home.

### Signing key (once)

Android only installs an update over an existing app when both are signed with the same key, so every release must use the same key. The key is never in the repo or the APK.

1. On your computer, run `./scripts/create-release-key.sh`. It needs Java, and finds Android Studio's or Homebrew's (`brew install openjdk@17`).
2. In the repo, open **Settings > Secrets and variables > Actions** and add the four secrets it prints: `MRUNUTV_KEYSTORE_BASE64`, `MRUNUTV_KEYSTORE_PASSWORD`, `MRUNUTV_KEY_ALIAS`, `MRUNUTV_KEY_PASSWORD`.
3. Keep the `.jks` file and its password somewhere safe, and delete the `.b64` file. If the key is lost, users have to reinstall with `--fresh`.

### Building on your own computer

Requires JDK 17, the Android SDK and Gradle 8.11.1.

```bash
./scripts/build-install-firetv.sh <fire-tv-ip>
```

This runs `assembleRelease` and installs the APK. Without a release key it signs with the debug key, which can't update a release build. To sign locally with the release key, put the four `MRUNUTV_*` values, with `MRUNUTV_KEYSTORE` as the path to the `.jks`, in `~/.gradle/gradle.properties`, never in the project.

### How catalog sync works

Live TV, Movies and Series are saved on the device after each sync. The next sync runs 12 hours after the last successful one (WorkManager, network required), or when you press Sync. Each sync first asks the server whether the catalog changed, skips catalogs whose content is identical, and otherwise compares the new list with the saved one, marking new titles for 3 days. WorkManager 2.10.5 is used to keep the API 22 minimum.

## Buy me a coffee ☕

MrunuTV is free. If you enjoy it and would like to say thanks, you can send a tip. It's for the app only, not for channels or any IPTV subscription.

- PayPal: [paypal.me/rahulchoudhari85](https://www.paypal.me/rahulchoudhari85)
- Venmo: [venmo.com/u/rchoudhari](https://venmo.com/u/rchoudhari)

On the TV, **Settings > Support** shows both as QR codes to scan with your phone.

## License

MrunuTV is free and was made for fun. It's released under the [MIT License](LICENSE): anyone can use, copy, change and share it, with no warranty. It contains no channels or other content; you bring your own IPTV provider and are responsible for using it lawfully.
