package com.mrunutv.player

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.lifecycleScope
import com.mrunutv.player.data.*
import com.mrunutv.player.ui.ALL_CATEGORY_ID
import com.mrunutv.player.ui.BrowseOptions
import com.mrunutv.player.ui.SortMode
import com.mrunutv.player.ui.HomeScreen
import com.mrunutv.player.ui.LocalLook
import com.mrunutv.player.ui.Looks
import com.mrunutv.player.ui.VideoPlayerScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How many detail pages Back retraces through "More like this". */
private const val MAX_DETAIL_BACK = 12

class MainActivity : ComponentActivity() {
    private lateinit var store: CredentialsStore
    private lateinit var repo: PlaylistRepository
    private lateinit var updater: AppUpdater

    // In-app updates from GitHub Releases
    private var availableUpdate by mutableStateOf<AppUpdate?>(null)
    private var updateProgress by mutableStateOf<Float?>(null)
    private var updateMessage by mutableStateOf<String?>(null)
    private var updateJob: Job? = null

    private var credsState by mutableStateOf(XtreamCredentials())
    private var accountState by mutableStateOf<AccountInfo?>(null)
    private var liveItems by mutableStateOf<List<MediaItemUi>>(emptyList())
    private var movieItems by mutableStateOf<List<MediaItemUi>>(emptyList())
    private var seriesItems by mutableStateOf<List<MediaItemUi>>(emptyList())
    private var liveCategories by mutableStateOf<List<CategoryUi>>(emptyList())
    private var movieCategories by mutableStateOf<List<CategoryUi>>(emptyList())
    private var seriesCategories by mutableStateOf<List<CategoryUi>>(emptyList())
    private var favoriteIds by mutableStateOf<Set<String>>(emptySet())
    private var recentIds by mutableStateOf<List<String>>(emptyList())
    private var continueWatching by mutableStateOf<List<ResumeEntry>>(emptyList())
    private var liveUpdated by mutableLongStateOf(0L)
    private var movieUpdated by mutableLongStateOf(0L)
    private var seriesUpdated by mutableLongStateOf(0L)
    private var loadingSection by mutableStateOf<ContentType?>(null)
    private var errorMessage by mutableStateOf<String?>(null)
    private var lastObservedSyncMillis = 0L

    private var playbackQueue by mutableStateOf<List<MediaItemUi>>(emptyList())
    private var playbackIndex by mutableIntStateOf(0)
    private var isPlayerOpen by mutableStateOf(false)

    private var activeSection by mutableStateOf<ContentType?>(null)
    private var showSearch by mutableStateOf(false)
    private var searchQuery by mutableStateOf("")

    // Browsing state kept here (not inside HomeScreen) because HomeScreen leaves composition
    // while the player is open; local remember{} state was lost on every return from playback.
    private var sectionQuery by mutableStateOf("")
    private var selectedCategoryId by mutableStateOf(ALL_CATEGORY_ID)
    private var returnFocusId by mutableStateOf<String?>(null)

    private var selectedSeries by mutableStateOf<MediaItemUi?>(null)
    private var episodes by mutableStateOf<List<SeriesEpisodeUi>>(emptyList())
    private var episodesLoading by mutableStateOf(false)
    private var episodesError by mutableStateOf<String?>(null)
    private var seriesDetails by mutableStateOf<MediaDetails?>(null)
    private var seriesJob: Job? = null

    // Movie detail page (v22)
    private var selectedMovie by mutableStateOf<MediaItemUi?>(null)
    private var movieQueue by mutableStateOf<List<MediaItemUi>>(emptyList())
    private var movieDetails by mutableStateOf<MediaDetails?>(null)
    private var movieDetailsLoading by mutableStateOf(false)
    private var movieJob: Job? = null
    private var startOverId: String? = null

    // Suggestions: the detail pages under the one on screen, so Back retraces the way through
    // "More like this", and the titles already finished.
    private val detailBackStack = ArrayDeque<DetailPage>()
    private var watchedKeys by mutableStateOf<Set<String>>(emptySet())
    // New for every suggestion played, so the player starts fresh instead of swapping queues.
    private var playbackSession by mutableIntStateOf(0)
    // False when an episode plays alone because its series couldn't be loaded.
    private var queueIsWholeSeries = true

    // Appearance, sort/filter and search history (v22)
    private var skinId by mutableStateOf("royal")
    // Home screen (v22.4)
    private var homePage by mutableStateOf(com.mrunutv.player.ui.HomePage.HOME)
    private var lastSection by mutableStateOf<ContentType?>(null)
    private var accentId by mutableStateOf("auto")
    private var largeText by mutableStateOf(false)
    private var browseOptions by mutableStateOf(BrowseOptions())
    private var recentSearches by mutableStateOf<List<String>>(emptyList())
    // Settings > Languages; empty means every language.
    private var preferredLanguages by mutableStateOf<Set<String>>(emptySet())

    // Catch-up sync (v22.1)
    private var newItemIds by mutableStateOf<Set<String>>(emptySet())
    private var syncNotice by mutableStateOf<String?>(null)
    // Fingerprint of the catalog file each list was read from, to skip re-reading unchanged files.
    private val loadedFingerprints = mutableMapOf<ContentType, String?>()
    private var lastBackAtMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = CredentialsStore(applicationContext)
        store.migrateLegacyItemIds()
        repo = PlaylistRepository(applicationContext)
        updater = AppUpdater(applicationContext)
        credsState = store.load()
        searchQuery = store.loadLastSearchQuery()
        favoriteIds = store.loadFavorites()
        recentIds = store.loadRecents()
        continueWatching = store.loadContinueWatching()
        lastObservedSyncMillis = store.loadLastSuccessfulSyncMillis()
        skinId = store.loadSkinId()
        accentId = store.loadAccentId()
        largeText = store.loadLargeText()
        recentSearches = store.loadRecentSearches()
        preferredLanguages = store.loadLanguages()
        newItemIds = store.loadNewItemIds()
        watchedKeys = store.loadWatched()

        setContent {
            val look = Looks.resolve(skinId, accentId)
            val baseDensity = LocalDensity.current
            val density = if (largeText) Density(baseDensity.density, baseDensity.fontScale * 1.18f) else baseDensity
            CompositionLocalProvider(LocalLook provides look, LocalDensity provides density) {
            MaterialTheme(colorScheme = darkColorScheme(primary = look.accent, onPrimary = look.onAccent)) {
                // Back closes the innermost screen first. Detail pages opened from Master Search
                // close back to the search results, which stay open underneath.
                // Always on: at the home screen, Back must be pressed twice to leave the app (v22.5).
                BackHandler(enabled = true) {
                    when {
                        isPlayerOpen -> closePlayer()
                        selectedMovie != null -> closeMovie()
                        selectedSeries != null -> closeSeries()
                        showSearch -> showSearch = false
                        activeSection != null -> {
                            openSection(null)
                        }
                        homePage != com.mrunutv.player.ui.HomePage.HOME -> homePage = com.mrunutv.player.ui.HomePage.HOME
                        else -> {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastBackAtMs < 2_500L) {
                                finish()
                            } else {
                                lastBackAtMs = now
                                syncNotice = "Press Back again to exit MrunuTV"
                            }
                        }
                    }
                }

                // Never over the player: the box waits until playback is closed.
                val update = availableUpdate
                if (update != null && !isPlayerOpen) {
                    com.mrunutv.player.ui.UpdateDialog(
                        update = update,
                        installedVersion = updater.installedVersion,
                        progress = updateProgress,
                        message = updateMessage,
                        onUpdateNow = { startUpdate(update) },
                        onLater = { dismissUpdate() }
                    )
                }

                if (isPlayerOpen && playbackQueue.isNotEmpty()) {
                    key(playbackSession) { VideoPlayerScreen(
                        playlist = playbackQueue,
                        initialIndex = playbackIndex,
                        getResumePositionMs = { id ->
                            if (id == startOverId) {
                                startOverId = null
                                0L
                            } else {
                                store.loadResumePosition(id)
                            }
                        },
                        onSaveResumePosition = { item, pos, dur ->
                            // The episode after this one, so a finished episode hands over to it.
                            val at = playbackQueue.indexOfFirst { it.id == item.id }
                            val next = if (at >= 0) playbackQueue.getOrNull(at + 1) else null
                            continueWatching = store.saveResumeEntry(item, pos, dur, next)
                            markIfFinished(item, pos, dur, isLast = at >= 0 && next == null)
                        },
                        onActiveItemChanged = { item ->
                            val idx = playbackQueue.indexOfFirst { it.id == item.id }
                            if (idx >= 0) playbackIndex = idx
                            recentIds = store.pushRecent(item.id)
                        },
                        onExitPlayer = { closePlayer() },
                        initialResizeMode = store.loadResizeMode(),
                        onResizeModeChange = { store.saveResizeMode(it) },
                        findSuggestions = { item -> suggestionsAfter(item) },
                        favoriteIds = favoriteIds,
                        newItemIds = newItemIds,
                        onPlaySuggestion = { item ->
                            openSuggestion(item)
                            playMovie(fromStart = false)
                            playbackSession++
                        },
                        onOpenSuggestion = { item ->
                            closePlayer()
                            openSuggestion(item)
                        }
                    ) }
                } else {
                    HomeScreen(
                        credentials = credsState,
                        accountInfo = accountState,
                        liveItems = liveItems,
                        movieItems = movieItems,
                        seriesItems = seriesItems,
                        liveCategories = liveCategories,
                        movieCategories = movieCategories,
                        seriesCategories = seriesCategories,
                        favoriteIds = favoriteIds,
                        recentIds = recentIds,
                        continueWatching = continueWatching,
                        liveUpdated = liveUpdated,
                        movieUpdated = movieUpdated,
                        seriesUpdated = seriesUpdated,
                        loadingSection = loadingSection,
                        errorMessage = errorMessage,
                        activeSection = activeSection,
                        onActiveSectionChange = { openSection(it) },
                        showSearch = showSearch,
                        onShowSearchChange = { showSearch = it },
                        searchQuery = searchQuery,
                        onSearchQueryChange = { q ->
                            searchQuery = q
                            store.saveLastSearchQuery(q)
                        },
                        selectedSeries = selectedSeries,
                        episodes = episodes,
                        episodesLoading = episodesLoading,
                        episodesError = episodesError,
                        onSelectSeries = { series -> if (series == null) closeSeries() else openSeries(series) },
                        onToggleFavorite = { id -> favoriteIds = store.toggleFavorite(id) },
                        onOpenSection = { type, force -> loadSection(type, force) },
                        onPlayPlaylist = { queue, startIdx ->
                            playbackQueue = queue
                            playbackIndex = startIdx
                            queueIsWholeSeries = true
                            isPlayerOpen = true
                        },
                        onSaveCredentials = { updated ->
                            credsState = updated
                            store.save(updated)
                            selectedCategoryId = ALL_CATEGORY_ID
                            AutoSyncScheduler.cancel(this@MainActivity)
                            loadedFingerprints.clear()
                            store.clearNewItems()
                            newItemIds = emptySet()
                            store.clearLastSuccessfulSyncMillis()
                            lastObservedSyncMillis = 0L
                            liveItems = emptyList()
                            movieItems = emptyList()
                            seriesItems = emptyList()
                            liveCategories = emptyList()
                            movieCategories = emptyList()
                            seriesCategories = emptyList()
                            liveUpdated = 0L
                            movieUpdated = 0L
                            seriesUpdated = 0L
                            refreshAccount()
                            preloadAllCaches()
                            syncMissingCatalogs()
                        },
                        sectionQuery = sectionQuery,
                        onSectionQueryChange = { sectionQuery = it },
                        selectedCategoryId = selectedCategoryId,
                        onSelectCategory = { selectedCategoryId = it },
                        restoreFocusId = returnFocusId,
                        onRestoreFocusHandled = { returnFocusId = null },
                        seriesDetails = seriesDetails,
                        selectedMovie = selectedMovie,
                        movieDetails = movieDetails,
                        movieDetailsLoading = movieDetailsLoading,
                        onOpenMovie = { item, queue -> openMovie(item, queue) },
                        onCloseMovie = { closeMovie() },
                        onPlayMovie = { fromStart -> playMovie(fromStart) },
                        browseOptions = browseOptions,
                        onBrowseOptionsChange = { browseOptions = it },
                        recentSearches = recentSearches,
                        onCommitSearch = { q -> recentSearches = store.pushRecentSearch(q) },
                        onClearRecentSearches = {
                            store.clearRecentSearches()
                            recentSearches = emptyList()
                        },
                        skinId = skinId,
                        accentId = accentId,
                        largeText = largeText,
                        newItemIds = newItemIds,
                        syncNotice = syncNotice,
                        onSyncNoticeShown = { syncNotice = null },
                        onResumeEntry = { entry -> resumeEntry(entry) },
                        homePage = homePage,
                        onHomePageChange = { homePage = it },
                        lastSection = lastSection,
                        onCheckUpdates = { checkForUpdate(manual = true) },
                        preferredLanguages = preferredLanguages,
                        onLanguagesChange = { langs ->
                            preferredLanguages = langs
                            store.saveLanguages(langs)
                        },
                        findSimilar = { item -> similarTo(item) },
                        onOpenSimilar = { item -> openSuggestion(item) },
                        onRemoveResume = { entry -> continueWatching = store.removeResumeEntry(entry) },
                        onAppearanceChange = { newSkin, newAccent, newLarge ->
                            skinId = newSkin
                            accentId = newAccent
                            largeText = newLarge
                            store.saveAppearance(newSkin, newAccent, newLarge)
                        }
                    )
                }
            }
            }
        }

        if (updater.dailyCheckDue()) checkForUpdate(manual = false)

        // Nothing to load until the viewer has entered their provider; HomeScreen asks for it.
        if (credsState.isConfigured) {
            preloadAllCaches()
            refreshAccount()
            scheduleAutoSyncIfNeeded()
            // A provider set from the install script has nothing saved yet, so start its first sync.
            syncMissingCatalogs()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::store.isInitialized || !::repo.isInitialized) return

        // A background worker may have refreshed the on-disk catalogs while the app was away.
        val completedAt = store.loadLastSuccessfulSyncMillis()
        if (completedAt > lastObservedSyncMillis) {
            lastObservedSyncMillis = completedAt
            preloadAllCaches()
            refreshAccount()
        }
    }

    private fun openSeries(series: MediaItemUi) {
        seriesJob?.cancel()
        selectedSeries = series
        episodes = emptyList()
        episodesError = null
        seriesDetails = null
        episodesLoading = true
        val creds = credsState
        // Keep the job so a late answer for a series the user already left can't overwrite
        // the episodes of the series now on screen.
        seriesJob = lifecycleScope.launch {
            repo.loadSeriesInfo(creds, series.rawId, series.logoUrl)
                .onSuccess { info ->
                    if (selectedSeries?.id == series.id) {
                        episodes = info.episodes
                        seriesDetails = info.details
                    }
                }
                .onFailure { err -> if (selectedSeries?.id == series.id) episodesError = err.message }
            if (selectedSeries?.id == series.id) episodesLoading = false
        }
    }

    /**
     * Continue Watching: an episode resumes inside its whole series, oldest to newest, so Next
     * and the next-episode countdown keep working. Movies, or a series that can't be loaded,
     * play on their own as before.
     */
    private fun resumeEntry(entry: ResumeEntry) {
        val single = MediaItemUi(
            id = entry.itemId,
            rawId = entry.itemId,
            title = entry.title,
            categoryId = entry.season?.toString() ?: entry.type.name,
            category = entry.subtitle,
            logoUrl = entry.logoUrl,
            streamUrl = entry.streamUrl,
            type = entry.type,
            seriesId = entry.seriesId,
            seriesTitle = entry.seriesTitle,
            season = entry.season,
            episodeNum = entry.episodeNum
        )
        fun play(queue: List<MediaItemUi>, index: Int, wholeSeries: Boolean = false) {
            queueIsWholeSeries = wholeSeries
            playbackQueue = queue
            playbackIndex = index
            isPlayerOpen = true
        }
        val seriesId = entry.seriesId
        if (entry.type != ContentType.SERIES || seriesId.isNullOrBlank()) {
            play(listOf(single), 0)
            return
        }
        val creds = credsState
        syncNotice = "Opening ${entry.seriesTitle ?: entry.title}…"
        lifecycleScope.launch {
            val queue = repo.loadSeriesInfo(creds, seriesId, entry.logoUrl).getOrNull()
                ?.episodes
                ?.map { it.toMediaItem(seriesId, entry.seriesTitle) }
                ?.sortedWith(compareBy<MediaItemUi>({ it.season ?: 0 }, { it.episodeNum ?: 0 }))
            val index = queue?.indexOfFirst { it.id == entry.itemId } ?: -1
            syncNotice = null
            if (isPlayerOpen) return@launch
            if (queue != null && index >= 0) play(queue, index, wholeSeries = true) else play(listOf(single), 0)
        }
    }

    /** Asks GitHub for a newer release. The daily check stays quiet unless it finds one. */
    private fun checkForUpdate(manual: Boolean) {
        if (manual) syncNotice = "Checking for updates…"
        lifecycleScope.launch {
            updater.checkForUpdate()
                .onSuccess { update ->
                    if (update != null) {
                        updateMessage = null
                        updateProgress = null
                        availableUpdate = update
                        if (manual) syncNotice = null
                    } else if (manual) {
                        syncNotice = "MrunuTV ${updater.installedVersion} is the latest version."
                    }
                }
                .onFailure { err ->
                    if (manual) syncNotice = "Couldn't check for updates (${err.message ?: "network error"})."
                }
        }
    }

    private fun startUpdate(update: AppUpdate) {
        // Android 8+: MrunuTV must be allowed to install apps once; send the viewer there first.
        if (!updater.canInstall()) {
            updateMessage = "First allow MrunuTV to install apps on the screen that opens, then press Back and Update now."
            updater.openInstallPermissionSettings()
            return
        }
        updateMessage = null
        updateProgress = 0f
        updateJob = lifecycleScope.launch {
            updater.download(update) { p -> updateProgress = p }
                .onSuccess { apk ->
                    updateProgress = null
                    availableUpdate = null
                    runCatching { updater.install(apk) }
                        .onFailure { syncNotice = "Couldn't open the installer (${it.message})." }
                }
                .onFailure { err ->
                    updateProgress = null
                    updateMessage = err.message ?: "Download failed. Check the internet and try again."
                }
        }
    }

    private fun dismissUpdate() {
        updateJob?.cancel()
        updateJob = null
        updateProgress = null
        updateMessage = null
        availableUpdate = null
    }

    /**
     * Downloads Live TV, Movies and Series that have nothing saved yet, one after another, so the
     * home rows fill in on first start without three big downloads at once on a small Fire TV.
     */
    private fun syncMissingCatalogs() {
        val creds = credsState
        lifecycleScope.launch {
            for (type in ContentType.entries) {
                if (creds != credsState) return@launch
                if (repo.hasCache(creds, type)) continue
                loadSection(type, true)
                while (loadingSection == type) delay(500L)
            }
        }
    }

    private fun closeSeries() {
        seriesJob?.cancel()
        returnFocusId = selectedSeries?.id
        selectedSeries = null
        episodes = emptyList()
        episodesError = null
        seriesDetails = null
        episodesLoading = false
        reopenPreviousDetail()
    }

    private sealed interface DetailPage {
        data class Movie(val item: MediaItemUi, val queue: List<MediaItemUi>) : DetailPage
        data class Series(val item: MediaItemUi) : DetailPage
    }

    /** Opens a suggested title on top of the detail page it came from, if there is one. */
    private fun openSuggestion(item: MediaItemUi) {
        val movie = selectedMovie
        val series = selectedSeries
        when {
            movie != null -> detailBackStack.addLast(DetailPage.Movie(movie, movieQueue))
            series != null -> detailBackStack.addLast(DetailPage.Series(series))
        }
        while (detailBackStack.size > MAX_DETAIL_BACK) detailBackStack.removeAt(1) // keep where it began
        returnFocusId = null
        seriesJob?.cancel()
        movieJob?.cancel()
        selectedMovie = null
        selectedSeries = null
        if (item.type == ContentType.SERIES) openSeries(item) else openMovie(item, listOf(item))
    }

    private fun reopenPreviousDetail() {
        val page = detailBackStack.removeLastOrNull() ?: return
        returnFocusId = null
        when (page) {
            is DetailPage.Movie -> openMovie(page.item, page.queue)
            is DetailPage.Series -> openSeries(page.item)
        }
    }

    /** Titles like [item], from the provider's own list. Reads the catalog off the main thread. */
    private suspend fun similarTo(item: MediaItemUi): List<MediaItemUi> {
        val pool = itemsFor(item.type)
        val watched = watchedKeys
        val languages = preferredLanguages
        return withContext(Dispatchers.Default) { SimilarTitles.find(item, pool, watched, languages) }
    }

    /** What to offer when [item] ends. The catalog entry has the language and genre a queue item may lack. */
    private suspend fun suggestionsAfter(item: MediaItemUi): List<MediaItemUi> {
        if (item.type == ContentType.SERIES) {
            if (!queueIsWholeSeries) return emptyList()
            val series = seriesItems.firstOrNull { it.rawId == item.seriesId } ?: return emptyList()
            return similarTo(series)
        }
        return similarTo(movieItems.firstOrNull { it.id == item.id } ?: item)
    }

    /** Remembers a finished movie (the credits count) or series (its last episode). */
    private fun markIfFinished(item: MediaItemUi, positionMs: Long, durationMs: Long, isLast: Boolean) {
        if (durationMs <= 0L || positionMs < durationMs * 0.92) return
        val title = when (item.type) {
            ContentType.MOVIE -> item.title
            ContentType.SERIES -> item.seriesTitle?.takeIf { isLast && queueIsWholeSeries }
            ContentType.LIVE -> null
        } ?: return
        watchedKeys = store.markWatched(item.type, title)
    }

    private fun openMovie(item: MediaItemUi, queue: List<MediaItemUi>) {
        movieJob?.cancel()
        selectedMovie = item
        movieQueue = queue.ifEmpty { listOf(item) }
        movieDetails = null
        movieDetailsLoading = true
        val creds = credsState
        movieJob = lifecycleScope.launch {
            val result = repo.loadVodInfo(creds, item.rawId)
            if (selectedMovie?.id == item.id) {
                movieDetails = result.getOrNull()
                movieDetailsLoading = false
            }
        }
    }

    private fun closeMovie() {
        movieJob?.cancel()
        returnFocusId = selectedMovie?.id
        selectedMovie = null
        movieDetails = null
        movieDetailsLoading = false
        reopenPreviousDetail()
    }

    private fun playMovie(fromStart: Boolean) {
        val item = selectedMovie ?: return
        val playable = movieQueue.filter { it.streamUrl.isNotBlank() }.ifEmpty { listOf(item) }
        startOverId = if (fromStart) item.id else null
        playbackQueue = playable
        playbackIndex = playable.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        isPlayerOpen = true
    }

    private fun openSection(section: ContentType?) {
        if (section != activeSection) {
            selectedCategoryId = ALL_CATEGORY_ID
            sectionQuery = ""
            // Series open newest first (most recently added or updated at the top).
            browseOptions = if (section == ContentType.SERIES) BrowseOptions(sort = SortMode.ADDED) else BrowseOptions()
        }
        if (section != null) lastSection = section
        activeSection = section
        errorMessage = null
    }

    private fun closePlayer() {
        // Remember what was on screen last (the user may have zapped channels) so the list
        // can put D-pad focus back on it.
        // Coming back to a detail page, focus goes to its Play button instead.
        returnFocusId = if (selectedMovie != null) null else playbackQueue.getOrNull(playbackIndex)?.id
        startOverId = null
        isPlayerOpen = false
    }

    private fun itemsFor(type: ContentType): List<MediaItemUi> = when (type) {
        ContentType.LIVE -> liveItems
        ContentType.MOVIE -> movieItems
        ContentType.SERIES -> seriesItems
    }

    private fun categoriesFor(type: ContentType): List<CategoryUi> = when (type) {
        ContentType.LIVE -> liveCategories
        ContentType.MOVIE -> movieCategories
        ContentType.SERIES -> seriesCategories
    }

    private fun scheduleAutoSyncIfNeeded() {
        val savedSyncAt = store.loadLastSuccessfulSyncMillis()
        val cacheBaseline = repo.getOldestCachedUpdateMillis(credsState) ?: 0L
        val baseline = if (savedSyncAt > 0L) savedSyncAt else cacheBaseline
        if (baseline > 0L) {
            AutoSyncScheduler.ensureScheduled(this, baseline)
        }
    }

    private fun preloadAllCaches() {
        liveUpdated = repo.getLastUpdatedMillis(credsState, ContentType.LIVE)
        movieUpdated = repo.getLastUpdatedMillis(credsState, ContentType.MOVIE)
        seriesUpdated = repo.getLastUpdatedMillis(credsState, ContentType.SERIES)
        preloadCacheIfPresent(ContentType.LIVE)
        preloadCacheIfPresent(ContentType.MOVIE)
        preloadCacheIfPresent(ContentType.SERIES)
    }

    private fun refreshAccount() {
        if (!credsState.isConfigured) return
        lifecycleScope.launch {
            repo.fetchAccountInfo(credsState).onSuccess { accountState = it }
        }
    }

    private fun setItems(type: ContentType, list: List<MediaItemUi>) {
        when (type) {
            ContentType.LIVE -> liveItems = list
            ContentType.MOVIE -> movieItems = list
            ContentType.SERIES -> seriesItems = list
        }
    }

    private fun setCategories(type: ContentType, categories: List<CategoryUi>) {
        when (type) {
            ContentType.LIVE -> liveCategories = categories
            ContentType.MOVIE -> movieCategories = categories
            ContentType.SERIES -> seriesCategories = categories
        }
    }

    private fun setUpdated(type: ContentType, millis: Long) {
        when (type) {
            ContentType.LIVE -> liveUpdated = millis
            ContentType.MOVIE -> movieUpdated = millis
            ContentType.SERIES -> seriesUpdated = millis
        }
    }

    private fun labelFor(type: ContentType): String = when (type) {
        ContentType.LIVE -> "Live TV"
        ContentType.MOVIE -> "Movies"
        ContentType.SERIES -> "Series"
    }

    /** Ids in [list] that were not in [previous]; nothing on a first load. */
    private fun addedSince(previous: List<MediaItemUi>, list: List<MediaItemUi>): List<String> {
        if (previous.isEmpty()) return emptyList()
        val old = previous.mapTo(HashSet()) { it.id }
        return list.filter { it.id !in old }.map { it.id }
    }

    private fun preloadCacheIfPresent(type: ContentType) {
        val creds = credsState
        if (!repo.hasCache(creds, type)) return
        // After a background sync that found nothing new, the file is unchanged: keep the
        // list already in memory instead of reading the whole catalog again.
        val fingerprint = repo.cacheFingerprint(creds, type)
        if (fingerprint != null && fingerprint == loadedFingerprints[type] && itemsFor(type).isNotEmpty()) return
        lifecycleScope.launch {
            repo.loadCachedOnly(creds, type).onSuccess { list ->
                if (creds != credsState) return@onSuccess
                val added = addedSince(itemsFor(type), list)
                setItems(type, list)
                loadedFingerprints[type] = fingerprint
                if (added.isNotEmpty()) newItemIds = store.markNewItems(added)
                repo.loadCategories(creds, type, items = list).onSuccess { setCategories(type, it) }
            }
        }
    }

    /**
     * Opening a section reads the saved catalog (no network unless nothing is saved yet).
     * forceRefresh is a catch-up sync: unchanged catalogs are kept, changed ones are compared
     * with what is on screen, and the list stays visible while it runs.
     */
    private fun loadSection(type: ContentType, forceRefresh: Boolean) {
        if (!credsState.isConfigured) return
        if (!forceRefresh && itemsFor(type).isNotEmpty() && categoriesFor(type).isNotEmpty()) return
        if (loadingSection == type) return // this catalog is already syncing
        loadingSection = type
        errorMessage = null
        lifecycleScope.launch {
            val creds = credsState
            val previous = itemsFor(type)
            val updatedBefore = repo.getLastUpdatedMillis(creds, type)
            val result: Result<SectionSync> =
                if (forceRefresh || !repo.hasCache(creds, type)) {
                    repo.syncSection(creds, type, previous)
                } else {
                    repo.loadSection(creds, type, forceRefresh = false)
                        .map { SectionSync(it, FetchOutcome.NOT_MODIFIED, emptyList(), 0) }
                }
            result
                .onSuccess { sync ->
                    // Ignore a late response if the user changed accounts during the request.
                    if (creds != credsState) return@onSuccess
                    if (sync.items !== previous) setItems(type, sync.items)
                    loadedFingerprints[type] = repo.cacheFingerprint(creds, type)
                    setUpdated(type, repo.getLastUpdatedMillis(creds, type))
                    repo.loadCategories(creds, type, forceRefresh = false, items = sync.items)
                        .onSuccess { setCategories(type, it) }
                    if (sync.addedIds.isNotEmpty()) newItemIds = store.markNewItems(sync.addedIds)

                    if (forceRefresh && previous.isNotEmpty()) {
                        syncNotice = when {
                            sync.outcome != FetchOutcome.DOWNLOADED ->
                                "${labelFor(type)} is up to date. Nothing changed since the last sync."
                            sync.addedIds.isEmpty() && sync.removedCount == 0 ->
                                "${labelFor(type)} updated. No titles added or removed."
                            else ->
                                "${labelFor(type)}: ${sync.addedIds.size} new, ${sync.removedCount} removed."
                        }
                    }

                    val updatedAfter = repo.getLastUpdatedMillis(creds, type)
                    if (forceRefresh || updatedAfter > updatedBefore) {
                        val completedAt = System.currentTimeMillis()
                        store.saveLastSuccessfulSyncMillis(completedAt)
                        lastObservedSyncMillis = completedAt
                        AutoSyncScheduler.scheduleFromNow(this@MainActivity)
                    } else {
                        scheduleAutoSyncIfNeeded()
                    }
                }
                .onFailure { err ->
                    if (creds == credsState) {
                        if (itemsFor(type).isNotEmpty()) {
                            syncNotice = "Couldn't sync ${labelFor(type)} (${err.message ?: "network error"}). Showing your saved list."
                        } else {
                            errorMessage = err.message
                        }
                    }
                }
            if (loadingSection == type) loadingSection = null
        }
    }
}
