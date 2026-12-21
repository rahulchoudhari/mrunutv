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
 * The v22.4 home screen: a side menu with the brand art and logo, a rotating banner, the four
 * colored tiles and Continue Watching. Live TV, Movies and Series still open their own
 * full-screen browse pages; Back from there returns here.
 */
@Composable
internal fun HomeShell(
    page: HomePage,
    onPageChange: (HomePage) -> Unit,
    liveCount: Int,
    movieCount: Int,
    seriesCount: Int,
    newCounts: Map<ContentType, Int>,
    loadingSection: ContentType?,
    featured: List<MediaItemUi>,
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
    onOpenSource: () -> Unit,
    onSyncAll: () -> Unit,
    onResume: (ResumeEntry) -> Unit,
    onOpenItem: (MediaItemUi, List<MediaItemUi>) -> Unit
) {
    val homeNavRequester = remember { FocusRequester() }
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
                        liveCount = liveCount,
                        movieCount = movieCount,
                        seriesCount = seriesCount,
                        favoriteCount = favorites.size,
                        newCounts = newCounts,
                        loadingSection = loadingSection,
                        featured = featured,
                        continueWatching = continueWatching,
                        autoFocus = !openedFromMenu,
                        restoreFocusId = restoreFocusId,
                        onRestoreFocusHandled = onRestoreFocusHandled,
                        lastSection = lastSection,
                        homeNavRequester = homeNavRequester,
                        onOpenSection = onOpenSection,
                        onOpenFavourites = { changePage(HomePage.FAVOURITES) },
                        onViewAllContinue = { changePage(HomePage.CONTINUE) },
                        onResume = onResume,
                        onOpenFeatured = { onOpenItem(it, featured) }
                    )
                    HomePage.FAVOURITES -> FavouritesPage(
                        favorites = favorites,
                        favoriteIds = favoriteIds,
                        newItemIds = newItemIds,
                        restoreFocusId = restoreFocusId,
                        onRestoreFocusHandled = onRestoreFocusHandled,
                        onOpenItem = onOpenItem
                    )
                    HomePage.CONTINUE -> ContinuePage(continueWatching, onResume)
                    HomePage.SETTINGS -> SettingsPage(
                        accountLines = accountLines,
                        onOpenAppearance = onOpenAppearance,
                        onOpenSource = onOpenSource,
                        onSyncAll = onSyncAll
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
    onPageChange: (HomePage) -> Unit,
    onOpenSection: (ContentType) -> Unit,
    onOpenSearch: () -> Unit
) {
    val look = LocalLook.current
    Column(
        Modifier
            .width(214.dp)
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
        MenuItem(Icons.Default.Tv, "Live TV", false) { onOpenSection(ContentType.LIVE) }
        MenuItem(Icons.Default.Movie, "Movies", false) { onOpenSection(ContentType.MOVIE) }
        MenuItem(Icons.Default.Theaters, "Series", false) { onOpenSection(ContentType.SERIES) }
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
        Spacer(Modifier.width(18.dp))
        Text(
            label,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
            fontSize = 13.sp,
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
        Text("MrunuTV", color = look.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(1.dp).height(14.dp).background(Color(0x66FFFFFF)))
        Spacer(Modifier.width(10.dp))
        Text("Premium IPTV Experience", color = Color(0xFFD9D3F0), fontSize = 13.sp)
    }
}

// ---------------------------------------------------------------------------------------------
// Home page
// ---------------------------------------------------------------------------------------------

@Composable
private fun HomeContent(
    liveCount: Int,
    movieCount: Int,
    seriesCount: Int,
    favoriteCount: Int,
    newCounts: Map<ContentType, Int>,
    loadingSection: ContentType?,
    featured: List<MediaItemUi>,
    continueWatching: List<ResumeEntry>,
    autoFocus: Boolean,
    restoreFocusId: String?,
    onRestoreFocusHandled: () -> Unit,
    lastSection: ContentType?,
    homeNavRequester: FocusRequester,
    onOpenSection: (ContentType) -> Unit,
    onOpenFavourites: () -> Unit,
    onViewAllContinue: () -> Unit,
    onResume: (ResumeEntry) -> Unit,
    onOpenFeatured: (MediaItemUi) -> Unit
) {
    val tileRequesters = remember { ContentType.entries.associateWith { FocusRequester() } }
    val resumeRequester = remember { FocusRequester() }
    val rowState = rememberLazyListState()
    val shown = continueWatching.take(10)

    // Where focus lands when the home screen appears: the title you just stopped watching,
    // the tile of the section you came back from, or Home in the menu.
    LaunchedEffect(Unit) {
        if (autoFocus) {
            val resumeIndex = shown.indexOfFirst { it.itemId == restoreFocusId }
            when {
                resumeIndex >= 0 -> {
                    runCatching { rowState.scrollToItem(resumeIndex) }
                    resumeRequester.requestFocusSafely()
                }
                lastSection != null -> tileRequesters.getValue(lastSection).requestFocusSafely()
                else -> homeNavRequester.requestFocusSafely()
            }
        }
        if (restoreFocusId != null) onRestoreFocusHandled()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroCarousel(featured = featured, onOpenFeatured = onOpenFeatured, onOpenMovies = { onOpenSection(ContentType.MOVIE) })
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CategoryTile(
                title = "Live TV", subtitle = countLine("Live Channels", liveCount, newCounts[ContentType.LIVE] ?: 0),
                icon = Icons.Default.LiveTv, colors = listOf(Color(0xFF3B2BC9), Color(0xFF6A4BF2)),
                loading = loadingSection == ContentType.LIVE,
                modifier = Modifier.weight(1f).focusRequester(tileRequesters.getValue(ContentType.LIVE))
            ) { onOpenSection(ContentType.LIVE) }
            CategoryTile(
                title = "Movies", subtitle = countLine("Blockbusters & More", movieCount, newCounts[ContentType.MOVIE] ?: 0),
                icon = Icons.Default.Movie, colors = listOf(Color(0xFFC8670C), Color(0xFFEE9A22)),
                loading = loadingSection == ContentType.MOVIE,
                modifier = Modifier.weight(1f).focusRequester(tileRequesters.getValue(ContentType.MOVIE))
            ) { onOpenSection(ContentType.MOVIE) }
            CategoryTile(
                title = "Series", subtitle = countLine("Binge-Worthy Shows", seriesCount, newCounts[ContentType.SERIES] ?: 0),
                icon = Icons.Default.Theaters, colors = listOf(Color(0xFF0B7C80), Color(0xFF17A9A3)),
                loading = loadingSection == ContentType.SERIES,
                modifier = Modifier.weight(1f).focusRequester(tileRequesters.getValue(ContentType.SERIES))
            ) { onOpenSection(ContentType.SERIES) }
            CategoryTile(
                title = "Favourites", subtitle = if (favoriteCount > 0) "Your Picks  •  $favoriteCount" else "Your Picks",
                icon = Icons.Default.Star, colors = listOf(Color(0xFF8E2A9E), Color(0xFFD03A8C)),
                loading = false,
                modifier = Modifier.weight(1f)
            ) { onOpenFavourites() }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(LocalLook.current.accent))
            Spacer(Modifier.width(10.dp))
            Text("Continue Watching", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (continueWatching.isNotEmpty()) {
                TextButton(onClick = onViewAllContinue) {
                    Text("View All", color = LocalLook.current.accent, fontSize = 14.sp)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = LocalLook.current.accent, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) {
            Text("Start a movie or an episode and it will wait for you here.", color = TextMuted, fontSize = 14.sp)
        } else {
            LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                itemsIndexed(shown, key = { _, e -> "cw_${e.itemId}" }) { _, entry ->
                    ResumeCard(
                        entry = entry,
                        modifier = Modifier
                            .width(210.dp)
                            .then(if (entry.itemId == restoreFocusId) Modifier.focusRequester(resumeRequester) else Modifier)
                    ) { onResume(entry) }
                }
            }
        }
    }
}

private fun countLine(label: String, count: Int, newCount: Int): String = when {
    count <= 0 -> label
    newCount > 0 -> "$label  •  $newCount new"
    else -> "$label  •  ${"%,d".format(count)}"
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
            .height(196.dp)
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

@Composable
private fun BrandSlide() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.horizontalGradient(listOf(Color(0xFF14082F), Color(0xFF2C1266), Color(0xFF1B0B3F))))
    ) {
        Image(
            painter = painterResource(id = R.drawable.mrunutv_brand_art),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.56f)
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    0.0f to Color(0xFF14082F),
                    0.42f to Color(0xFF1F0C47),
                    0.55f to Color(0x661F0C47),
                    0.7f to Color.Transparent,
                    0.92f to Color.Transparent,
                    1.0f to Color(0x9914082F)
                )
            )
        )
        Column(Modifier.align(Alignment.CenterStart).padding(start = 30.dp, bottom = 10.dp)) {
            Text("Life is", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
            Text("Better with", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
            Text("MrunuTV", color = BrandYellow, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic)
            Box(Modifier.padding(start = 30.dp).width(150.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(BrandYellow))
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 26.dp), horizontalAlignment = Alignment.End) {
            Text("Relax…", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
            Text("It's TV Time!", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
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
                Text("NEW ON MRUNUTV", color = BrandYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(6.dp))
                Text(item.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                MetaLine(item.year?.toString(), item.rating, item.genre ?: item.category)
                Spacer(Modifier.height(10.dp))
                Text("Press OK for details", color = look.accent, fontSize = 13.sp)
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
            Text(subtitle, color = Color(0xE6FFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ResumeCard(entry: ResumeEntry, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (isEpisode) {
                Text(entry.title, color = Color(0xFFD9D3F0), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = look.accent,
                    trackColor = Color(0x44FFFFFF),
                    modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text("${(progress * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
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
                fontSize = 15.sp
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
private fun ContinuePage(entries: List<ResumeEntry>, onResume: (ResumeEntry) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageTitle("Continue Watching")
        if (entries.isEmpty()) {
            Text("Nothing in progress yet.", color = TextMuted, fontSize = 15.sp)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 200.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(entries.size, key = { "cwp_${entries[it].itemId}" }) { i ->
                    ResumeCard(entries[i]) { onResume(entries[i]) }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(
    accountLines: List<String>,
    onOpenAppearance: () -> Unit,
    onOpenSource: () -> Unit,
    onSyncAll: () -> Unit
) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageTitle("Settings")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CategoryTile(
                title = "Appearance", subtitle = "Skins, colors, text size", icon = Icons.Default.Palette,
                colors = listOf(Color(0xFF3B2BC9), Color(0xFF6A4BF2)), loading = false, modifier = Modifier.weight(1f),
                onClick = onOpenAppearance
            )
            CategoryTile(
                title = "Source", subtitle = "Xtream account", icon = Icons.Default.Dns,
                colors = listOf(Color(0xFF0B7C80), Color(0xFF17A9A3)), loading = false, modifier = Modifier.weight(1f),
                onClick = onOpenSource
            )
            CategoryTile(
                title = "Sync all", subtitle = "Live TV, Movies, Series", icon = Icons.Default.Sync,
                colors = listOf(Color(0xFFC8670C), Color(0xFFEE9A22)), loading = false, modifier = Modifier.weight(1f),
                onClick = onSyncAll
            )
        }
        Spacer(Modifier.height(22.dp))
        Text("Account", color = TextMuted, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        accountLines.forEach { Text(it, color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(bottom = 4.dp)) }
        Spacer(Modifier.height(16.dp))
        if (version.isNotBlank()) Text("MrunuTV $version", color = TextMuted, fontSize = 13.sp)
    }
}
