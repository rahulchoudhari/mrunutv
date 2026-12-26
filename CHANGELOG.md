# Changelog

Newest first. Installation steps are in the [README](README.md).

## 23.0.x (December 2026)

- **What to watch next:** when a movie or the last episode of a series ends, MrunuTV suggests one main title and a row of similar ones instead of only showing the controls. Nothing plays by itself. Back returns to where you were.
- **More like this:** movie pages have a row of similar titles under the details, and series pages have a "More like this" button beside the seasons. Back retraces the titles you opened.
- Suggestions come only from your provider's own list: other parts of the same film series first, then the same language, genre and category, with rating and year deciding. Titles you have finished are left out, and adult categories are never mixed with others. Nothing is sent to any other service.
- Playing an episode with one season selected now continues into the next season.
- **Player buttons answer OK again:** Audio, Subtitles, picture size, Retry and the next-episode card's buttons could ignore OK and just show or hide the controls.
- **Clearer remote focus:** whatever the remote is on now turns white with dark text and grows a little, so it never blends with a chosen item or the skin color (for example Done next to a chosen language). Chosen items keep the highlight color; a focused chosen item keeps a colored ring. This applies to every button, the language and season pills, and the Movies and Series filter chips.
- **Support MrunuTV:** Settings > Support shows PayPal and Venmo QR codes for an optional tip, with the links written out. It only opens from Settings. The README has the same links, and the repository page has a Sponsor button.
- **Languages:** Settings > Languages lists the languages in your catalog with how many titles each has (read from title tags like "(Telugu)" and from category names). Pick the ones you watch: Home's banner and Recently Added rows show only those, Movies and Series get a "Languages: Mine / All" filter (on by default; picking a category shows all of it), categories in your languages move to the top (Live TV too), and Search lists your languages first. Titles with no language always show. Choose none for every language.
- Copies built on a computer for testing no longer offer updates by themselves (they carry the placeholder version 23.0). Settings tiles have shorter labels so they fit the larger text.
- **Updates from inside the app:** once a day MrunuTV checks GitHub Releases. When there is a newer version it shows "Update available"; Update now downloads it and opens the Fire TV install screen, where you press Install. Your provider, favourites and Continue Watching are kept. Settings has an Updates tile with the version and Check now. The box never appears over a playing video. On Android 8 and later the Fire TV asks once to allow MrunuTV to install apps.
- **Bigger text:** small text is 2 points larger across Home, Movies, Series, Search and the player; poster titles go from 11 to 14. The side menu is a little wider so its labels fit.
- **Remove from Continue Watching:** hold OK (or press Menu) on a card, then choose Remove. Focus moves to the next card in the row, or to Home when the row is empty.
- Episode cards no longer repeat the number when the provider's title already has it ("S1E1").
- **Home screen rows:** the four colored tiles are gone. Under the banner: Continue Watching split into Movies and Series, then Recently Added Movies and Recently Added Series. Each row ends with a View All card, so Down from the row above always lands on a title.
- **Banner shows the whole brand art** as a circle, no longer cropping the head, with "Relax… It's TV Time!". It rotates through the three newest movies and the three newest series.
- **One card per show:** titles the provider lists once per language ("Show (Tamil)", "Show (Telugu)") appear once in Recently Added, as the newest version.
- **Side menu badges:** Live TV, Movies and Series show a spinner while their list updates, and how many titles are new.
- **Finished episodes hand over to the next one:** finishing an episode (or pressing Back during the next-episode countdown) keeps the series in Continue Watching as "Up next" on the following episode, instead of dropping it. Stopping in the first 10 seconds no longer removes a title's saved place.
- **First start downloads everything:** Live TV, Movies and Series are downloaded one after another, so the home rows fill in without opening each section.
- **No built-in provider.** The app ships with no server, username or password. On first launch it asks for them ("Welcome to MrunuTV"), saves them only on the device, and they can be changed later in Settings > Source. Save stays off until all three are filled in.
- **New brand art** for the app icon, the Fire TV home-screen banner, the side menu and the home banner.
- **Release builds on GitHub Actions** (`.github/workflows/release.yml`).
- **Builds on every push to main:** each push makes a new GitHub Release (v23.0.<build number>) marked Latest, so the newest APK is always at `releases/latest/download/MrunuTV.apk`.
- **Install scripts** for Mac/Linux and Windows take the Fire TV IP, download the latest release, download adb into `.tools/` when it is missing, and explain adb connection errors.
- **Provider form works with the remote:** Up and Down move between the fields, OK opens the keyboard, and its Next key goes to the next field. Back goes to the previous field or steps out of the field, instead of closing the form and losing what you typed.
- **Set the provider from the install script:** `--host`, `--user` and `--password` (`-ProviderHost`, `-ProviderUser`, `-ProviderPassword` on Windows).
- `create-release-key.sh` finds Java from Android Studio or Homebrew when none is on the PATH.

## 22.5 Fixes and polish

- **Continue Watching for episodes:** an episode now resumes inside its series, so Next and the next-episode countdown keep working after you resume.
- **Continue Watching cards** show the series name with the episode under it.
- **Resume point saved every 30 seconds** while playing, so it survives a crash, a power cut or the TV being switched off.
- **Clearer playback errors:** account in use or expired (HTTP 401/403/458), title not available (404/410), provider server trouble (5xx) and no internet each get a plain message.
- **Source settings:** the password is hidden, with a show/hide button, and `http://` is added to the host if it's missing. A trailing slash is removed.
- **Back twice to exit:** at the home screen, one Back shows "Press Back again to exit MrunuTV" and a second Back within 2.5 seconds closes the app.
- Episode playback items are built in one place (`SeriesEpisodeUi.toMediaItem`), so the series page and Continue Watching stay in step.

## 22.4 New home screen

Rebuilt to match the "MrunuTV Cinematic Streaming Home Screen" design:

- **Side menu:** round brand art, the MrunuTV logo with "WATCH • ENJOY • REPEAT", and Home, Live TV, Movies, Series, Favourites, Continue Watching, Search and Settings.
- **Top bar:** Wi-Fi icon, time and date. Sync messages appear on the left of it.
- **Banner:** a "Life is Better with MrunuTV" brand slide plus the three newest movies, changing every 8 seconds with page dots. Left and Right move between slides when the banner is selected; OK opens the movie (or Movies on the brand slide).
- **Tiles:** Live TV, Movies, Series and Favourites, with title counts or how many are new.
- **Continue Watching:** cards with a progress bar and percentage, and View All for the full list.
- **New pages from the menu:** Favourites (movies, series and channels you starred), Continue Watching, and Settings (Appearance, Source, Sync all, account details and version).
- Royal Purple is now the default skin, tuned to the design's colors. A skin chosen earlier in Appearance is kept.
- Live TV, Movies and Series keep their browse screens; Back returns to the home screen with that tile selected.

## 22.3 Fire TV feedback

- **More posters on screen:** the tall banner above the Movies and Series grid is now one line about the focused title, posters are smaller, the category pane is narrower and the header spacing is tighter, so a 1080p Fire TV shows two full rows of 7 posters (14) instead of 4.
- **Year filter is a dropdown:** All years, this year and the three before it (for example 2026, 2025, 2024, 2023).
- **Newest first:** seasons and episodes are listed latest first, and the Series section opens sorted by most recently added. Playback still runs forward, so Next and the next-episode countdown go to the following episode.
- **Fire TV home icon:** the banner is now in drawable-xhdpi (320x180), xxhdpi and xxxhdpi, made from the MrunuTV brand art, and is also set on the launcher activity. If the home screen still shows the placeholder after installing, restart the Fire TV once (Settings > My Fire TV > Restart), since it caches app images.

## 22.2 Player and streaming

- **Auto-reconnect:** when a stream drops on a network error, the player retries the same stream after 1, 2 and 4 seconds ("Reconnecting 1/3") before switching to the alternate format or showing an error. Movies and episodes continue from where they stopped; live TV rejoins live.
- **Frees the connection in the background:** leaving the app now stops the stream instead of pausing it, so it doesn't hold the account's single connection. Coming back continues movies and episodes from the same spot and rejoins live TV at the live edge, and playback resumes only if it was playing.
- **Audio and Subtitles buttons** in the player's top bar appear when the stream has more than one audio track or any subtitles. Subtitles can be turned off.
- **Picture size:** a button cycles Fit, Zoom and Stretch; the choice is remembered.
- **Next episode:** when an episode ends and another follows in the season list, a card counts down 10 seconds, with Play now and Cancel.
- **Back** now closes the picker, the next-episode card or the on-screen controls before leaving the player.
- Fixed: after changing channel, the automatic switch to the alternate stream format stopped working (the player was reading the first channel's state).

## 22.1 Catch-up sync

- **Saved catalogs:** after a sync the Live TV, Movies and Series catalogs are kept on the device. Opening the app or a section reads the saved copy and doesn't go to the network. The next sync runs automatically 12 hours after the last successful one, or whenever you press Sync or a refresh button.
- **Catch-up instead of starting over:** the Xtream API has no "only what changed" call, so each sync:
  1. asks the server whether the catalog changed since the last sync (ETag / If-Modified-Since). Panels that support this answer "not modified" and nothing is downloaded;
  2. otherwise downloads it (gzip-compressed when the panel supports it) and compares a SHA-256 fingerprint with the last sync. An identical catalog is not read again and the list on screen is kept as is;
  3. if it did change, compares the new list with the old one by title id and keeps your place.
- **Background sync** only refreshes the saved files; the app reads them on next open, and only when they changed.
- **List stays on screen** while syncing. The Sync button shows a small spinner, and a message at the top says what happened, such as "Movies: 14 new, 2 removed." or "Live TV is up to date." A failed sync keeps your saved list and says so.
- **New titles** from a sync get a NEW badge and their own "New" category for 3 days, and the dashboard tiles show how many are new.

## 22.0 Premium look, poster browsing and smarter search

- **Appearance** (new header button): four dark skins (Midnight, True Black, Royal Purple, Ocean), six highlight colors, and a Large text option. Saved between launches. The player's controls follow the chosen highlight color.
- **Poster wall** for Movies and Series: posters with rating badges and a favorite star; the focused poster grows and the banner above it shows its title, year, rating and genre.
- **Movie detail page**: backdrop, poster, year, rating, length, genre, plot, director and cast (from the provider's get_vod_info), with Play, Resume from the saved point, Play from start, and Add to favorites. Next/Previous in the player still move through the movies in the list you came from.
- **Series page**: the episode list now has a header with artwork, year, rating, genre, plot and an Add to favorites button.
- **Sort and filters** above every list: sort by provider order, A to Z, recently added, top rated or newest; filter Movies and Series by rating (6+, 7+, 8+) and decade; filter by genre when the provider sends genres. Press OK on a chip to move to its next choice.
- **Search** is now full screen with tabs (All, Live TV, Movies, Series) and your last 8 searches. Matching ignores case, accents, dots and spaces, and words can be in any order ("thrones game" finds "Game of Thrones"). Matching runs in the background after a short pause in typing.
- Opening a movie or series from search and pressing Back returns to the search results, on the item you opened.
- Fixed a race where a slow series request could show the wrong series' episodes.

Light skins are left out on purpose: bright screens glare in a dark room, and most text colors in the app are tuned for dark backgrounds.

## 21.0.3 Remote and search fixes

- Search boxes no longer open the on-screen keyboard just because the remote's focus lands on them. Highlight a search box and press OK to type; press the keyboard's Search key or move away to go back to browsing.
- Master Search opens the keyboard only when you open it from the Search button with an empty query, not when you come back from the player.
- After closing the player, focus returns to the channel, movie or episode you were watching (in Master Search, a section list or a series), and the selected category is kept.
- The section "Filter titles" box is now separate from Master Search, so a past search no longer filters the Live/Movies/Series lists.
- Categories are matched by id instead of name.
- Item ids no longer include the item's position in the provider list, so favorites, recents and resume points survive catalog refreshes. Existing saved ids are migrated once on first launch.
- Reopening a section that is already loaded no longer re-reads the cache file behind a spinner.
- Player: with the controls showing (after OK/Up/Down), Left/Right move between the buttons; with the controls hidden, Left/Right still seek (movies/series) or change channel (live). Any key press keeps the controls on screen. Up/Down show the controls.
- Player: live streams that fall behind the live window jump back to live instead of showing an error.

## 21.0.2 Branding update

- Added the supplied “Life is Better with TV – MrunuTV” artwork to the main dashboard as a dedicated brand panel.
- Kept the existing custom launcher icon and Fire TV banner assets.
- Updated Android version to 21.0.2 (versionCode 22).

## 20 Automatic 12-hour sync

- Adds persistent 12-hour automatic catalog refresh using WorkManager.
- Refreshes Live TV, Movies, and Series catalogs when a network connection is available.
- Starts the 12-hour countdown after a successful first catalog load or manual refresh.
- Retries failed background syncs with exponential backoff; unsuccessful runs do not advance the successful-sync timestamp.
- Reschedules the next run 12 hours after a successful background sync.
- Reloads cached catalog data in the UI when the app resumes after a background sync.
- Disables Android application-data backup to avoid copying IPTV account credentials into device/cloud backups.
- Stops accepting server URL and credential overrides from arbitrary external activity intents; account settings remain managed inside the app.
