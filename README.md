# MrunuTV

Native Android TV IPTV player built with Kotlin, Jetpack Compose, and AndroidX Media3.

## v20 changes

- Adds persistent 12-hour automatic catalog refresh using WorkManager.
- Refreshes Live TV, Movies, and Series catalogs when a network connection is available.
- Starts the 12-hour countdown after a successful first catalog load or manual refresh.
- Retries failed background syncs with exponential backoff; unsuccessful runs do not advance the successful-sync timestamp.
- Reschedules the next run 12 hours after a successful background sync.
- Reloads cached catalog data in the UI when the app resumes after a background sync.
- Disables Android application-data backup to avoid copying IPTV account credentials into device/cloud backups.
- Stops accepting server URL and credential overrides from arbitrary external activity intents; account settings remain managed inside the app.

## Build and install on Fire TV

Requires JDK 17, Android SDK, Gradle 8.11.1 (only needed to generate the wrapper when it is absent), and ADB.

From the project root:

```bash
./scripts/build-install-firetv.sh <fire-tv-ip>
```

The script configures `local.properties`, generates missing Gradle wrapper files if a local Gradle installation is available, runs `clean assembleRelease`, then installs and launches the APK. The installer uses application ID `com.mrunutv.player` and force-stops that same package before installing.

## Automatic sync behavior

After a catalog is first downloaded or manually refreshed successfully, MrunuTV schedules a background refresh 12 hours later. The task requires a network connection and is persisted by WorkManager across process restarts and device reboots. Android may defer execution slightly due to power-management and scheduling policies, and an explicit Android Force stop prevents background execution until the app is opened again. All three catalogs are refreshed together. If a refresh fails, WorkManager retries with exponential backoff.

WorkManager 2.10.5 is used to preserve compatibility with the app's existing API 22 minimum. WorkManager 2.11 raised its minimum to API 23, and 2.12 raised it to API 24.

## v21.0.2 branding update

- Added the supplied “Life is Better with TV – MrunuTV” artwork to the main dashboard as a dedicated brand panel.
- Kept the existing custom launcher icon and Fire TV banner assets.
- Updated Android version to 21.0.2 (versionCode 22).

## v21.0.3 remote and search fixes

- Search boxes no longer open the on-screen keyboard just because the remote's focus lands on them. Highlight a search box and press OK to type; press the keyboard's Search key or move away to go back to browsing.
- Master Search opens the keyboard only when you open it from the Search button with an empty query, not when you come back from the player.
- After closing the player, focus returns to the channel, movie or episode you were watching (in Master Search, a section list or a series), and the selected category is kept.
- The section "Filter titles" box is now separate from Master Search, so a past search no longer filters the Live/Movies/Series lists.
- Categories are matched by id instead of name.
- Item ids no longer include the item's position in the provider list, so favorites, recents and resume points survive catalog refreshes. Existing saved ids are migrated once on first launch.
- Reopening a section that is already loaded no longer re-reads the cache file behind a spinner.
- Player: with the controls showing (after OK/Up/Down), Left/Right move between the buttons; with the controls hidden, Left/Right still seek (movies/series) or change channel (live). Any key press keeps the controls on screen. Up/Down show the controls.
- Player: live streams that fall behind the live window jump back to live instead of showing an error.

## v22.0 premium look, poster browsing and smarter search

- **Appearance** (new header button): four dark skins (Midnight, True Black, Royal Purple, Ocean), six highlight colors, and a Large text option. Saved between launches. The player's controls follow the chosen highlight color.
- **Poster wall** for Movies and Series: posters with rating badges and a favorite star; the focused poster grows and the banner above it shows its title, year, rating and genre.
- **Movie detail page**: backdrop, poster, year, rating, length, genre, plot, director and cast (from the provider's get_vod_info), with Play, Resume from the saved point, Play from start, and Add to favorites. Next/Previous in the player still move through the movies in the list you came from.
- **Series page**: the episode list now has a header with artwork, year, rating, genre, plot and an Add to favorites button.
- **Sort and filters** above every list: sort by provider order, A to Z, recently added, top rated or newest; filter Movies and Series by rating (6+, 7+, 8+) and decade; filter by genre when the provider sends genres. Press OK on a chip to move to its next choice.
- **Search** is now full screen with tabs (All, Live TV, Movies, Series) and your last 8 searches. Matching ignores case, accents, dots and spaces, and words can be in any order ("thrones game" finds "Game of Thrones"). Matching runs in the background after a short pause in typing.
- Opening a movie or series from search and pressing Back returns to the search results, on the item you opened.
- Fixed a race where a slow series request could show the wrong series' episodes.

Light skins are left out on purpose: bright screens glare in a dark room, and most text colors in the app are tuned for dark backgrounds.

## v22.1 catch-up sync

- **Saved catalogs:** after a sync the Live TV, Movies and Series catalogs are kept on the device. Opening the app or a section reads the saved copy and doesn't go to the network. The next sync runs automatically 12 hours after the last successful one, or whenever you press Sync or a refresh button.
- **Catch-up instead of starting over:** the Xtream API has no "only what changed" call, so each sync:
  1. asks the server whether the catalog changed since the last sync (ETag / If-Modified-Since). Panels that support this answer "not modified" and nothing is downloaded;
  2. otherwise downloads it (gzip-compressed when the panel supports it) and compares a SHA-256 fingerprint with the last sync. An identical catalog is not read again and the list on screen is kept as is;
  3. if it did change, compares the new list with the old one by title id and keeps your place.
- **Background sync** only refreshes the saved files; the app reads them on next open, and only when they changed.
- **List stays on screen** while syncing. The Sync button shows a small spinner, and a message at the top says what happened, such as "Movies: 14 new, 2 removed." or "Live TV is up to date." A failed sync keeps your saved list and says so.
- **New titles** from a sync get a NEW badge and their own "New" category for 3 days, and the dashboard tiles show how many are new.

## v22.2 player and streaming

- **Auto-reconnect:** when a stream drops on a network error, the player retries the same stream after 1, 2 and 4 seconds ("Reconnecting 1/3") before switching to the alternate format or showing an error. Movies and episodes continue from where they stopped; live TV rejoins live.
- **Frees the connection in the background:** leaving the app now stops the stream instead of pausing it, so it doesn't hold the account's single connection. Coming back continues movies and episodes from the same spot and rejoins live TV at the live edge, and playback resumes only if it was playing.
- **Audio and Subtitles buttons** in the player's top bar appear when the stream has more than one audio track or any subtitles. Subtitles can be turned off.
- **Picture size:** a button cycles Fit, Zoom and Stretch; the choice is remembered.
- **Next episode:** when an episode ends and another follows in the season list, a card counts down 10 seconds, with Play now and Cancel.
- **Back** now closes the picker, the next-episode card or the on-screen controls before leaving the player.
- Fixed: after changing channel, the automatic switch to the alternate stream format stopped working (the player was reading the first channel's state).

## v22.3 Fire TV feedback

- **More posters on screen:** the tall banner above the Movies and Series grid is now one line about the focused title, posters are smaller, the category pane is narrower and the header spacing is tighter, so a 1080p Fire TV shows two full rows of 7 posters (14) instead of 4.
- **Year filter is a dropdown:** All years, this year and the three before it (for example 2026, 2025, 2024, 2023).
- **Newest first:** seasons and episodes are listed latest first, and the Series section opens sorted by most recently added. Playback still runs forward, so Next and the next-episode countdown go to the following episode.
- **Fire TV home icon:** the banner is now in drawable-xhdpi (320x180), xxhdpi and xxxhdpi, made from the MrunuTV brand art, and is also set on the launcher activity. If the home screen still shows the placeholder after installing, restart the Fire TV once (Settings > My Fire TV > Restart), since it caches app images.

## v22.4 new home screen

Rebuilt to match the "MrunuTV Cinematic Streaming Home Screen" design:

- **Side menu:** round brand art, the MrunuTV logo with "WATCH • ENJOY • REPEAT", and Home, Live TV, Movies, Series, Favourites, Continue Watching, Search and Settings.
- **Top bar:** Wi-Fi icon, time and date. Sync messages appear on the left of it.
- **Banner:** a "Life is Better with MrunuTV" brand slide plus the three newest movies, changing every 8 seconds with page dots. Left and Right move between slides when the banner is selected; OK opens the movie (or Movies on the brand slide).
- **Tiles:** Live TV, Movies, Series and Favourites, with title counts or how many are new.
- **Continue Watching:** cards with a progress bar and percentage, and View All for the full list.
- **New pages from the menu:** Favourites (movies, series and channels you starred), Continue Watching, and Settings (Appearance, Source, Sync all, account details and version).
- Royal Purple is now the default skin, tuned to the design's colors. A skin chosen earlier in Appearance is kept.
- Live TV, Movies and Series keep their browse screens; Back returns to the home screen with that tile selected.

## v22.5 (fixes and polish)

- **Continue Watching for episodes:** an episode now resumes inside its series, so Next and the next-episode countdown keep working after you resume.
- **Continue Watching cards** show the series name with the episode under it.
- **Resume point saved every 30 seconds** while playing, so it survives a crash, a power cut or the TV being switched off.
- **Clearer playback errors:** account in use or expired (HTTP 401/403/458), title not available (404/410), provider server trouble (5xx) and no internet each get a plain message.
- **Source settings:** the password is hidden, with a show/hide button, and `http://` is added to the host if it's missing. A trailing slash is removed.
- **Back twice to exit:** at the home screen, one Back shows "Press Back again to exit MrunuTV" and a second Back within 2.5 seconds closes the app.
- Episode playback items are built in one place (`SeriesEpisodeUi.toMediaItem`), so the series page and Continue Watching stay in step.

## v23.0 (release builds on GitHub, no built-in account)

- **No built-in provider.** The app ships with no server, username or password. On first launch it asks for them ("Welcome to MrunuTV"), saves them only on the device, and they can be changed later in Settings > Source. Save stays off until all three are filled in.
- **New brand art** for the app icon, the Fire TV home-screen banner, the side menu and the home banner.
- **Release builds on GitHub Actions** (`.github/workflows/release.yml`).

### Release builds

GitHub's servers can't reach a Fire TV on your home network, so GitHub builds the APK and you install it at home.

1. Make the signing key once, on your own computer: `./scripts/create-release-key.sh`. Keep the `.jks` file and its password safe; every update must be signed with the same key.
2. In the GitHub repo, open Settings > Secrets and variables > Actions and add `MRUNUTV_KEYSTORE_BASE64`, `MRUNUTV_KEYSTORE_PASSWORD`, `MRUNUTV_KEY_ALIAS` and `MRUNUTV_KEY_PASSWORD` (the script prints what goes in each).
3. Push to main. Every push (except README-only changes) builds a signed `MrunuTV.apk` and publishes it as a new GitHub Release (v23.0.<build number>) marked Latest. A tag such as `v24.0` makes a release with that exact version. Change `BASE_VERSION` in the workflow when you start a new major version.
4. Install on the Fire TV:
   - Mac or Linux: `MRUNUTV_REPO=owner/repo ./scripts/install-firetv.sh <fire-tv-ip>`
   - Windows: `.\scripts\install-firetv.ps1 -TvIp <fire-tv-ip> -Repo owner/repo`
   - Or pass a downloaded APK: `./scripts/install-firetv.sh <fire-tv-ip> ~/Downloads/MrunuTV.apk`
   - Without a computer (public repo only): in the Downloader app on the Fire TV, open `https://github.com/owner/repo/releases/latest/download/MrunuTV.apk`.

A private repo needs the GitHub CLI (`gh auth login`) for the download.

The install scripts need only adb. If it isn't on the computer, they download Google's platform-tools once into the project's `.tools` folder and use it from there; nothing is installed system-wide. Building needs nothing on your computer, because the GitHub workflow installs Java 17, the Android SDK and Gradle on each run.

The release key is different from the debug key used by earlier builds, so the first release install has to replace the old app: add `--fresh` (or `-Fresh` on Windows). That clears the app's saved provider, favourites and resume points once. Local `assembleRelease` builds without `MRUNUTV_KEYSTORE` set fall back to the debug key; to sign locally with the release key, put the four `MRUNUTV_*` values (with `MRUNUTV_KEYSTORE` as the path to the `.jks`) in `~/.gradle/gradle.properties`, never in the project.
