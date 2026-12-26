package com.mrunutv.player.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrunutv.player.R
import com.mrunutv.player.data.ContentType
import com.mrunutv.player.data.MediaItemUi
import com.mrunutv.player.data.ResumeEntry
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pages reached from the side menu without leaving the home screen. */
enum class HomePage { HOME, FAVOURITES, CONTINUE, SETTINGS }

private val BrandYellow = Color(0xFFFFC531)

/**
 * The home screen (v23.1): a side menu with the brand art and logo, a rotating banner, then
 * Continue Watching split into Movies and Series, then the newest movies and series. Live TV,
 * Movies and Series open their own full-screen browse pages from the menu; Back returns here.
 */
@Composable
internal fun HomeShell(
    page: HomePage,
    onPageChange: (HomePage) -> Unit,
    newCounts: Map<ContentType, Int>,
    loadingSection: ContentType?,
    featured: List<MediaItemUi>,
    recentMovies: List<MediaItemUi>,
    recentSeries: List<MediaItemUi>,
    continueWatching: List<ResumeEntry>,
    favorites: List<MediaItemUi>,
    favoriteIds: Set<String>,
    newItemIds: Set<String>,
    accountLines: List<String>,
    syncNotice: String?,
    restoreFocusId: String?,
    onRestoreFocusHandled: () -> Unit,
    lastSection: ContentType?,
    onOpenSection: (ContentType) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenLanguages: () -> Unit,
    languagesSummary: String,
    onOpenSource: () -> Unit,
    onSyncAll: () -> Unit,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenItem: (MediaItemUi, List<MediaItemUi>) -> Unit
) {
    val homeNavRequester = remember { FocusRequester() }
    // Coming back from Live TV, Movies or Series puts focus on that menu entry.
    val sectionRequesters = remember { ContentType.entries.associateWith { FocusRequester() } }
    // Focus moves into the page only when the home screen is shown fresh, not when the user is
    // moving through the menu.
    var openedFromMenu by remember { mutableStateOf(false) }
    val changePage: (HomePage) -> Unit = {
        openedFromMenu = true
        onPageChange(it)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().weight(1f)) {
            SideMenu(
                page = page,
                homeRequester = homeNavRequester,
                sectionRequesters = sectionRequesters,
                newCounts = newCounts,
                loadingSection = loadingSection,
                onPageChange = changePage,
                onOpenSection = onOpenSection,
                onOpenSearch = onOpenSearch
            )
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                StatusBar(syncNotice)
                Spacer(Modifier.height(8.dp))
                when (page) {
                    HomePage.HOME -> HomeContent(
                        featured = featured,
                        continueWatching = continueWatching,
                        recentMovies = recentMovies,
                        recentSeries = recentSeries,
                        favoriteIds = favoriteIds,
                        newItemIds = newItemIds,
                        autoFocus = !openedFromMenu,
                        restoreFocusId = restoreFocusId,
                        onRestoreFocusHandled = onRestoreFocusHandled,
                        lastSection = lastSection,
                        homeNavRequester = homeNavRequester,
                        sectionRequesters = sectionRequesters,
                        onOpenSection = onOpenSection,
                        onViewAllContinue = { changePage(HomePage.CONTINUE) },
                        onResume = onResume,
                        onRemoveResume = onRemoveResume,
                        onOpenItem = onOpenItem
                    )
                    HomePage.FAVOURITES -> FavouritesPage(
                        favorites = favorites,
                        favoriteIds = favoriteIds,
                        newItemIds = newItemIds,
                        restoreFocusId = restoreFocusId,
                        onRestoreFocusHandled = onRestoreFocusHandled,
                        onOpenItem = onOpenItem
                    )
                    HomePage.CONTINUE -> ContinuePage(continueWatching, onResume, onRemoveResume)
                    HomePage.SETTINGS -> SettingsPage(
                        accountLines = accountLines,
                        onOpenAppearance = onOpenAppearance,
                        onOpenLanguages = onOpenLanguages,
                        languagesSummary = languagesSummary,
                        onOpenSource = onOpenSource,
                        onSyncAll = onSyncAll,
                        onCheckUpdates = onCheckUpdates,
                        onOpenSupport = onOpenSupport
                    )
                }
            }
        }
        Footer()
    }

    // Pages without a list to return to don't use the "return focus" marker; drop it.
    LaunchedEffect(restoreFocusId, page) {
        if (restoreFocusId != null && (page == HomePage.CONTINUE || page == HomePage.SETTINGS)) onRestoreFocusHandled()
    }

    // First time the home screen shows (app start), put focus on Home in the menu.
    LaunchedEffect(Unit) {
        if (page != HomePage.HOME && restoreFocusId == null) homeNavRequester.requestFocusSafely()
    }
}

// ---------------------------------------------------------------------------------------------
// Side menu
// ---------------------------------------------------------------------------------------------

@Composable
private fun SideMenu(
    page: HomePage,
    homeRequester: FocusRequester,
    sectionRequesters: Map<ContentType, FocusRequester>,
    newCounts: Map<ContentType, Int>,
    loadingSection: ContentType?,
    onPageChange: (HomePage) -> Unit,
    onOpenSection: (ContentType) -> Unit,
    onOpenSearch: () -> Unit
) {
    val look = LocalLook.current
    @Composable
    fun SectionItem(icon: ImageVector, label: String, type: ContentType) = MenuItem(
        icon = icon,
        label = label,
        selected = false,
        modifier = Modifier.focusRequester(sectionRequesters.getValue(type)),
        loading = loadingSection == type,
        newCount = newCounts[type] ?: 0
    ) { onOpenSection(type) }
    Column(
        Modifier
            .width(236.dp)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.mrunutv_brand_art),
                contentDescription = "MrunuTV",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .border(BorderStroke(3.dp, look.accent), CircleShape)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Row {
                    Text("Mrunu", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic)
                    Text("TV", color = BrandYellow, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic)
                }
                Text("WATCH • ENJOY • REPEAT", color = Color(0xFFD9D3F0), fontSize = 8.sp, letterSpacing = 1.2.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.height(18.dp))
        MenuItem(Icons.Default.Home, "Home", page == HomePage.HOME, Modifier.focusRequester(homeRequester)) { onPageChange(HomePage.HOME) }
        SectionItem(Icons.Default.Tv, "Live TV", ContentType.LIVE)
        SectionItem(Icons.Default.Movie, "Movies", ContentType.MOVIE)
        SectionItem(Icons.Default.Theaters, "Series", ContentType.SERIES)
        MenuItem(Icons.Default.FavoriteBorder, "Favourites", page == HomePage.FAVOURITES) { onPageChange(HomePage.FAVOURITES) }
        MenuItem(Icons.Default.History, "Continue Watching", page == HomePage.CONTINUE) { onPageChange(HomePage.CONTINUE) }
        MenuItem(Icons.Default.Search, "Search", false) { onOpenSearch() }
        MenuItem(Icons.Default.Settings, "Settings", page == HomePage.SETTINGS) { onPageChange(HomePage.SETTINGS) }
    }
}

@Composable
private fun MenuItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    newCount: Int = 0,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val shape = RoundedCornerShape(14.dp)
    val bg: Brush = when {
        selected -> Brush.horizontalGradient(listOf(look.accent.copy(alpha = 0.55f), look.accent.copy(alpha = 0.25f)))
        focused -> Brush.horizontalGradient(listOf(Color(0x33FFFFFF), Color(0x14FFFFFF)))
        else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }
    Row(
        modifier = modifier
            .padding(vertical = 2.dp)
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(bg)
            .border(
                BorderStroke(
                    if (focused || selected) 2.dp else 0.dp,
                    when {
                        focused -> Color.White
                        selected -> look.accent
                        else -> Color.Transparent
                    }
                ),
                shape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // Shown on Live TV, Movies and Series: a spinner while that list updates, else how many are new.
        when {
            loading -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            newCount > 0 -> Text(
                if (newCount > 99) "99+" else newCount.toString(),
                color = look.onAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(look.accent)
                    .padding(horizontal = 7.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun StatusBar(syncNotice: String?) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(20_000L)
        }
    }
    val time = remember(now) { SimpleDateFormat("h:mm a", Locale.US).format(now) }
    val date = remember(now) { SimpleDateFormat("MMM d, yyyy", Locale.US).format(now) }
    Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            syncNotice.orEmpty(),
            color = LocalLook.current.accent,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.Default.Wifi, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(time, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(1.dp).height(18.dp).background(Color(0x66FFFFFF)))
        Spacer(Modifier.width(12.dp))
        Text(date, color = Color.White, fontSize = 16.sp)
    }
}

@Composable
private fun Footer() {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = look.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("MrunuTV", color = look.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(1.dp).height(14.dp).background(Color(0x66FFFFFF)))
        Spacer(Modifier.width(10.dp))
        Text("Premium IPTV Experience", color = Color(0xFFD9D3F0), fontSize = 15.sp)
    }
}

// ---------------------------------------------------------------------------------------------
// Home page
// ---------------------------------------------------------------------------------------------

@Composable
private fun HomeContent(
    featured: List<MediaItemUi>,
    continueWatching: List<ResumeEntry>,
    recentMovies: List<MediaItemUi>,
    recentSeries: List<MediaItemUi>,
    favoriteIds: Set<String>,
    newItemIds: Set<String>,
    autoFocus: Boolean,
    restoreFocusId: String?,
    onRestoreFocusHandled: () -> Unit,
    lastSection: ContentType?,
    homeNavRequester: FocusRequester,
    sectionRequesters: Map<ContentType, FocusRequester>,
    onOpenSection: (ContentType) -> Unit,
    onViewAllContinue: () -> Unit,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit,
    onOpenItem: (MediaItemUi, List<MediaItemUi>) -> Unit
) {
    val resumeRequester = remember { FocusRequester() }
    // Hold OK (or Menu) on a card asks to remove it; focus then moves to the first card left
    // in that row, or to Home in the menu when the row is gone.
    var removing by remember { mutableStateOf<ResumeEntry?>(null) }
    var refocusRow by remember { mutableStateOf<ContentType?>(null) }
    val firstMovieRequester = remember { FocusRequester() }
    val firstSeriesRequester = remember { FocusRequester() }
    val movieRowState = rememberLazyListState()
    val seriesRowState = rememberLazyListState()
    val resumeMovies = remember(continueWatching) { continueWatching.filter { it.type == ContentType.MOVIE }.take(12) }
    val resumeSeries = remember(continueWatching) { continueWatching.filter { it.type == ContentType.SERIES }.take(12) }

    // Where focus lands when the home screen appears: the title you just stopped watching,
    // the menu entry of the section you came back from, or Home in the menu.
    LaunchedEffect(Unit) {
        if (autoFocus) {
            val movieIndex = resumeMovies.indexOfFirst { it.itemId == restoreFocusId }
            val seriesIndex = resumeSeries.indexOfFirst { it.itemId == restoreFocusId }
            when {
                movieIndex >= 0 -> {
                    runCatching { movieRowState.scrollToItem(movieIndex) }
                    resumeRequester.requestFocusSafely()
                }
                seriesIndex >= 0 -> {
                    runCatching { seriesRowState.scrollToItem(seriesIndex) }
                    resumeRequester.requestFocusSafely()
                }
                lastSection != null -> sectionRequesters.getValue(lastSection).requestFocusSafely()
                else -> homeNavRequester.requestFocusSafely()
            }
        }
        if (restoreFocusId != null) onRestoreFocusHandled()
    }

    // Keyed on the row only: the list changing after a removal must not cancel this step.
    val latestMovies by rememberUpdatedState(resumeMovies)
    val latestSeries by rememberUpdatedState(resumeSeries)
    LaunchedEffect(refocusRow) {
        val row = refocusRow ?: return@LaunchedEffect
        // Wait for the confirmation box to close: a request made while it still holds the
        // window's focus is dropped, and the remote would then have nothing selected.
        delay(DIALOG_CLOSE_MS)
        when {
            row == ContentType.MOVIE && latestMovies.isNotEmpty() -> firstMovieRequester.requestFocusSafely()
            row == ContentType.SERIES && latestSeries.isNotEmpty() -> firstSeriesRequester.requestFocusSafely()
            else -> homeNavRequester.requestFocusSafely()
        }
        refocusRow = null
    }
    removing?.let { entry ->
        RemoveResumeDialog(
            entry = entry,
            onRemove = {
                removing = null
                refocusRow = entry.type
                onRemoveResume(entry)
            },
            onCancel = { removing = null }
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroCarousel(featured = featured, onOpenFeatured = { onOpenItem(it, featured) }, onOpenMovies = { onOpenSection(ContentType.MOVIE) })

        if (continueWatching.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            RowTitle("Continue Watching")
            Text("Start a movie or an episode and it will wait for you here.", color = TextMuted, fontSize = 16.sp)
        }
        if (resumeMovies.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            RowTitle("Continue Watching  •  Movies", hint = "Hold OK to remove")
            ResumeRow(resumeMovies, movieRowState, restoreFocusId, resumeRequester, firstMovieRequester, onResume, { removing = it }, onViewAllContinue)
        }
        if (resumeSeries.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            RowTitle("Continue Watching  •  Series", hint = if (resumeMovies.isEmpty()) "Hold OK to remove" else null)
            ResumeRow(resumeSeries, seriesRowState, restoreFocusId, resumeRequester, firstSeriesRequester, onResume, { removing = it }, onViewAllContinue)
        }
        if (recentMovies.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            RowTitle("Recently Added  •  Movies")
            PosterRow(recentMovies, favoriteIds, newItemIds, "All Movies", { onOpenSection(ContentType.MOVIE) }) { onOpenItem(it, recentMovies) }
        }
        if (recentSeries.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            RowTitle("Recently Added  •  Series")
            PosterRow(recentSeries, favoriteIds, newItemIds, "All Series", { onOpenSection(ContentType.SERIES) }) { onOpenItem(it, recentSeries) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * A row heading. "View all" is the last card of the row rather than a button here, so Down
 * from the row above always lands on a title.
 */
@Composable
private fun RowTitle(text: String, hint: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(32.dp)) {
        Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(LocalLook.current.accent))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (hint != null) {
            Spacer(Modifier.width(14.dp))
            Text(hint, color = TextMuted, fontSize = 16.sp)
        }
    }
    Spacer(Modifier.height(4.dp))
}

/** The last card of a home row: opens the full list. */
@Composable
private fun ViewAllCard(label: String, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "viewAllScale")
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (focused) look.accent.copy(alpha = 0.35f) else Color(0x1AFFFFFF))
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x33FFFFFF)), shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ResumeRow(
    entries: List<ResumeEntry>,
    state: androidx.compose.foundation.lazy.LazyListState,
    restoreFocusId: String?,
    restoreRequester: FocusRequester,
    firstRequester: FocusRequester,
    onResume: (ResumeEntry) -> Unit,
    onLongPress: (ResumeEntry) -> Unit,
    onViewAll: () -> Unit
) {
    // Padding leaves room for the focused card to grow without being clipped.
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(6.dp)) {
        itemsIndexed(entries, key = { _, e -> "cw_${e.itemId}" }) { index, entry ->
            ResumeCard(
                entry = entry,
                onLongPress = { onLongPress(entry) },
                modifier = Modifier
                    .width(220.dp)
                    .then(if (index == 0) Modifier.focusRequester(firstRequester) else Modifier)
                    .then(if (entry.itemId == restoreFocusId) Modifier.focusRequester(restoreRequester) else Modifier)
            ) { onResume(entry) }
        }
        item(key = "cw_all") {
            ViewAllCard("View All", Modifier.width(140.dp).aspectRatio(140f / 123.75f), onViewAll)
        }
    }
}

@Composable
private fun PosterRow(
    items: List<MediaItemUi>,
    favoriteIds: Set<String>,
    newItemIds: Set<String>,
    viewAllLabel: String,
    onViewAll: () -> Unit,
    onOpen: (MediaItemUi) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(6.dp)) {
        itemsIndexed(items, key = { _, it -> "ra_${it.id}" }) { _, item ->
            PosterCard(
                item = item,
                isFavorite = item.id in favoriteIds,
                isNew = item.id in newItemIds,
                onFocused = {},
                onClick = { onOpen(item) },
                modifier = Modifier.width(112.dp)
            )
        }
        item(key = "ra_all") {
            ViewAllCard(viewAllLabel, Modifier.width(112.dp).aspectRatio(2f / 3f), onViewAll)
        }
    }
}

/** Slide 0 is the MrunuTV brand slide; the next slides are the newest movies. */
@Composable
private fun HeroCarousel(
    featured: List<MediaItemUi>,
    onOpenFeatured: (MediaItemUi) -> Unit,
    onOpenMovies: () -> Unit
) {
    val look = LocalLook.current
    val slides = 1 + featured.size
    var slide by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(slides, slide, focused) {
        if (!focused && slides > 1) {
            delay(8_000L)
            slide = (slide + 1) % slides
        }
    }

    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(shape)
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color.White else look.accent.copy(alpha = 0.5f)), shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown || slides <= 1) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionRight -> { slide = (slide + 1) % slides; true }
                    Key.DirectionLeft -> {
                        if (slide == 0) false else { slide -= 1; true }
                    }
                    else -> false
                }
            }
            .clickable {
                if (slide == 0) onOpenMovies() else featured.getOrNull(slide - 1)?.let(onOpenFeatured)
            }
    ) {
        val current = if (slide < slides) slide else 0
        if (current == 0) BrandSlide() else featured.getOrNull(current - 1)?.let { FeaturedSlide(it) }
        if (slides > 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(slides) { i ->
                    Box(
                        Modifier
                            .height(8.dp)
                            .width(if (i == slide) 26.dp else 8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (i == slide) look.accent else Color(0x99FFFFFF))
                    )
                }
            }
        }
    }
}

/** The brand art is a round badge, so it is shown whole, never cropped. */
@Composable
private fun BrandSlide() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.horizontalGradient(listOf(Color(0xFF14082F), Color(0xFF2C1266), Color(0xFF1B0B3F))))
    ) {
        Image(
            painter = painterResource(id = R.drawable.mrunutv_brand_art),
            contentDescription = "MrunuTV",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp, top = 8.dp, bottom = 8.dp)
                .fillMaxHeight()
                .aspectRatio(1f)
                .clip(CircleShape)
        )
        Column(Modifier.align(Alignment.CenterStart).padding(start = 34.dp, bottom = 8.dp)) {
            Text("Relax…", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
            Text("It's TV Time!", color = BrandYellow, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.width(150.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(BrandYellow))
        }
    }
}

@Composable
private fun FeaturedSlide(item: MediaItemUi) {
    val look = LocalLook.current
    Box(Modifier.fillMaxSize().background(look.skin.card)) {
        ThumbnailImage(
            url = item.logoUrl,
            contentDescription = null,
            type = item.type,
            modifier = Modifier.matchParentSize().alpha(0.35f),
            decodeWidth = 640,
            decodeHeight = 360
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(listOf(Color(0xFF14082F), Color(0xCC14082F), Color.Transparent))
            )
        )
        Row(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NEW ON MRUNUTV", color = BrandYellow, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(6.dp))
                Text(item.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                MetaLine(item.year?.toString(), item.rating, item.genre ?: item.category)
                Spacer(Modifier.height(10.dp))
                Text("Press OK for details", color = look.accent, fontSize = 15.sp)
            }
            Spacer(Modifier.width(20.dp))
            ThumbnailImage(
                url = item.logoUrl,
                contentDescription = item.title,
                type = item.type,
                modifier = Modifier.fillMaxHeight().aspectRatio(2f / 3f),
                decodeWidth = 300,
                decodeHeight = 450
            )
        }
    }
}

@Composable
private fun CategoryTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    colors: List<Color>,
    loading: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "tileScale")
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(76.dp)
            .clip(shape)
            .background(Brush.linearGradient(colors))
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x40FFFFFF)), shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
        } else {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(subtitle, color = Color(0xE6FFFFFF), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ResumeCard(
    entry: ResumeEntry,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "resumeScale")
    val shape = RoundedCornerShape(12.dp)
    val progress = if (entry.durationMs > 0L) (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .aspectRatio(16f / 9f)
            .clip(shape)
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0x33FFFFFF)), shape)
            .onFocusChanged { focused = it.isFocused }
            .onRemoteLongPress(onClick = onClick, onLongPress = onLongPress)
            .focusable()
            .clickable(onClick = onClick)
    ) {
        ThumbnailImage(
            url = entry.logoUrl,
            contentDescription = entry.title,
            type = entry.type,
            modifier = Modifier.matchParentSize(),
            decodeWidth = 400,
            decodeHeight = 225
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xF2080414))
            )
        )
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp)) {
            // Episodes show the series name with the episode under it.
            val isEpisode = entry.type == ContentType.SERIES && !entry.seriesTitle.isNullOrBlank()
            Text(
                if (isEpisode) entry.seriesTitle.orEmpty() else entry.title,
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (isEpisode) {
                // Many providers already put "S1E1" in the episode title; don't say it twice.
                val number = if (entry.season != null && entry.episodeNum != null && !episodeTag.containsMatchIn(entry.title)) {
                    "S${entry.season} E${entry.episodeNum}  •  "
                } else ""
                Text(number + entry.title, color = Color(0xFFD9D3F0), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            // A finished episode hands over to the next one, saved at the start: "Up next".
            if (entry.type == ContentType.SERIES && entry.positionMs <= 0L) {
                Text("Up next", color = look.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = look.accent,
                    trackColor = Color(0x44FFFFFF),
                    modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text("${(progress * 100).toInt()}%", color = Color.White, fontSize = 14.sp)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Other pages from the menu
// ---------------------------------------------------------------------------------------------

@Composable
private fun PageTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
        Box(Modifier.width(4.dp).height(24.dp).clip(RoundedCornerShape(2.dp)).background(LocalLook.current.accent))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FavouritesPage(
    favorites: List<MediaItemUi>,
    favoriteIds: Set<String>,
    newItemIds: Set<String>,
    restoreFocusId: String?,
    onRestoreFocusHandled: () -> Unit,
    onOpenItem: (MediaItemUi, List<MediaItemUi>) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        PageTitle("Favourites")
        if (favorites.isEmpty()) {
            Text(
                "Press Add to favorites on a movie or series page, or the star on a channel, and it will show up here.",
                color = TextMuted,
                fontSize = 17.sp
            )
        } else {
            PosterBrowser(
                items = favorites,
                favoriteIds = favoriteIds,
                newItemIds = newItemIds,
                restoreFocusId = restoreFocusId,
                onRestoreFocusHandled = onRestoreFocusHandled,
                onOpen = { item -> onOpenItem(item, favorites) },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ContinuePage(
    entries: List<ResumeEntry>,
    onResume: (ResumeEntry) -> Unit,
    onRemoveResume: (ResumeEntry) -> Unit
) {
    var removing by remember { mutableStateOf<ResumeEntry?>(null) }
    var refocus by remember { mutableStateOf(false) }
    val firstRequester = remember { FocusRequester() }
    val latestEntries by rememberUpdatedState(entries)
    LaunchedEffect(refocus) {
        if (!refocus) return@LaunchedEffect
        delay(DIALOG_CLOSE_MS)
        if (latestEntries.isNotEmpty()) firstRequester.requestFocusSafely()
        refocus = false
    }
    removing?.let { entry ->
        RemoveResumeDialog(
            entry = entry,
            onRemove = {
                removing = null
                refocus = true
                onRemoveResume(entry)
            },
            onCancel = { removing = null }
        )
    }
    Column(Modifier.fillMaxSize()) {
        PageTitle("Continue Watching")
        if (entries.isNotEmpty()) {
            Text("Hold OK on a title to remove it.", color = TextMuted, fontSize = 17.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        if (entries.isEmpty()) {
            Text("Nothing in progress yet.", color = TextMuted, fontSize = 17.sp)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 200.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(entries.size, key = { "cwp_${entries[it].itemId}" }) { i ->
                    ResumeCard(
                        entry = entries[i],
                        onLongPress = { removing = entries[i] },
                        modifier = if (i == 0) Modifier.focusRequester(firstRequester) else Modifier
                    ) { onResume(entries[i]) }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(
    accountLines: List<String>,
    onOpenAppearance: () -> Unit,
    onOpenLanguages: () -> Unit,
    languagesSummary: String,
    onOpenSource: () -> Unit,
    onSyncAll: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenSupport: () -> Unit
) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle("Settings")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CategoryTile(
                title = "Appearance", subtitle = "Skins and colors", icon = Icons.Default.Palette,
                colors = listOf(Color(0xFF3B2BC9), Color(0xFF6A4BF2)), loading = false, modifier = Modifier.weight(1f),
                onClick = onOpenAppearance
            )
            CategoryTile(
                title = "Languages", subtitle = languagesSummary, icon = Icons.Default.Translate,
                colors = listOf(Color(0xFF1E6FD9), Color(0xFF3FA2F7)), loading = false, modifier = Modifier.weight(1f),
                onClick = onOpenLanguages
            )
            CategoryTile(
                title = "Source", subtitle = "Xtream account", icon = Icons.Default.Dns,
                colors = listOf(Color(0xFF0B7C80), Color(0xFF17A9A3)), loading = false, modifier = Modifier.weight(1f),
                onClick = onOpenSource
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CategoryTile(
                title = "Sync all", subtitle = "Refresh all lists", icon = Icons.Default.Sync,
                colors = listOf(Color(0xFFC8670C), Color(0xFFEE9A22)), loading = false, modifier = Modifier.weight(1f),
                onClick = onSyncAll
            )
            CategoryTile(
                title = "Updates", subtitle = if (version.isNotBlank()) "Version $version" else "Check now",
                icon = Icons.Default.SystemUpdate,
                colors = listOf(Color(0xFF8E2A9E), Color(0xFFD03A8C)), loading = false, modifier = Modifier.weight(1f),
                onClick = onCheckUpdates
            )
            CategoryTile(
                title = "Support", subtitle = "Buy me a coffee", icon = Icons.Default.Coffee,
                colors = listOf(Color(0xFF8A5A2B), Color(0xFFC78A4A)), loading = false, modifier = Modifier.weight(1f),
                onClick = onOpenSupport
            )
        }
        Spacer(Modifier.height(22.dp))
        Text("Account", color = TextMuted, fontSize = 15.sp)
        Spacer(Modifier.height(6.dp))
        accountLines.forEach { Text(it, color = Color.White, fontSize = 17.sp, modifier = Modifier.padding(bottom = 4.dp)) }
        Spacer(Modifier.height(16.dp))
        if (version.isNotBlank()) Text("MrunuTV $version", color = TextMuted, fontSize = 15.sp)
    }
}

private const val DIALOG_CLOSE_MS = 300L

private val episodeTag = Regex("""S\d+\s*E\d+""", RegexOption.IGNORE_CASE)

/** Asks before taking a title off Continue Watching. Focus starts on Remove. */
@Composable
private fun RemoveResumeDialog(entry: ResumeEntry, onRemove: () -> Unit, onCancel: () -> Unit) {
    val look = LocalLook.current
    val removeRequester = remember { FocusRequester() }
    val name = if (entry.type == ContentType.SERIES && !entry.seriesTitle.isNullOrBlank()) entry.seriesTitle else entry.title
    androidx.compose.ui.window.Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .width(480.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(look.skin.card)
                .padding(26.dp)
        ) {
            Text("Remove from Continue Watching?", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(name, color = Color.White, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(
                if (entry.type == ContentType.SERIES) "The series leaves the row. Its episodes stay in Series."
                else "Its saved place is forgotten. The movie stays in Movies.",
                color = TextMuted,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvButton(
                    onClick = onRemove,
                    colors = ButtonDefaults.buttonColors(containerColor = look.accent, contentColor = look.onAccent),
                    modifier = Modifier.focusRequester(removeRequester)
                ) { Text("Remove", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                TvOutlinedButton(onClick = onCancel) { Text("Cancel", color = Color.White, fontSize = 18.sp) }
            }
        }
    }
    LaunchedEffect(Unit) { removeRequester.requestFocusSafely() }
}

/**
 * OK on the remote opens the card; holding OK (or pressing Menu) calls [onLongPress]. Handled
 * here because a held OK only sends repeated key-downs, which the click handling ignores.
 */
private fun Modifier.onRemoteLongPress(onClick: () -> Unit, onLongPress: () -> Unit): Modifier = composed {
    var longFired by remember { mutableStateOf(false) }
    onPreviewKeyEvent { ev ->
        when (ev.key) {
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                when (ev.type) {
                    KeyEventType.KeyDown -> {
                        if (ev.nativeKeyEvent.repeatCount == 0) {
                            longFired = false
                        } else if (!longFired) {
                            longFired = true
                            onLongPress()
                        }
                    }
                    KeyEventType.KeyUp -> if (!longFired) onClick()
                }
                true
            }
            Key.Menu -> {
                if (ev.type == KeyEventType.KeyUp) onLongPress()
                true
            }
            else -> false
        }
    }
}
