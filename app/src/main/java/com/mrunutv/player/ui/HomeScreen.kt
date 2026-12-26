package com.mrunutv.player.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.mrunutv.player.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrunutv.player.data.AccountInfo
import com.mrunutv.player.data.ContentType
import com.mrunutv.player.data.CategoryUi
import com.mrunutv.player.data.MediaItemUi
import com.mrunutv.player.data.SeriesEpisodeUi
import com.mrunutv.player.data.toMediaItem
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.mrunutv.player.data.XtreamCredentials
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrunutv.player.data.MediaDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Colors come from the chosen skin (Skin.kt). The names are kept from v21 so the screens read the same.
internal val BgTop: Color
    @Composable @ReadOnlyComposable get() = LocalLook.current.skin.bgTop
internal val BgBottom: Color
    @Composable @ReadOnlyComposable get() = LocalLook.current.skin.bgBottom
internal val SurfaceCard: Color
    @Composable @ReadOnlyComposable get() = LocalLook.current.skin.card
internal val SurfaceFocused: Color
    @Composable @ReadOnlyComposable get() = LocalLook.current.skin.cardFocused
internal val AccentTeal: Color
    @Composable @ReadOnlyComposable get() = LocalLook.current.accent
internal val TextMuted: Color
    @Composable @ReadOnlyComposable get() = LocalLook.current.skin.muted

@Composable
fun HomeScreen(
    credentials: XtreamCredentials,
    accountInfo: AccountInfo?,
    liveItems: List<MediaItemUi>,
    movieItems: List<MediaItemUi>,
    seriesItems: List<MediaItemUi>,
    liveCategories: List<CategoryUi>,
    movieCategories: List<CategoryUi>,
    seriesCategories: List<CategoryUi>,
    favoriteIds: Set<String>,
    recentIds: List<String>,
    continueWatching: List<com.mrunutv.player.data.ResumeEntry>,
    liveUpdated: Long,
    movieUpdated: Long,
    seriesUpdated: Long,
    loadingSection: ContentType?,
    errorMessage: String?,
    activeSection: ContentType?,
    onActiveSectionChange: (ContentType?) -> Unit,
    showSearch: Boolean,
    onShowSearchChange: (Boolean) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedSeries: MediaItemUi?,
    episodes: List<SeriesEpisodeUi>,
    episodesLoading: Boolean,
    episodesError: String?,
    onSelectSeries: (MediaItemUi?) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenSection: (ContentType, Boolean) -> Unit,
    onPlayPlaylist: (List<MediaItemUi>, Int) -> Unit,
    onSaveCredentials: (XtreamCredentials) -> Unit,
    // Section filter is separate from Master Search, and hoisted so it survives playback.
    sectionQuery: String = "",
    onSectionQueryChange: (String) -> Unit = {},
    selectedCategoryId: String = ALL_CATEGORY_ID,
    onSelectCategory: (String) -> Unit = {},
    // Id of the item that was playing when the player closed; focus returns to it.
    restoreFocusId: String? = null,
    onRestoreFocusHandled: () -> Unit = {},
    // v22: detail pages, sort/filter, search history and appearance
    seriesDetails: MediaDetails? = null,
    selectedMovie: MediaItemUi? = null,
    movieDetails: MediaDetails? = null,
    movieDetailsLoading: Boolean = false,
    onOpenMovie: (MediaItemUi, List<MediaItemUi>) -> Unit = { _, _ -> },
    onCloseMovie: () -> Unit = {},
    onPlayMovie: (fromStart: Boolean) -> Unit = {},
    browseOptions: BrowseOptions = BrowseOptions(),
    onBrowseOptionsChange: (BrowseOptions) -> Unit = {},
    recentSearches: List<String> = emptyList(),
    onCommitSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    skinId: String = "midnight",
    accentId: String = "auto",
    largeText: Boolean = false,
    onAppearanceChange: (String, String, Boolean) -> Unit = { _, _, _ -> },
    // v22.1 catch-up sync
    newItemIds: Set<String> = emptySet(),
    syncNotice: String? = null,
    onSyncNoticeShown: () -> Unit = {},
    // v22.4 home screen
    homePage: HomePage = HomePage.HOME,
    onHomePageChange: (HomePage) -> Unit = {},
    lastSection: ContentType? = null,
    onResumeEntry: ((com.mrunutv.player.data.ResumeEntry) -> Unit)? = null,
    onCheckUpdates: () -> Unit = {},
    onRemoveResume: (com.mrunutv.player.data.ResumeEntry) -> Unit = {},
    preferredLanguages: Set<String> = emptySet(),
    onLanguagesChange: (Set<String>) -> Unit = {},
    // "More like this" on the movie and series pages
    findSimilar: suspend (MediaItemUi) -> List<MediaItemUi> = { emptyList() },
    onOpenSimilar: (MediaItemUi) -> Unit = {}
) {
    // Opens by itself on first launch, when no provider has been entered yet.
    var showSetupDialog by remember { mutableStateOf(!credentials.isConfigured) }
    var showAppearance by remember { mutableStateOf(false) }
    var showLanguages by remember { mutableStateOf(false) }
    var showSupport by remember { mutableStateOf(false) }
    // The search screen hides while a detail page opened from it is showing, and comes back on Back.
    val searchVisible = showSearch && selectedSeries == null && selectedMovie == null
    var selectedSeason by remember(selectedSeries) { mutableStateOf<Int?>(null) }
    var categoryQuery by remember(activeSection) { mutableStateOf("") }
    // Open the keyboard only when the user explicitly opens Master Search, never when the
    // dialog is rebuilt after returning from the player.
    var searchKeyboardOnOpen by remember { mutableStateOf(false) }
    val openSearch = {
        searchKeyboardOnOpen = searchQuery.isBlank()
        onShowSearchChange(true)
    }

    var nowText by remember { mutableStateOf(formatClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowText = formatClock()
            delay(30_000L)
        }
    }

    LaunchedEffect(syncNotice) {
        if (syncNotice != null) {
            delay(9_000L)
            onSyncNoticeShown()
        }
    }
    val newCounts = remember(newItemIds) {
        ContentType.entries.associateWith { t -> newItemIds.count { it.startsWith("${t.name}_") } }
    }

    val allLoaded = remember(showSearch, liveItems, movieItems, seriesItems) {
        if (showSearch) liveItems + movieItems + seriesItems else emptyList()
    }
    val recentItems = remember(recentIds, liveItems, movieItems, seriesItems) {
        if (recentIds.isEmpty()) emptyList()
        else {
            val wanted = recentIds.take(10).toSet()
            val pool = liveItems.asSequence() + movieItems.asSequence() + seriesItems.asSequence()
            val found = pool.filter { it.id in wanted }.associateBy { it.id }
            recentIds.take(10).mapNotNull { found[it] }
        }
    }

    // Home screen data (v22.4)
    // Newest first, for the Recently Added rows and the banner (one sort per catalog change).
    val recentMovies = remember(movieItems, preferredLanguages) { newestWithArt(movieItems, preferredLanguages) }
    val recentSeries = remember(seriesItems, preferredLanguages) { newestWithArt(seriesItems, preferredLanguages) }
    // The banner alternates the three newest movies and the three newest series.
    val featured = remember(recentMovies, recentSeries) {
        val movies = recentMovies.take(3)
        val series = recentSeries.take(3)
        (0 until maxOf(movies.size, series.size)).flatMap { listOfNotNull(movies.getOrNull(it), series.getOrNull(it)) }
    }
    val favoriteItems = remember(favoriteIds, liveItems, movieItems, seriesItems) {
        if (favoriteIds.isEmpty()) emptyList()
        else (movieItems + seriesItems + liveItems).filter { it.id in favoriteIds }
    }
    val accountLines = remember(accountInfo, credentials) {
        val user = accountInfo?.username?.ifBlank { credentials.username } ?: credentials.username
        val expires = accountInfo?.expDateEpochSeconds?.let { epoch ->
            "Expires " + SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date(epoch * 1000L))
        } ?: "Connecting to account..."
        listOf(
            "User: $user",
            "Status: ${accountInfo?.status ?: "Unknown"}",
            expires,
            "Streams in use: ${accountInfo?.activeCons ?: "0"} of ${accountInfo?.maxCons ?: "1"}"
        )
    }
    val resumeEntry: (com.mrunutv.player.data.ResumeEntry) -> Unit = onResumeEntry ?: { entry ->
        val resumeItem = MediaItemUi(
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
        onPlayPlaylist(listOf(resumeItem), 0)
    }
    val openItem: (MediaItemUi, List<MediaItemUi>) -> Unit = { item, list ->
        when (item.type) {
            ContentType.SERIES -> onSelectSeries(item)
            ContentType.MOVIE -> onOpenMovie(item, list.filter { it.type == ContentType.MOVIE })
            ContentType.LIVE -> {
                val live = list.filter { it.type == ContentType.LIVE && it.streamUrl.isNotBlank() }
                onPlayPlaylist(live, live.indexOfFirst { it.id == item.id }.coerceAtLeast(0))
            }
        }
    }

    val detailItem = selectedMovie ?: selectedSeries
    // Worked out again when the page changes or a sync brings a new catalog.
    val similar by produceState(emptyList<MediaItemUi>(), detailItem?.id, movieItems, seriesItems) {
        value = emptyList()
        if (detailItem != null) value = findSimilar(detailItem)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
            .padding(horizontal = 28.dp, vertical = 12.dp)
    ) {
        if (selectedMovie == null && selectedSeries == null && activeSection == null) {
            HomeShell(
                page = homePage,
                onPageChange = onHomePageChange,
                newCounts = newCounts,
                loadingSection = loadingSection,
                featured = featured,
                recentMovies = recentMovies,
                recentSeries = recentSeries,
                continueWatching = continueWatching,
                favorites = favoriteItems,
                favoriteIds = favoriteIds,
                newItemIds = newItemIds,
                accountLines = accountLines,
                syncNotice = syncNotice,
                restoreFocusId = restoreFocusId.takeIf { !searchVisible },
                onRestoreFocusHandled = onRestoreFocusHandled,
                lastSection = lastSection,
                onOpenSection = { type ->
                    onActiveSectionChange(type)
                    onOpenSection(type, false)
                },
                onOpenSearch = openSearch,
                onOpenAppearance = { showAppearance = true },
                onOpenLanguages = { showLanguages = true },
                languagesSummary = if (preferredLanguages.isEmpty()) "All languages" else preferredLanguages.sorted().joinToString(", "),
                onOpenSource = { showSetupDialog = true },
                onSyncAll = {
                    onOpenSection(ContentType.LIVE, true)
                    onOpenSection(ContentType.MOVIE, true)
                    onOpenSection(ContentType.SERIES, true)
                },
                onResume = resumeEntry,
                onRemoveResume = onRemoveResume,
                onCheckUpdates = onCheckUpdates,
                onOpenSupport = { showSupport = true },
                onOpenItem = openItem
            )
        } else Column(modifier = Modifier.fillMaxSize()) {
            // Pro Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(AccentTeal, Color(0xFF2979FF)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Tv, contentDescription = null, tint = Color(0xFF061022), modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("MrunuTv", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(nowText, color = TextMuted, fontSize = 14.sp)
                    }
                }

                if (syncNotice != null) {
                    Text(
                        syncNotice,
                        color = AccentTeal,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 18.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeaderChipButton(
                        icon = Icons.Default.Search,
                        label = if (searchQuery.isBlank()) "Master Search" else "Search: $searchQuery",
                        onClick = openSearch
                    )
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear Search", tint = TextMuted)
                        }
                    }
                    HeaderChipButton(
                        icon = Icons.Default.Palette,
                        label = "Appearance",
                        onClick = { showAppearance = true }
                    )
                    HeaderChipButton(
                        icon = Icons.Default.Settings,
                        label = "Source",
                        onClick = { showSetupDialog = true }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (selectedMovie != null) {
                val resume = continueWatching.firstOrNull { it.itemId == selectedMovie.id }
                LaunchedEffect(restoreFocusId) {
                    if (restoreFocusId != null && !searchVisible) onRestoreFocusHandled()
                }
                MovieDetailScreen(
                    item = selectedMovie,
                    details = movieDetails,
                    loading = movieDetailsLoading,
                    isFavorite = selectedMovie.id in favoriteIds,
                    resumePositionMs = resume?.positionMs ?: 0L,
                    resumeDurationMs = resume?.durationMs ?: 0L,
                    onPlay = onPlayMovie,
                    onToggleFavorite = { onToggleFavorite(selectedMovie.id) },
                    onBack = onCloseMovie,
                    similar = similar,
                    favoriteIds = favoriteIds,
                    newItemIds = newItemIds,
                    onOpenSimilar = onOpenSimilar
                )
            } else if (selectedSeries != null) {
                // Series Episodes Screen with Season Filter Chips
                // Newest first: latest season and latest episode at the top (v22.3).
                val seasons = remember(episodes) { episodes.map { it.season }.distinct().sortedDescending() }
                val visibleEpisodes = remember(episodes, selectedSeason) {
                    val chosen = if (selectedSeason == null) episodes else episodes.filter { it.season == selectedSeason }
                    chosen.sortedWith(compareByDescending<SeriesEpisodeUi> { it.season }.thenByDescending { it.episodeNum })
                }

                var similarTab by remember(selectedSeries.id) { mutableStateOf(false) }
                val showSimilar = similarTab && similar.isNotEmpty()

                SeriesInfoHeader(
                    series = selectedSeries,
                    details = seriesDetails,
                    isFavorite = selectedSeries.id in favoriteIds,
                    episodeCount = episodes.size,
                    onToggleFavorite = { onToggleFavorite(selectedSeries.id) },
                    onBack = { onSelectSeries(null) },
                    compact = showSimilar
                )

                if (seasons.size > 1 || similar.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        item {
                            FilterPill(if (seasons.size > 1) "All Seasons" else "Episodes", !showSimilar && selectedSeason == null) {
                                similarTab = false
                                selectedSeason = null
                            }
                        }
                        if (similar.isNotEmpty()) item {
                            FilterPill("More like this", showSimilar) { similarTab = true }
                        }
                        if (seasons.size > 1) items(seasons) { s ->
                            FilterPill("Season $s", !showSimilar && selectedSeason == s) {
                                similarTab = false
                                selectedSeason = s
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                when {
                    showSimilar -> SimilarRow(similar, favoriteIds, newItemIds, onOpenSimilar, heading = null)
                    episodesLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentTeal)
                    }
                    !episodesError.isNullOrBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Error loading episodes: $episodesError", color = Color(0xFFFF8A80))
                    }
                    visibleEpisodes.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No episodes found.", color = TextMuted)
                    }
                    else -> {
                        val queue = visibleEpisodes.map { ep -> ep.toMediaItem(selectedSeries.rawId, selectedSeries.title) }
                        // The list shows newest first, but playback runs oldest to newest so Next and
                        // the next-episode countdown move forward through the series.
                        // It always holds every season, so a season picked above runs on into the next
                        // one and only the real last episode counts as the end of the series.
                        val playOrder = remember(episodes, selectedSeries) {
                            episodes.map { ep -> ep.toMediaItem(selectedSeries.rawId, selectedSeries.title) }.sortedWith(compareBy<MediaItemUi>({ it.season ?: 0 }, { it.episodeNum ?: 0 }))
                        }
                        val episodeListState = rememberLazyListState()
                        val episodeRestoreRequester = remember { FocusRequester() }
                        RestoreFocusEffect(
                            restoreFocusId = restoreFocusId.takeIf { !searchVisible },
                            itemIds = queue.map { it.id },
                            scrollToIndex = { episodeListState.scrollToItem(it) },
                            requester = episodeRestoreRequester,
                            onHandled = onRestoreFocusHandled
                        )
                        LazyColumn(state = episodeListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsIndexed(queue, key = { _, ep -> ep.id }) { _, ep ->
                                MediaListRow(
                                    modifier = if (ep.id == restoreFocusId) Modifier.focusRequester(episodeRestoreRequester) else Modifier,
                                    item = ep,
                                    isFavorite = ep.id in favoriteIds,
                                    onToggleFavorite = { onToggleFavorite(ep.id) },
                                    onClick = {
                                        onPlayPlaylist(playOrder, playOrder.indexOfFirst { it.id == ep.id }.coerceAtLeast(0))
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (activeSection == null) {
                // The home screen itself is drawn by HomeShell (v22.4).
            } else {
                // Section List with Real Category Chips + Favorites Toggle
                val currentItems = when (activeSection) {
                    ContentType.LIVE -> liveItems
                    ContentType.MOVIE -> movieItems
                    ContentType.SERIES -> seriesItems
                }
                val providerCategories = when (activeSection) {
                    ContentType.LIVE -> liveCategories
                    ContentType.MOVIE -> movieCategories
                    ContentType.SERIES -> seriesCategories
                    null -> emptyList()
                }
                // Keep every provider category, in provider order, including zero-item categories.
                val categories = remember(providerCategories, currentItems, favoriteIds, newItemIds, preferredLanguages) {
                    val newCount = currentItems.count { it.id in newItemIds }
                    val newCategory = if (newCount > 0) listOf(com.mrunutv.player.data.CategoryUi(NEW_CATEGORY_ID, "New", newCount)) else emptyList()
                    val counts = currentItems.groupingBy { it.categoryId }.eachCount()
                    val providerIds = providerCategories.map { it.id }.toSet()
                    // Categories in the chosen languages come first; the rest keep the provider's order.
                    val fromProvider = providerCategories.map { it.copy(itemCount = counts[it.id] ?: 0) }
                        .sortedBy { if (preferredLanguages.isNotEmpty() && com.mrunutv.player.data.Languages.fromCategory(it.name) in preferredLanguages) 0 else 1 }
                    val fallback = currentItems
                        .filter { it.categoryId !in providerIds && it.category.isNotBlank() }
                        .distinctBy { it.categoryId }
                        .map { com.mrunutv.player.data.CategoryUi(it.categoryId, it.category, counts[it.categoryId] ?: 0) }
                    listOf(com.mrunutv.player.data.CategoryUi(ALL_CATEGORY_ID, "All", currentItems.size),
                        com.mrunutv.player.data.CategoryUi(FAVORITES_CATEGORY_ID, "Favorites", currentItems.count { it.id in favoriteIds })) + newCategory + fromProvider + fallback
                }
                val visibleCategories = remember(categories, categoryQuery) {
                    if (categoryQuery.isBlank()) categories else categories.filter { it.name.contains(categoryQuery, ignoreCase = true) }
                }
                // Match on category id, not display name: providers can repeat names, and a provider
                // category literally called "All" or "Favorites" used to collide with the built-ins.
                val genres = remember(currentItems) { topGenres(currentItems) }
                // "Languages: Mine" applies to Movies and Series when nothing narrower is chosen;
                // picking a category shows all of it, whatever its language.
                val languageFilter = preferredLanguages.isNotEmpty() && browseOptions.myLanguages &&
                    activeSection != ContentType.LIVE &&
                    selectedCategoryId in setOf(ALL_CATEGORY_ID, FAVORITES_CATEGORY_ID, NEW_CATEGORY_ID)
                val filtered = remember(currentItems, selectedCategoryId, sectionQuery, favoriteIds, browseOptions, newItemIds, languageFilter, preferredLanguages) {
                    val base = currentItems.filter { item ->
                        if (languageFilter && item.language != null && item.language !in preferredLanguages) return@filter false
                        val catMatch = when (selectedCategoryId) {
                            ALL_CATEGORY_ID -> true
                            FAVORITES_CATEGORY_ID -> item.id in favoriteIds
                            NEW_CATEGORY_ID -> item.id in newItemIds
                            else -> item.categoryId == selectedCategoryId
                        }
                        val qMatch = sectionQuery.isBlank() || item.title.contains(sectionQuery, ignoreCase = true)
                        catMatch && qMatch
                    }
                    applyBrowseOptions(base, browseOptions)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvTextButton(onClick = { onActiveSectionChange(null) }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = AccentTeal)
                            Spacer(Modifier.width(4.dp))
                            Text("Dashboard", color = Color.White)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("${activeSection.name}  •  ${filtered.size}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvSearchField(
                            value = sectionQuery,
                            onValueChange = onSectionQueryChange,
                            placeholder = "Filter titles (OK to type)",
                            modifier = Modifier.width(260.dp)
                        )
                        val syncing = loadingSection == activeSection
                        TvButton(
                            onClick = { onOpenSection(activeSection, true) },
                            enabled = !syncing,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentTeal, contentColor = Color(0xFF061022))
                        ) {
                            if (syncing) {
                                CircularProgressIndicator(color = Color(0xFF061022), strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (syncing) "Syncing" else "Sync")
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                BrowseFilterBar(
                    options = browseOptions,
                    onChange = onBrowseOptionsChange,
                    genres = genres,
                    showMovieFilters = activeSection != ContentType.LIVE,
                    resultCount = filtered.size,
                    modifier = Modifier.fillMaxWidth(),
                    showLanguageChip = preferredLanguages.isNotEmpty() && activeSection != ContentType.LIVE
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Left-side Categories Pane (Smarters / Fire TV D-pad friendly)
                    Column(
                        modifier = Modifier
                            .width(220.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(LocalLook.current.skin.pane)
                            .border(BorderStroke(1.dp, Color(0x1FFFFFFF)), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            "CATEGORIES (${categories.size})",
                            color = AccentTeal,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                        TvSearchField(
                            value = categoryQuery,
                            onValueChange = { categoryQuery = it },
                            placeholder = "Search categories",
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(visibleCategories, key = { "cat_${it.id}" }) { category ->
                                val cat = category.name
                                var focused by remember { mutableStateOf(false) }
                                val isSelected = selectedCategoryId == category.id
                                val bg = when {
                                    isSelected -> AccentTeal
                                    focused -> SurfaceFocused
                                    else -> Color.Transparent
                                }
                                val fg = if (isSelected) Color(0xFF061022) else Color.White
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bg)
                                        .border(
                                            BorderStroke(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .onFocusChanged { focused = it.isFocused }
                                        .focusable()
                                        .clickable { onSelectCategory(category.id) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = cat,
                                        color = fg,
                                        fontSize = 15.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = category.itemCount.toString(),
                                        color = fg.copy(alpha = if (isSelected) 0.85f else 0.72f),
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(start = 6.dp)
                                    )
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = Color(0xFF061022),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Right-side Items List
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        // A catch-up sync keeps the saved list on screen; the full-screen spinner is
                        // only for the very first download.
                        if (loadingSection == activeSection && currentItems.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = AccentTeal)
                                    Spacer(Modifier.height(12.dp))
                                    Text("Syncing ${activeSection.name} catalog...", color = Color.White)
                                }
                            }
                        } else if (!errorMessage.isNullOrBlank() && currentItems.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Error: $errorMessage", color = Color(0xFFFF8A80))
                                    TvButton(onClick = { onOpenSection(activeSection, true) }) { Text("Retry") }
                                }
                            }
                        } else if (activeSection != ContentType.LIVE) {
                            // Movies and Series: poster wall with a banner for the focused title.
                            PosterBrowser(
                                items = filtered,
                                favoriteIds = favoriteIds,
                                newItemIds = newItemIds,
                                restoreFocusId = restoreFocusId.takeIf { !searchVisible },
                                onRestoreFocusHandled = onRestoreFocusHandled,
                                onOpen = { item ->
                                    if (item.type == ContentType.SERIES) onSelectSeries(item)
                                    else onOpenMovie(item, filtered)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val itemListState = rememberLazyListState()
                            val itemRestoreRequester = remember { FocusRequester() }
                            RestoreFocusEffect(
                                restoreFocusId = restoreFocusId.takeIf { !searchVisible },
                                itemIds = filtered.map { it.id },
                                scrollToIndex = { itemListState.scrollToItem(it) },
                                requester = itemRestoreRequester,
                                onHandled = onRestoreFocusHandled
                            )
                            LazyColumn(state = itemListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(filtered, key = { _, item -> item.id }) { _, item ->
                                    MediaListRow(
                                        modifier = if (item.id == restoreFocusId) Modifier.focusRequester(itemRestoreRequester) else Modifier,
                                        item = item,
                                        isNew = item.id in newItemIds,
                                        isFavorite = item.id in favoriteIds,
                                        onToggleFavorite = { onToggleFavorite(item.id) },
                                        onClick = {
                                            if (item.type == ContentType.SERIES) {
                                                onSelectSeries(item)
                                            } else {
                                                val playable = filtered.filter { it.streamUrl.isNotBlank() }
                                                val startIdx = playable.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                                if (playable.isNotEmpty()) onPlayPlaylist(playable, startIdx)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (searchVisible) {
        MasterSearchDialog(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            allItems = allLoaded,
            onDismiss = { onShowSearchChange(false) },
            onSelectSeries = { onSelectSeries(it) },
            onOpenMovie = onOpenMovie,
            onPlayPlaylist = onPlayPlaylist,
            recentSearches = recentSearches,
            onCommitSearch = onCommitSearch,
            onClearRecentSearches = onClearRecentSearches,
            startEditing = searchKeyboardOnOpen,
            onStartEditingConsumed = { searchKeyboardOnOpen = false },
            restoreFocusId = restoreFocusId,
            onRestoreFocusHandled = onRestoreFocusHandled,
            preferredLanguages = preferredLanguages,
            onLoadAll = {
                onOpenSection(ContentType.LIVE, false)
                onOpenSection(ContentType.MOVIE, false)
                onOpenSection(ContentType.SERIES, false)
            }
        )
    }

    if (showLanguages) {
        LanguagesDialog(
            items = remember(movieItems, seriesItems) { movieItems + seriesItems },
            selected = preferredLanguages,
            onChange = onLanguagesChange,
            onDismiss = { showLanguages = false }
        )
    }

    if (showSupport) SupportDialog(onDismiss = { showSupport = false })

    if (showAppearance) {
        AppearanceDialog(
            skinId = skinId,
            accentId = accentId,
            largeText = largeText,
            onChange = onAppearanceChange,
            onDismiss = { showAppearance = false }
        )
    }

    if (showSetupDialog) {
        SourceDialog(
            initial = credentials,
            firstRun = !credentials.isConfigured,
            onDismiss = { showSetupDialog = false },
            onSave = {
                showSetupDialog = false
                onSaveCredentials(it)
            }
        )
    }
}

/**
 * The newest titles that have a poster, for the home rows. A title the provider lists once per
 * language ("Show (Tamil)", "Show (Telugu)") appears once, as its newest version.
 */
private fun newestWithArt(items: List<MediaItemUi>, languages: Set<String> = emptySet(), limit: Int = 20): List<MediaItemUi> {
    val newest = items.asSequence()
        .filter { !it.logoUrl.isNullOrBlank() }
        .sortedByDescending { it.addedEpochSeconds }
    // With languages chosen, Home shows only those. If none of them has anything, show everything.
    if (languages.isNotEmpty()) {
        val mine = newest.filter { it.language in languages }.distinctBy { baseTitle(it.title) }.take(limit).toList()
        if (mine.isNotEmpty()) return mine
    }
    return newest.distinctBy { baseTitle(it.title) }.take(limit).toList()
}

private val bracketed = Regex("""\([^)]*\)|\[[^\]]*]""")

/** The title without bracketed tags such as language, year or quality: "Dada (2026) (Telugu)" -> "dada". */
internal fun baseTitle(title: String): String =
    title.replace(bracketed, " ").replace(Regex("\\s+"), " ").trim().lowercase(Locale.ROOT).ifEmpty { title.lowercase(Locale.ROOT) }

@Composable
private fun HeaderChipButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) FocusFill else SurfaceCard, label = "chipBg")
    val fg = if (focused) FocusText else Color.White
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(BorderStroke(if (focused) 2.dp else 1.dp, if (focused) AccentTeal else Color(0x22FFFFFF)), RoundedCornerShape(8.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    // Focus is white (see TvButtons.kt); a chosen pill keeps a highlight-colored ring while focused.
    val bg = when {
        focused -> FocusFill
        selected -> AccentTeal
        else -> SurfaceCard
    }
    val fg = when {
        focused -> FocusText
        selected -> Color(0xFF061022)
        else -> Color.White
    }
    val scale by androidx.compose.animation.core.animateFloatAsState(if (focused) 1.08f else 1f, label = "pillScale")
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(BorderStroke(if (focused && selected) 3.dp else 0.dp, if (focused && selected) AccentTeal else Color.Transparent), RoundedCornerShape(18.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(label, color = fg, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun MediaListRow(
    item: MediaItemUi,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isNew: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) SurfaceFocused else SurfaceCard)
            // A thick white ring for focus, like the cards: no skin or highlight color is white.
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) FocusFill else Color(0x14FFFFFF)), RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThumbnailImage(
            url = item.logoUrl,
            contentDescription = item.title,
            type = item.type,
            modifier = Modifier.size(width = 68.dp, height = 44.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.category, color = TextMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isNew) NewBadge(Modifier.padding(end = 6.dp))
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = "Favorite",
                tint = if (isFavorite) Color(0xFFFFD54F) else TextMuted
            )
        }
    }
}

@Composable
private fun DashboardHeroTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradient: List<Color>,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRefresh: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(gradient))
            .border(BorderStroke(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent), RoundedCornerShape(14.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(44.dp))
                } else {
                    Icon(icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(64.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0x33000000))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(subtitle, color = Color.White, fontSize = 14.sp)
            IconButton(onClick = onRefresh, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Color(0xFF28B8A2) else SurfaceCard)
            .border(BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0x22FFFFFF)), RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = title, tint = AccentTeal.takeIf { !focused } ?: Color(0xFF061022), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = if (focused) Color(0xFF061022) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Full-screen search (v22): tabs for Live / Movies / Series, recent searches, and matching that
 * ignores case, accents, dots and spaces. Matching runs off the main thread after a short pause
 * in typing, so big catalogs don't stall the remote.
 */
@Composable
private fun MasterSearchDialog(
    query: String,
    onQueryChange: (String) -> Unit,
    allItems: List<MediaItemUi>,
    onDismiss: () -> Unit,
    onSelectSeries: (MediaItemUi) -> Unit,
    onOpenMovie: (MediaItemUi, List<MediaItemUi>) -> Unit,
    onPlayPlaylist: (List<MediaItemUi>, Int) -> Unit,
    startEditing: Boolean,
    onStartEditingConsumed: () -> Unit,
    restoreFocusId: String?,
    onRestoreFocusHandled: () -> Unit,
    recentSearches: List<String>,
    onCommitSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    preferredLanguages: Set<String>,
    onLoadAll: () -> Unit
) {
    val look = LocalLook.current
    var tab by remember { mutableStateOf<ContentType?>(null) }
    var normalized by remember(allItems) { mutableStateOf<List<String>?>(null) }
    var results by remember { mutableStateOf<List<MediaItemUi>?>(null) }
    val resultsState = rememberLazyListState()
    val restoreRequester = remember { FocusRequester() }

    LaunchedEffect(allItems) {
        normalized = withContext(Dispatchers.Default) { allItems.map { normalizeForSearch(it.title) } }
    }
    LaunchedEffect(query, tab, normalized, preferredLanguages) {
        val index = normalized ?: return@LaunchedEffect
        if (query.isBlank()) {
            results = emptyList()
            return@LaunchedEffect
        }
        if (results != null) delay(180L) // wait for a pause in typing
        results = withContext(Dispatchers.Default) {
            // Matches in the chosen languages first; nothing is hidden.
            val found = searchCatalog(allItems, index, query, tab)
            if (preferredLanguages.isEmpty()) found else found.sortedBy { if (it.language in preferredLanguages) 0 else 1 }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
                .padding(horizontal = 40.dp, vertical = 24.dp)
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = look.accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Search", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("${allItems.size} titles", color = TextMuted, fontSize = 15.sp)
                    Spacer(Modifier.width(12.dp))
                    TvTextButton(onClick = onDismiss) { Text("Close", color = Color.White) }
                }
                Spacer(Modifier.height(12.dp))
                TvSearchField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = "Search Live, Movies, Series (OK to type)",
                    modifier = Modifier.fillMaxWidth(),
                    startEditing = startEditing,
                    onStartEditingConsumed = onStartEditingConsumed,
                    requestInitialFocus = !startEditing && restoreFocusId == null,
                    onSubmit = { onCommitSearch(query) }
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf<Pair<ContentType?, String>>(
                        null to "All",
                        ContentType.LIVE to "Live TV",
                        ContentType.MOVIE to "Movies",
                        ContentType.SERIES to "Series"
                    ).forEach { (type, label) ->
                        FilterPill(label, tab == type) { tab = type }
                    }
                }
                Spacer(Modifier.height(14.dp))

                val current = results
                when {
                    allItems.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No catalogs loaded yet.", color = TextMuted)
                        TvButton(onClick = onLoadAll) { Text("Load catalogs") }
                    }
                    query.isBlank() -> RecentSearchesPanel(
                        recentSearches = recentSearches,
                        onPick = onQueryChange,
                        onClear = onClearRecentSearches
                    )
                    current == null -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = look.accent)
                    }
                    current.isEmpty() -> Text(
                        "No matches for \u201C$query\u201D. Try fewer letters, or another tab.",
                        color = TextMuted
                    )
                    else -> {
                        RestoreFocusEffect(
                            restoreFocusId = restoreFocusId,
                            itemIds = current.map { it.id },
                            scrollToIndex = { resultsState.scrollToItem(it) },
                            requester = restoreRequester,
                            onHandled = onRestoreFocusHandled
                        )
                        LazyColumn(state = resultsState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            itemsIndexed(current, key = { _, item -> item.id }) { _, item ->
                                SearchResultRow(
                                    item = item,
                                    modifier = if (item.id == restoreFocusId) Modifier.focusRequester(restoreRequester) else Modifier,
                                    onClick = {
                                        onCommitSearch(query)
                                        when (item.type) {
                                            ContentType.SERIES -> onSelectSeries(item)
                                            ContentType.MOVIE -> onOpenMovie(item, current.filter { it.type == ContentType.MOVIE })
                                            ContentType.LIVE -> {
                                                val live = current.filter { it.type == ContentType.LIVE && it.streamUrl.isNotBlank() }
                                                onPlayPlaylist(live, live.indexOfFirst { it.id == item.id }.coerceAtLeast(0))
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSearchesPanel(
    recentSearches: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (recentSearches.isEmpty()) {
            Text(
                "Press OK on the search box and type a channel, movie or series. " +
                    "Dots, spaces and accents don't matter, and words can be in any order.",
                color = TextMuted,
                fontSize = 16.sp
            )
        } else {
            Text("Recent searches", color = TextMuted, fontSize = 15.sp)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recentSearches.forEach { q -> FilterPill(q, false) { onPick(q) } }
                FilterPill("Clear history", false, onClear)
            }
        }
    }
}

@Composable
private fun SearchResultRow(item: MediaItemUi, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) SurfaceFocused else Color.Transparent)
            .border(BorderStroke(if (focused) 3.dp else 0.dp, if (focused) FocusFill else Color.Transparent), RoundedCornerShape(8.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val poster = item.type != ContentType.LIVE
        ThumbnailImage(
            item.logoUrl, item.title, item.type,
            if (poster) Modifier.size(width = 40.dp, height = 60.dp) else Modifier.size(width = 64.dp, height = 40.dp),
            decodeWidth = if (poster) 120 else 160,
            decodeHeight = if (poster) 180 else 100
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MetaLine(item.year?.toString(), item.rating, item.category)
        }
        val typeLabel = when (item.type) {
            ContentType.LIVE -> "LIVE"
            ContentType.MOVIE -> "MOVIE"
            ContentType.SERIES -> "SERIES"
        }
        Text(typeLabel, color = look.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Provider form, built for a TV remote. The remote moves between the fields without opening the
 * keyboard; OK starts typing, and the keyboard's Next key goes straight on to the next field.
 * Back steps out one level at a time (typing, then the form) so a stray press can't lose what was typed.
 */
@Composable
private fun SourceDialog(
    initial: XtreamCredentials,
    firstRun: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (XtreamCredentials) -> Unit
) {
    var host by remember(initial) { mutableStateOf(initial.host) }
    var user by remember(initial) { mutableStateOf(initial.username) }
    var pass by remember(initial) { mutableStateOf(initial.password) }
    var preferTs by remember(initial) { mutableStateOf(initial.preferTsForLive) }
    var showPassword by remember { mutableStateOf(false) }

    var editingField by remember { mutableStateOf<Int?>(null) }
    // The field the keyboard was last open for, until the remote moves somewhere else.
    var lastEdited by remember { mutableStateOf<Int?>(null) }
    var lastBackAtMs by remember { mutableLongStateOf(0L) }
    val fields = remember { List(3) { FocusRequester() } }
    val saveButton = remember { FocusRequester() }
    val cancelButton = remember { FocusRequester() }
    var saveFocused by remember { mutableStateOf(false) }
    var cancelFocused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val complete = host.isNotBlank() && user.isNotBlank() && pass.isNotBlank()
    val changed = host != initial.host || user != initial.username ||
        pass != initial.password || preferTs != initial.preferTsForLive

    fun edit(index: Int) {
        lastEdited = index
        editingField = index
    }
    fun focusOn(target: FocusRequester) {
        editingField = null
        lastEdited = null
        scope.launch { target.requestFocusSafely() }
    }
    fun focusButtons() = focusOn(if (complete) saveButton else cancelButton)

    LaunchedEffect(Unit) { fields[0].requestFocusSafely() }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = SurfaceCard,
        title = { Text(if (firstRun) "Welcome to MrunuTV" else "Edit Xtream Source", color = Color.White) },
        text = {
            // Inside the dialog's content, so this runs before the dialog's own Back handling.
            // The Fire TV keyboard closes on Back and also passes it on, by which time the field may
            // have lost focus, so go by the last edited field and ignore a repeat of the same press.
            BackHandler {
                val now = SystemClock.uptimeMillis()
                val repeated = now - lastBackAtMs < 400L
                lastBackAtMs = now
                val field = editingField ?: lastEdited
                when {
                    repeated -> Unit
                    field != null -> focusOn(fields[field])
                    changed && !cancelFocused -> focusOn(cancelButton)
                    else -> onDismiss()
                }
            }
            // Scrolls so the field being typed in stays visible above the keyboard.
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (firstRun) {
                    Text(
                        "Enter the server address, username and password from your IPTV provider. They're saved only on this device. You can change them later in Settings > Source.",
                        color = TextMuted, fontSize = 15.sp
                    )
                }
                val field: @Composable (Int, String, String, KeyboardType, VisualTransformation, (String) -> Unit) -> Unit =
                    { index, label, value, keyboardType, transformation, onChange ->
                        TvFormField(
                            value = value,
                            onValueChange = onChange,
                            label = label,
                            requester = fields[index],
                            editing = editingField == index,
                            onStartEditing = { edit(index) },
                            onFocusLost = { if (editingField == index) editingField = null },
                            onImeNext = { if (index < fields.lastIndex) edit(index + 1) else focusButtons() },
                            onImePrevious = { if (index > 0) edit(index - 1) else focusOn(fields[0]) },
                            onMoveUp = { focusOn(fields[(index - 1).coerceAtLeast(0)]) },
                            onMoveDown = { if (index < fields.lastIndex) focusOn(fields[index + 1]) else focusButtons() },
                            imeAction = if (index < fields.lastIndex) ImeAction.Next else ImeAction.Done,
                            keyboardType = keyboardType,
                            visualTransformation = transformation
                        )
                    }
                field(0, "Host URL", host, KeyboardType.Uri, VisualTransformation.None) { host = it }
                field(1, "Username / ID", user, KeyboardType.Text, VisualTransformation.None) { user = it }
                field(
                    2, "Password", pass, KeyboardType.Password,
                    if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
                ) { pass = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = showPassword, onCheckedChange = { showPassword = it })
                    Text("Show password", color = Color.White)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = preferTs, onCheckedChange = { preferTs = it })
                    Text("Use .ts for Live TV (recommended)", color = Color.White)
                }
            }
        },
        confirmButton = {
            TvButton(
                enabled = complete,
                onClick = {
                    onSave(
                        initial.copy(
                            host = XtreamCredentials.normalizeHost(host),
                            username = user.trim(),
                            password = pass,
                            preferTsForLive = preferTs
                        )
                    )
                },
                modifier = Modifier.focusRequester(saveButton).onFocusChanged { saveFocused = it.isFocused },
                border = if (saveFocused) BorderStroke(2.dp, Color.White) else null,
                colors = ButtonDefaults.buttonColors(containerColor = AccentTeal, contentColor = Color(0xFF061022))
            ) { Text("Save & Reload") }
        },
        dismissButton = {
            TvTextButton(
                onClick = onDismiss,
                modifier = Modifier.focusRequester(cancelButton).onFocusChanged { cancelFocused = it.isFocused },
                border = if (cancelFocused) BorderStroke(2.dp, Color.White) else null
            ) { Text("Cancel", color = Color.White) }
        }
    )
}

/** A form field that opens the keyboard only after OK, like [TvSearchField]. */
@Composable
private fun TvFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    requester: FocusRequester,
    editing: Boolean,
    onStartEditing: () -> Unit,
    onFocusLost: () -> Unit,
    onImeNext: () -> Unit,
    onImePrevious: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    imeAction: ImeAction,
    keyboardType: KeyboardType,
    visualTransformation: VisualTransformation
) {
    var wrapperFocused by remember { mutableStateOf(false) }
    var fieldHadFocus by remember { mutableStateOf(false) }
    val fieldRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(editing) {
        if (editing) {
            fieldRequester.requestFocusSafely()
            keyboard?.show()
        }
    }

    Box(
        modifier = Modifier
            .focusRequester(requester)
            .onFocusChanged { wrapperFocused = it.isFocused }
            .clickable(enabled = !editing, onClick = onStartEditing)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = editing,
            singleLine = true,
            label = { Text(label) },
            visualTransformation = visualTransformation,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = keyboardType,
                imeAction = imeAction
            ),
            keyboardActions = KeyboardActions(
                onNext = { onImeNext() },
                onDone = { onImeNext() },
                onPrevious = { onImePrevious() }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fieldRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        fieldHadFocus = true
                    } else if (fieldHadFocus) {
                        fieldHadFocus = false
                        onFocusLost()
                    }
                }
                // Up and Down reach the field once the keyboard is closed; use them to change field.
                .onPreviewKeyEvent { event ->
                    val move = when (event.key) {
                        Key.DirectionUp -> onMoveUp
                        Key.DirectionDown -> onMoveDown
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown) move()
                    true
                },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                disabledTextColor = Color.White,
                focusedBorderColor = AccentTeal,
                disabledBorderColor = if (wrapperFocused) AccentTeal else LocalLook.current.skin.border,
                disabledLabelColor = if (wrapperFocused) AccentTeal else TextMuted
            )
        )
    }
}

private fun formatClock(): String =
    SimpleDateFormat("hh:mm a   •   MMMM d, yyyy", Locale.US).format(Date())

private fun formatUpdated(millis: Long, count: Int, newCount: Int = 0): String {
    if (millis <= 0L) return "Tap to sync"
    val mins = ((System.currentTimeMillis() - millis) / 60_000L).coerceAtLeast(0L)
    val age = when {
        mins < 1 -> "just now"
        mins < 60 -> "${mins}m ago"
        else -> "${mins / 60}h ago"
    }
    val fresh = if (newCount > 0) "  •  $newCount new" else ""
    return "Synced $age  •  $count items$fresh"
}

const val ALL_CATEGORY_ID = "__all__"
const val FAVORITES_CATEGORY_ID = "__favorites__"
const val NEW_CATEGORY_ID = "__new__"

/**
 * A search box that is safe to sit in the D-pad path on Android TV / Fire TV.
 *
 * Compose text fields open the on-screen keyboard as soon as they receive focus. On a TV remote,
 * focus moves onto a field just by pressing Up from the first result, so the keyboard kept
 * popping up while the user was only browsing. Here the remote focuses a lightweight wrapper;
 * the real text field is enabled (and the keyboard shown) only after the user presses OK.
 * Leaving the field (D-pad, or the keyboard's Search/Done key) turns editing off again.
 */
@Composable
private fun TvSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 16.sp,
    startEditing: Boolean = false,
    onStartEditingConsumed: () -> Unit = {},
    requestInitialFocus: Boolean = false,
    onSubmit: () -> Unit = {}
) {
    var editing by remember { mutableStateOf(false) }
    var fieldHadFocus by remember { mutableStateOf(false) }
    var wrapperFocused by remember { mutableStateOf(false) }
    val wrapperRequester = remember { FocusRequester() }
    val fieldRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (startEditing) {
            onStartEditingConsumed()
            editing = true
        } else if (requestInitialFocus) {
            wrapperRequester.requestFocusSafely()
        }
    }

    LaunchedEffect(editing) {
        if (editing) {
            fieldRequester.requestFocusSafely()
            keyboard?.show()
        }
    }

    fun finishEditing() {
        onSubmit()
        keyboard?.hide()
        val moved = focusManager.moveFocus(FocusDirection.Down)
        editing = false
        if (!moved) {
            scope.launch {
                delay(48L)
                runCatching { wrapperRequester.requestFocus() }
            }
        }
    }

    Box(
        modifier = modifier
            .focusRequester(wrapperRequester)
            .onFocusChanged { wrapperFocused = it.isFocused }
            .focusable(enabled = !editing)
            .clickable(enabled = !editing) { editing = true }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = editing,
            singleLine = true,
            placeholder = { Text(placeholder, color = TextMuted, fontSize = fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = if (wrapperFocused || editing) AccentTeal else TextMuted
                )
            },
            trailingIcon = {
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = { finishEditing() },
                onDone = { finishEditing() }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fieldRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        fieldHadFocus = true
                    } else if (fieldHadFocus) {
                        fieldHadFocus = false
                        editing = false
                    }
                },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                disabledTextColor = Color.White,
                focusedBorderColor = AccentTeal,
                unfocusedBorderColor = LocalLook.current.skin.border,
                disabledBorderColor = if (wrapperFocused) AccentTeal else LocalLook.current.skin.border,
                disabledPlaceholderColor = TextMuted,
                disabledLeadingIconColor = TextMuted,
                disabledTrailingIconColor = TextMuted
            )
        )
    }
}

/**
 * After the player closes, scroll to the item that was playing and give it D-pad focus,
 * so the user continues browsing from where they were instead of from the top of the screen.
 */
@Composable
internal fun RestoreFocusEffect(
    restoreFocusId: String?,
    itemIds: List<String>,
    scrollToIndex: suspend (Int) -> Unit,
    requester: FocusRequester,
    onHandled: () -> Unit
) {
    LaunchedEffect(restoreFocusId) {
        if (restoreFocusId == null) return@LaunchedEffect
        val index = itemIds.indexOf(restoreFocusId)
        if (index >= 0) {
            runCatching { scrollToIndex(index) }
            requester.requestFocusSafely()
        }
        onHandled()
    }
}

/** requestFocus() throws until the target is attached; retry for a few frames. */
internal suspend fun FocusRequester.requestFocusSafely(attempts: Int = 10) {
    repeat(attempts) {
        delay(32L)
        if (runCatching { requestFocus() }.isSuccess) return
    }
}

/**
 * Settings > Languages. Lists the languages found in this provider's Movies and Series, with
 * how many titles each has; OK on one turns it on or off and saves straight away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguagesDialog(
    items: List<MediaItemUi>,
    selected: Set<String>,
    onChange: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val look = LocalLook.current
    var counts by remember { mutableStateOf<List<Pair<String, Int>>?>(null) }
    val firstRequester = remember { FocusRequester() }
    LaunchedEffect(items) {
        counts = withContext(Dispatchers.Default) {
            items.asSequence().mapNotNull { it.language }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.map { it.key to it.value }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(760.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(look.skin.card)
                .padding(28.dp)
        ) {
            Text("Languages", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Choose the languages you watch. Home shows only these; Movies, Series and Search show them first. " +
                    "Titles without a language always show. Choose none for every language.",
                color = TextMuted,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(18.dp))
            val list = counts
            when {
                list == null -> CircularProgressIndicator(color = look.accent)
                list.isEmpty() -> Text("Open Movies or Series first so their lists are downloaded.", color = Color.White, fontSize = 17.sp)
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEachIndexed { i, (language, count) ->
                        val on = language in selected
                        Box(if (i == 0) Modifier.focusRequester(firstRequester) else Modifier) {
                            FilterPill("${if (on) "✓  " else ""}$language   ${"%,d".format(count)}", on) {
                                onChange(if (on) selected - language else selected + language)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = look.accent, contentColor = look.onAccent)
                ) { Text("Done", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                if (selected.isNotEmpty()) {
                    TvOutlinedButton(onClick = { onChange(emptySet()) }) { Text("All languages", color = Color.White, fontSize = 18.sp) }
                }
            }
        }
    }
    LaunchedEffect(counts) { if (!counts.isNullOrEmpty()) firstRequester.requestFocusSafely() }
}
