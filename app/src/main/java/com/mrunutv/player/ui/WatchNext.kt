package com.mrunutv.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrunutv.player.data.ContentType
import com.mrunutv.player.data.MediaItemUi

/**
 * Shown when a movie or the last episode of a series ends: one main pick and a row of similar
 * titles. Nothing starts by itself, so an empty room never holds the account's only stream.
 */
@Composable
internal fun WatchNextScreen(
    finished: MediaItemUi,
    suggestions: List<MediaItemUi>,
    favoriteIds: Set<String>,
    newItemIds: Set<String>,
    onPlay: (MediaItemUi) -> Unit,
    onDetails: (MediaItemUi) -> Unit,
    onBack: () -> Unit
) {
    val look = LocalLook.current
    val pick = suggestions.firstOrNull() ?: return
    val mainRequester = remember { FocusRequester() }
    LaunchedEffect(finished.id) { mainRequester.requestFocusSafely() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(look.skin.bgTop, look.skin.bgBottom)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 34.dp, vertical = 20.dp)
    ) {
        Text("What to watch next", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "You finished ${finished.seriesTitle ?: finished.title}",
            color = look.skin.muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ThumbnailImage(
                url = pick.logoUrl,
                contentDescription = pick.title,
                type = pick.type,
                modifier = Modifier.width(126.dp).aspectRatio(2f / 3f),
                decodeWidth = 300,
                decodeHeight = 450
            )
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                Text(pick.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                MetaLine(pick.year?.toString(), pick.rating, pick.genre ?: pick.category)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val main = Modifier.focusRequester(mainRequester)
                    if (pick.type == ContentType.MOVIE) {
                        TvButton(onClick = { onPlay(pick) }, modifier = main) { Text("Play") }
                        TvOutlinedButton(onClick = { onDetails(pick) }) { Text("Details") }
                    } else {
                        TvButton(onClick = { onDetails(pick) }, modifier = main) { Text("Open series") }
                    }
                    TvOutlinedButton(onClick = onBack) { Text("Back") }
                }
            }
        }
        if (suggestions.size > 1) {
            Spacer(Modifier.height(12.dp))
            SimilarRow(suggestions.drop(1), favoriteIds, newItemIds, onDetails)
        }
    }
}

/** A row of similar titles, with its heading unless [heading] is null. */
@Composable
internal fun SimilarRow(
    items: List<MediaItemUi>,
    favoriteIds: Set<String>,
    newItemIds: Set<String>,
    onOpen: (MediaItemUi) -> Unit,
    modifier: Modifier = Modifier,
    heading: String? = "More like this"
) {
    Column(modifier) {
        if (heading != null) {
            Text(heading, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(6.dp)) {
            itemsIndexed(items, key = { _, it -> "sim_${it.id}" }) { _, item ->
                PosterCard(
                    item = item,
                    isFavorite = item.id in favoriteIds,
                    isNew = item.id in newItemIds,
                    onFocused = {},
                    onClick = { onOpen(item) },
                    modifier = Modifier.width(100.dp)
                )
            }
        }
    }
}
