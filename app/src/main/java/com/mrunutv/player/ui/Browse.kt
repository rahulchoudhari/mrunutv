package com.mrunutv.player.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mrunutv.player.data.ContentType
import com.mrunutv.player.data.MediaDetails
import com.mrunutv.player.data.MediaItemUi
import kotlinx.coroutines.delay
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Sort and filter
// ---------------------------------------------------------------------------------------------

enum class SortMode(val label: String) {
    DEFAULT("Provider order"), AZ("A to Z"), ADDED("Recently added"), RATING("Top rated"), YEAR("Newest")
}

enum class RatingFilter(val label: String, val min: Double) {
    ANY("Any", 0.0), SIX("6+", 6.0), SEVEN("7+", 7.0), EIGHT("8+", 8.0)
}

data class BrowseOptions(
    val sort: SortMode = SortMode.DEFAULT,
    val rating: RatingFilter = RatingFilter.ANY,
    /** A single release year, or null for all years. */
    val year: Int? = null,
    val genre: String? = null,
    /** Show only the languages chosen in Settings (titles with no language always show). */
    val myLanguages: Boolean = true
) {
    val isFiltered: Boolean get() = rating != RatingFilter.ANY || year != null || genre != null
}

fun applyBrowseOptions(items: List<MediaItemUi>, options: BrowseOptions): List<MediaItemUi> {
    var out = items
    if (options.rating != RatingFilter.ANY) out = out.filter { (it.rating ?: 0.0) >= options.rating.min }
    val year = options.year
    if (year != null) out = out.filter { it.year == year }
    val genre = options.genre
    if (genre != null) out = out.filter { it.genre?.contains(genre, ignoreCase = true) == true }
    return when (options.sort) {
        SortMode.DEFAULT -> out
        SortMode.AZ -> out.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        SortMode.ADDED -> out.sortedByDescending { it.addedEpochSeconds }
        SortMode.RATING -> out.sortedByDescending { it.rating ?: -1.0 }
        SortMode.YEAR -> out.sortedByDescending { it.year ?: -1 }
    }
}

private val GENRE_SPLIT = Regex("[,/&|]")

/** The most common genres in a list, for the Genre filter. Empty when the provider sends none. */
fun topGenres(items: List<MediaItemUi>, limit: Int = 12): List<String> =
    items.asSequence()
        .mapNotNull { it.genre }
        .flatMap { g -> g.split(GENRE_SPLIT).asSequence() }
        .map { it.trim() }
        .filter { it.length in 2..24 }
        .groupingBy { it.lowercase(Locale.ROOT) }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(limit)
        .map { e -> e.key.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }

private fun <T : Enum<T>> next(value: T, all: List<T>): T = all[(all.indexOf(value) + 1) % all.size]

@Composable
internal fun BrowseFilterBar(
    options: BrowseOptions,
    onChange: (BrowseOptions) -> Unit,
    genres: List<String>,
    showMovieFilters: Boolean,
    resultCount: Int,
    modifier: Modifier = Modifier,
    /** Shown on Movies and Series once languages are chosen in Settings. */
    showLanguageChip: Boolean = false
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showLanguageChip) {
            CycleChip(Icons.Default.Translate, "Languages", if (options.myLanguages) "Mine" else "All", options.myLanguages) {
                onChange(options.copy(myLanguages = !options.myLanguages))
            }
        }
        CycleChip(Icons.Default.Sort, "Sort", options.sort.label, options.sort != SortMode.DEFAULT) {
            onChange(options.copy(sort = next(options.sort, SortMode.entries)))
        }
        if (showMovieFilters) {
            CycleChip(Icons.Default.Star, "Rating", options.rating.label, options.rating != RatingFilter.ANY) {
                onChange(options.copy(rating = next(options.rating, RatingFilter.entries)))
            }
            YearDropdown(options.year) { onChange(options.copy(year = it)) }
        }
        if (genres.isNotEmpty()) {
            CycleChip(Icons.Default.TheaterComedy, "Genre", options.genre ?: "Any", options.genre != null) {
                val all = listOf<String?>(null) + genres
                val idx = all.indexOf(options.genre)
                onChange(options.copy(genre = all[(idx + 1) % all.size]))
            }
        }
        if (options.isFiltered) {
            CycleChip(Icons.Default.FilterAltOff, "", "Clear filters", false) {
                onChange(options.copy(rating = RatingFilter.ANY, year = null, genre = null))
            }
        }
        Text("$resultCount titles", color = TextMuted, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** A chip that moves to the next option each time OK is pressed: quick to use with a remote. */
@Composable
private fun CycleChip(
    icon: ImageVector,
    label: String,
    value: String,
    active: Boolean,
    dropdown: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val bg = when {
        focused -> FocusFill
        active -> look.accent.copy(alpha = 0.22f)
        else -> SurfaceCard
    }
    val fg = if (focused) FocusText else Color.White
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(BorderStroke(if (focused) 2.dp else 1.dp, if (focused) look.accent else look.skin.border), RoundedCornerShape(18.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (focused) FocusText else if (active) look.accent else TextMuted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            if (label.isBlank()) value else "$label: $value",
            color = fg,
            fontSize = 15.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        if (dropdown) {
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        }
    }
}

/** Year picker as a dropdown: All, this year and the three before it (e.g. 2026 to 2023). */
@Composable
private fun YearDropdown(selected: Int?, onSelect: (Int?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val choices = remember(currentYear) { listOf<Int?>(null) + (0..3).map { currentYear - it } }
    Box {
        CycleChip(
            icon = Icons.Default.CalendarMonth,
            label = "Year",
            value = selected?.toString() ?: "All",
            active = selected != null,
            dropdown = true
        ) { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(look.skin.card)
        ) {
            choices.forEach { year ->
                val isSelected = year == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            year?.toString() ?: "All years",
                            color = if (isSelected) look.accent else Color.White,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        if (isSelected) Icon(Icons.Default.Check, contentDescription = null, tint = look.accent)
                    },
                    onClick = {
                        expanded = false
                        onSelect(year)
                    }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Poster grid with a hero banner
// ---------------------------------------------------------------------------------------------

@Composable
internal fun PosterBrowser(
    items: List<MediaItemUi>,
    favoriteIds: Set<String>,
    newItemIds: Set<String>,
    restoreFocusId: String?,
    onRestoreFocusHandled: () -> Unit,
    onOpen: (MediaItemUi) -> Unit,
    modifier: Modifier = Modifier
) {
    var heroItem by remember(items) { mutableStateOf(items.firstOrNull()) }
    val gridState = rememberLazyGridState()
    val restoreRequester = remember { FocusRequester() }

    Column(modifier) {
        // One line about the focused title instead of the tall banner, so two full rows of
        // posters (12 or more) fit on a 1080p TV (v22.3).
        FocusStrip(heroItem)
        Spacer(Modifier.height(6.dp))
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing matches these filters.", color = TextMuted)
            }
        } else {
            RestoreFocusEffect(
                restoreFocusId = restoreFocusId,
                itemIds = items.map { it.id },
                scrollToIndex = { gridState.scrollToItem(it) },
                requester = restoreRequester,
                onHandled = onRestoreFocusHandled
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 84.dp),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    PosterCard(
                        item = item,
                        isFavorite = item.id in favoriteIds,
                        isNew = item.id in newItemIds,
                        onFocused = { heroItem = item },
                        onClick = { onOpen(item) },
                        modifier = if (item.id == restoreFocusId) Modifier.focusRequester(restoreRequester) else Modifier
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusStrip(item: MediaItemUi?) {
    Row(
        modifier = Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item != null) {
            Text(
                item.title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                MetaLine(item.year?.toString(), item.rating, item.genre ?: item.category)
            }
        }
    }
}

/** Marks a title that arrived in a recent sync (kept for 3 days). */
@Composable
internal fun NewBadge(modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Text(
        "NEW",
        color = look.onAccent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(look.accent)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
internal fun MetaLine(year: String?, rating: Double?, extra: String?) {
    val parts = listOfNotNull(
        year?.takeIf { it.isNotBlank() },
        rating?.let { "★ " + String.format(Locale.US, "%.1f", it) },
        extra?.takeIf { it.isNotBlank() }
    )
    if (parts.isNotEmpty()) {
        Text(parts.joinToString("   •   "), color = TextMuted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun PosterCard(
    item: MediaItemUi,
    isFavorite: Boolean,
    isNew: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "posterScale")
    Column(
        modifier = modifier
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .border(
                    BorderStroke(if (focused) 3.dp else 1.dp, if (focused) look.accent else look.skin.border),
                    RoundedCornerShape(10.dp)
                )
        ) {
            ThumbnailImage(
                url = item.logoUrl,
                contentDescription = item.title,
                type = item.type,
                modifier = Modifier.matchParentSize(),
                decodeWidth = 200,
                decodeHeight = 300,
                // Channel logos are not posters: show them whole instead of cropped.
                contentScale = if (item.type == ContentType.LIVE) ContentScale.Fit else ContentScale.Crop
            )
            val rating = item.rating
            if (rating != null) {
                Text(
                    "★ " + String.format(Locale.US, "%.1f", rating),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (isFavorite) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = "Favorite",
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp)
                )
            }
            if (isNew) NewBadge(Modifier.align(Alignment.BottomStart).padding(6.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            item.title,
            color = if (focused) Color.White else Color(0xFFDDE3F5),
            fontSize = 14.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Detail pages
// ---------------------------------------------------------------------------------------------

@Composable
internal fun MovieDetailScreen(
    item: MediaItemUi,
    details: MediaDetails?,
    loading: Boolean,
    isFavorite: Boolean,
    resumePositionMs: Long,
    resumeDurationMs: Long,
    onPlay: (fromStart: Boolean) -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    similar: List<MediaItemUi> = emptyList(),
    favoriteIds: Set<String> = emptySet(),
    newItemIds: Set<String> = emptySet(),
    onOpenSimilar: (MediaItemUi) -> Unit = {}
) {
    val look = LocalLook.current
    val playRequester = remember { FocusRequester() }
    val scroll = rememberScrollState()
    var similarFocused by remember(item.id) { mutableStateOf(false) }
    // The page has two stops: the details, and the row under them. The short wait lets this
    // scroll replace the smaller one Compose does to bring the focused card into view.
    LaunchedEffect(similarFocused, item.id) {
        delay(60L)
        scroll.animateScrollTo(if (similarFocused) scroll.maxValue else 0)
    }
    LaunchedEffect(item.id) { playRequester.requestFocusSafely() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(look.skin.card)
    ) {
        val pageHeight = maxHeight
        ThumbnailImage(
            url = details?.backdropUrl ?: details?.posterUrl ?: item.logoUrl,
            contentDescription = null,
            type = item.type,
            modifier = Modifier.matchParentSize().alpha(0.32f),
            decodeWidth = 960,
            decodeHeight = 540
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(listOf(look.skin.bgTop, look.skin.bgTop.copy(alpha = 0.85f), Color.Transparent))
            )
        )
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        // Leaves the row's heading showing at the bottom, as a hint that there is more below.
        val detailsHeight = if (similar.isEmpty()) pageHeight else pageHeight - 40.dp
        Row(Modifier.fillMaxWidth().heightIn(min = detailsHeight).padding(28.dp)) {
            ThumbnailImage(
                url = details?.posterUrl ?: item.logoUrl,
                contentDescription = item.title,
                type = item.type,
                modifier = Modifier.width(210.dp).aspectRatio(2f / 3f),
                decodeWidth = 420,
                decodeHeight = 630
            )
            Spacer(Modifier.width(30.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                val ratingValue = details?.rating?.toDoubleOrNull()?.takeIf { it > 0 } ?: item.rating
                MetaLine(
                    year = details?.releaseDate?.take(4) ?: item.year?.toString(),
                    rating = ratingValue,
                    extra = listOfNotNull(details?.duration, details?.genre ?: item.genre).joinToString("   •   ").ifBlank { item.category }
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (resumePositionMs > 0L) {
                        DetailButton(Icons.Default.PlayArrow, "Resume from ${formatPosition(resumePositionMs)}", primary = true, modifier = Modifier.focusRequester(playRequester)) { onPlay(false) }
                        DetailButton(Icons.Default.Replay, "Play from start") { onPlay(true) }
                    } else {
                        DetailButton(Icons.Default.PlayArrow, "Play", primary = true, modifier = Modifier.focusRequester(playRequester)) { onPlay(false) }
                    }
                    DetailButton(
                        if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        if (isFavorite) "In favorites" else "Add to favorites",
                        onClick = onToggleFavorite
                    )
                    DetailButton(Icons.Default.ArrowBack, "Back", onClick = onBack)
                }
                if (resumePositionMs > 0L && resumeDurationMs > 0L) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (resumePositionMs.toFloat() / resumeDurationMs).coerceIn(0f, 1f) },
                        color = look.accent,
                        trackColor = Color(0x33FFFFFF),
                        modifier = Modifier.width(320.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                    )
                }
                Spacer(Modifier.height(20.dp))
                when {
                    loading -> Text("Loading details…", color = TextMuted, fontSize = 16.sp)
                    details?.plot != null -> Text(details.plot, color = Color(0xFFDDE3F5), fontSize = 16.sp, lineHeight = 23.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    else -> Text("No description from the provider.", color = TextMuted, fontSize = 16.sp)
                }
                Spacer(Modifier.height(14.dp))
                details?.director?.let { CreditLine("Director", it) }
                details?.cast?.let { CreditLine("Cast", it) }
            }
        }
        if (similar.isNotEmpty()) {
            SimilarRow(
                items = similar,
                favoriteIds = favoriteIds,
                newItemIds = newItemIds,
                onOpen = onOpenSimilar,
                modifier = Modifier
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 14.dp)
                    .onFocusChanged { similarFocused = it.hasFocus }
            )
        }
        }
    }
}

/** The top of the series page: artwork, facts and plot above the season pills. */
@Composable
internal fun SeriesInfoHeader(
    series: MediaItemUi,
    details: MediaDetails?,
    isFavorite: Boolean,
    episodeCount: Int,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    // Shorter, without the plot, to leave room for a row of posters below.
    compact: Boolean = false
) {
    val look = LocalLook.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (compact) 144.dp else 224.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(look.skin.card)
    ) {
        ThumbnailImage(
            url = details?.backdropUrl ?: series.logoUrl,
            contentDescription = null,
            type = series.type,
            modifier = Modifier.matchParentSize().alpha(0.3f),
            decodeWidth = 960,
            decodeHeight = 540
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(listOf(look.skin.bgTop, look.skin.bgTop.copy(alpha = 0.8f), Color.Transparent))
            )
        )
        Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ThumbnailImage(
                url = details?.posterUrl ?: series.logoUrl,
                contentDescription = series.title,
                type = series.type,
                modifier = Modifier.fillMaxHeight().aspectRatio(2f / 3f),
                decodeWidth = 300,
                decodeHeight = 450
            )
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(series.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                MetaLine(
                    year = details?.releaseDate?.take(4) ?: series.year?.toString(),
                    rating = details?.rating?.toDoubleOrNull()?.takeIf { it > 0 } ?: series.rating,
                    extra = listOfNotNull(
                        details?.genre ?: series.genre,
                        if (episodeCount > 0) "$episodeCount episodes" else null
                    ).joinToString("   •   ")
                )
                if (!compact) details?.plot?.let {
                    Spacer(Modifier.height(6.dp))
                    // Two lines, so the buttons below always fit in the header with the larger text.
                    Text(it, color = Color(0xFFDDE3F5), fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DetailButton(Icons.Default.ArrowBack, "Back", onClick = onBack)
                    DetailButton(
                        if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        if (isFavorite) "In favorites" else "Add to favorites",
                        onClick = onToggleFavorite
                    )
                }
            }
        }
    }
}

@Composable
private fun CreditLine(label: String, value: String) {
    Text(
        "$label:  $value",
        color = TextMuted,
        fontSize = 15.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun DetailButton(
    icon: ImageVector,
    label: String,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "buttonScale")
    // Focus is white (see TvButtons.kt), so it never looks like the highlight-colored Play button.
    val bg = when {
        focused -> FocusFill
        primary -> look.accent
        else -> Color(0x33FFFFFF)
    }
    val fg = when {
        focused -> FocusText
        primary -> look.onAccent
        else -> Color.White
    }
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun formatPosition(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

// ---------------------------------------------------------------------------------------------
// Appearance
// ---------------------------------------------------------------------------------------------

@Composable
internal fun AppearanceDialog(
    skinId: String,
    accentId: String,
    largeText: Boolean,
    onChange: (skinId: String, accentId: String, largeText: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val look = LocalLook.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = look.skin.card,
        title = { Text("Appearance", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Skin", color = TextMuted, fontSize = 15.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Looks.skins.forEach { skin ->
                        SkinSwatch(skin, selected = skin.id == skinId) { onChange(skin.id, accentId, largeText) }
                    }
                }
                Text("Highlight color", color = TextMuted, fontSize = 15.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Looks.accents.forEach { accent ->
                        AccentSwatch(accent, look.skin.defaultAccent, selected = accent.id == accentId) {
                            onChange(skinId, accent.id, largeText)
                        }
                    }
                }
                Text("Text size", color = TextMuted, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPill("Normal", !largeText) { onChange(skinId, accentId, false) }
                    FilterPill("Large", largeText) { onChange(skinId, accentId, true) }
                }
            }
        },
        confirmButton = {
            TvTextButton(onClick = onDismiss) { Text("Done", color = look.accent) }
        }
    )
}

@Composable
private fun SkinSwatch(skin: Skin, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .size(width = 96.dp, height = 58.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(skin.bgTop, skin.bgBottom)))
                .border(
                    BorderStroke(
                        if (focused || selected) 3.dp else 1.dp,
                        when {
                            focused -> Color.White
                            selected -> look.accent
                            else -> skin.border
                        }
                    ),
                    RoundedCornerShape(10.dp)
                )
                .padding(8.dp)
        ) {
            Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(4.dp)).background(skin.card))
            Box(Modifier.align(Alignment.BottomStart).size(12.dp).clip(CircleShape).background(skin.defaultAccent))
        }
        Spacer(Modifier.height(4.dp))
        Text(skin.name, color = if (selected) look.accent else Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun AccentSwatch(accent: AccentChoice, skinDefault: Color, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val color = accent.color ?: skinDefault
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(color)
                .border(BorderStroke(if (focused || selected) 3.dp else 0.dp, if (focused) Color.White else Color(0xFF061022)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color(0xFF061022), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(accent.name, color = Color.White, fontSize = 14.sp, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Search matching
// ---------------------------------------------------------------------------------------------

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val NOT_LETTER_OR_DIGIT = Regex("[^a-z0-9]")
private val WHITESPACE = Regex("\\s+")

/** "Café H.B.O. – 4K" becomes "cafehbo4k", so dots, spaces, accents and case don't matter. */
internal fun normalizeForSearch(text: String): String {
    val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    return NOT_LETTER_OR_DIGIT.replace(COMBINING_MARKS.replace(decomposed, ""), "")
}

/**
 * Every typed word must appear in the title, in any order ("thrones game" finds
 * "Game of Thrones"). Titles that start with the query come first.
 */
internal fun searchCatalog(
    items: List<MediaItemUi>,
    normalizedTitles: List<String>,
    query: String,
    type: ContentType?,
    limit: Int = 150
): List<MediaItemUi> {
    val tokens = query.split(WHITESPACE).map { normalizeForSearch(it) }.filter { it.isNotEmpty() }
    if (tokens.isEmpty() || normalizedTitles.size != items.size) return emptyList()
    val joined = tokens.joinToString("")
    val first = ArrayList<MediaItemUi>()
    val rest = ArrayList<MediaItemUi>()
    for (i in items.indices) {
        val item = items[i]
        if (type != null && item.type != type) continue
        if (item.streamUrl.isBlank() && item.type != ContentType.SERIES) continue
        val title = normalizedTitles[i]
        if (tokens.all { token -> title.contains(token) }) {
            if (title.startsWith(joined)) first.add(item) else if (rest.size < limit) rest.add(item)
            if (first.size >= limit) break
        }
    }
    return (first + rest).take(limit)
}
