package com.mrunutv.player.ui

import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mrunutv.player.data.ContentType
import com.mrunutv.player.data.HttpClientProvider
import com.mrunutv.player.data.MediaItemUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** One choice in the audio or subtitle picker. A null group means "Off". */
private data class TrackChoice(val label: String, val group: Tracks.Group?, val index: Int, val selected: Boolean)

private const val MAX_RECONNECTS = 3
private const val NEXT_EPISODE_SECONDS = 10

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    playlist: List<MediaItemUi>,
    initialIndex: Int,
    getResumePositionMs: (String) -> Long,
    onSaveResumePosition: (MediaItemUi, Long, Long) -> Unit,
    onActiveItemChanged: (MediaItemUi) -> Unit,
    onExitPlayer: () -> Unit,
    userAgent: String = "MrunuTv/15.0",
    initialResizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    onResizeModeChange: (Int) -> Unit = {},
    // What to suggest after a movie or a series' last episode; empty shows the controls instead.
    findSuggestions: suspend (MediaItemUi) -> List<MediaItemUi> = { emptyList() },
    favoriteIds: Set<String> = emptySet(),
    newItemIds: Set<String> = emptySet(),
    onPlaySuggestion: (MediaItemUi) -> Unit = {},
    onOpenSuggestion: (MediaItemUi) -> Unit = {}
) {
    val context = LocalContext.current
    val accent = LocalLook.current.accent
    val lifecycleOwner = LocalLifecycleOwner.current
    val playable = remember(playlist) { playlist.filter { it.streamUrl.isNotBlank() } }

    if (playable.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No playable stream URL", color = Color.White, fontSize = 18.sp)
                TvButton(onClick = onExitPlayer) { Text("Back") }
            }
        }
        return
    }

    var currentIndex by remember(playable, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, playable.size - 1))
    }
    val currentItem = playable.getOrNull(currentIndex)

    var isPlaying by remember { mutableStateOf(true) }
    var showOverlay by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isBuffering by remember { mutableStateOf(true) }
    var stallSeconds by remember { mutableIntStateOf(0) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    // Not keyed on currentIndex: the player listener is created once and must keep reading the
    // same state objects. (Keyed state made fallback stop working after changing channel.)
    // They are reset for each item in the LaunchedEffect that starts playback.
    var usedFallback by remember { mutableStateOf(false) }
    var fallbackAttempted by remember { mutableStateOf(false) }
    var reconnectAttempt by remember { mutableIntStateOf(0) }
    // Background handling: what to do when the app comes back to the front.
    var resumeOnReturn by remember { mutableStateOf(false) }
    var stoppedInBackground by remember { mutableStateOf(false) }
    // Track pickers, picture size, next episode (v22.2)
    var tracksVersion by remember { mutableIntStateOf(0) }
    var trackPickerType by remember { mutableStateOf<Int?>(null) }
    var resizeMode by remember { mutableIntStateOf(initialResizeMode) }
    var nextUpSeconds by remember { mutableStateOf<Int?>(null) }
    // "What to watch next": the title that ended, then the picks once they are found.
    var endedItem by remember { mutableStateOf<MediaItemUi?>(null) }
    var suggestions by remember { mutableStateOf<List<MediaItemUi>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val nextUpFocusRequester = remember { FocusRequester() }
    var statusBadge by remember { mutableStateOf<String?>(null) }
    var playerReleased by remember { mutableStateOf(false) }
    // Bumped on every remote key press so the overlay doesn't hide while the user is navigating.
    var lastInteraction by remember { mutableIntStateOf(0) }
    // True while the user is seeking/zapping with Left/Right, so repeated presses keep seeking even
    // though the overlay is showing. OK, Up or Down switches Left/Right back to button navigation.
    var seekKeysActive by remember { mutableStateOf(true) }

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }

    val exoPlayer = remember(context) {
        val dataSourceFactory = OkHttpDataSource.Factory(HttpClientProvider.shared)
            .setUserAgent(userAgent)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_200, 3_500)
            .build()

        ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
    }

    fun safeCurrentPos(): Long = try {
        if (!playerReleased) exoPlayer.currentPosition.coerceAtLeast(0L) else 0L
    } catch (_: Exception) { 0L }

    fun safeDuration(): Long = try {
        if (!playerReleased) {
            val d = exoPlayer.duration
            if (d != C.TIME_UNSET && d > 0L) d else 0L
        } else 0L
    } catch (_: Exception) { 0L }

    fun saveCurrentProgress() {
        val active = playable.getOrNull(currentIndex) ?: return
        if (active.type != ContentType.LIVE && !playerReleased) {
            runCatching {
                onSaveResumePosition(active, safeCurrentPos(), safeDuration())
            }
        }
    }

    fun playItemUrl(url: String, isLive: Boolean, startPosMs: Long = 0L) {
        if (playerReleased) return
        playbackError = null
        isBuffering = true
        stallSeconds = 0
        runCatching {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            val mediaItem = MediaItem.fromUri(Uri.parse(url))
            if (!isLive && startPosMs > 0L) {
                exoPlayer.setMediaItem(mediaItem, startPosMs)
            } else {
                exoPlayer.setMediaItem(mediaItem)
            }
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }.onFailure { err ->
            isBuffering = false
            playbackError = err.message ?: "Failed to initialize stream"
        }
    }

    fun stepItem(delta: Int) {
        if (playable.size <= 1) return
        saveCurrentProgress()
        currentIndex = (currentIndex + delta + playable.size) % playable.size
        showOverlay = true
    }

    fun seekBy(deltaMs: Long) {
        if (playerReleased) return
        val active = playable.getOrNull(currentIndex)
        if (active?.type == ContentType.LIVE) {
            stepItem(if (deltaMs >= 0) 1 else -1)
            return
        }
        val dur = safeDuration()
        val target = (safeCurrentPos() + deltaMs).coerceAtLeast(0L)
        val clamped = if (dur > 0L) target.coerceAtMost(dur) else target
        runCatching {
            exoPlayer.seekTo(clamped)
            positionMs = clamped
            statusBadge = if (deltaMs >= 0) "+10s" else "-10s"
            showOverlay = true
        }
    }

    fun togglePlayPause() {
        if (playerReleased) return
        runCatching {
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
                isPlaying = false
                saveCurrentProgress()
                statusBadge = "Paused"
            } else {
                exoPlayer.play()
                isPlaying = true
                statusBadge = null
            }
            showOverlay = true
        }
    }

    // Leaving the app stops the stream so it doesn't hold the account's only connection
    // (pausing kept the connection open). Coming back prepares it again: movies and episodes
    // continue from the same spot, live TV jumps to the live edge. Playback resumes only if it
    // was playing when the app was left.
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (playerReleased) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    resumeOnReturn = runCatching { exoPlayer.playWhenReady }.getOrDefault(false)
                    saveCurrentProgress()
                    runCatching { exoPlayer.pause() }
                }
                Lifecycle.Event.ON_STOP -> {
                    saveCurrentProgress()
                    runCatching { exoPlayer.stop() }
                    stoppedInBackground = true
                }
                Lifecycle.Event.ON_START -> {
                    if (stoppedInBackground && playbackError == null) {
                        runCatching {
                            if (playable.getOrNull(currentIndex)?.type == ContentType.LIVE) exoPlayer.seekToDefaultPosition()
                            exoPlayer.prepare()
                        }
                    }
                    stoppedInBackground = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (resumeOnReturn && playbackError == null) {
                        runCatching { exoPlayer.play() }
                    }
                    resumeOnReturn = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(playable, currentIndex) {
        delay(120L)
        val item = playable.getOrNull(currentIndex) ?: return@LaunchedEffect
        runCatching { onActiveItemChanged(item) }
        usedFallback = false
        fallbackAttempted = false
        reconnectAttempt = 0
        nextUpSeconds = null
        endedItem = null
        suggestions = emptyList()
        statusBadge = null
        val resumeMs = if (item.type != ContentType.LIVE) getResumePositionMs(item.id) else 0L
        playItemUrl(item.streamUrl, item.type == ContentType.LIVE, resumeMs)
        showOverlay = true
    }

    LaunchedEffect(showOverlay) {
        if (!showOverlay) seekKeysActive = false
        delay(60L)
        if (suggestions.isNotEmpty()) return@LaunchedEffect // that screen places its own focus
        if (showOverlay) {
            runCatching { playPauseFocusRequester.requestFocus() }
        } else {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    DisposableEffect(exoPlayer, playable) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    stallSeconds = 0
                    if (reconnectAttempt > 0) {
                        reconnectAttempt = 0
                        statusBadge = "Reconnected"
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState != Player.STATE_BUFFERING) stallSeconds = 0
                if (playbackState == Player.STATE_ENDED) {
                    val ended = playable.getOrNull(currentIndex)
                    if (ended?.type == ContentType.SERIES && currentIndex < playable.size - 1) {
                        nextUpSeconds = NEXT_EPISODE_SECONDS
                    } else if (ended != null && ended.type != ContentType.LIVE) {
                        saveCurrentProgress()
                        endedItem = ended
                    } else {
                        showOverlay = true
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                tracksVersion++
            }

            override fun onPlayerError(error: PlaybackException) {
                // Live HLS falls "behind the live window" after a stall; the standard recovery is
                // to jump back to the live edge rather than show an error.
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    runCatching {
                        exoPlayer.seekToDefaultPosition()
                        exoPlayer.prepare()
                    }
                    return
                }
                val item = playable.getOrNull(currentIndex)
                // Network drops: retry the same stream after 1, 2 and 4 seconds before switching
                // format or showing an error. Movies and episodes continue from where they were.
                val networkError = error.errorCode in 2000..2999 ||
                    error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT
                if (item != null && networkError && reconnectAttempt < MAX_RECONNECTS) {
                    reconnectAttempt += 1
                    val attempt = reconnectAttempt
                    statusBadge = "Reconnecting ($attempt/$MAX_RECONNECTS)"
                    isBuffering = true
                    showOverlay = true
                    val resumeAt = if (item.type == ContentType.LIVE) 0L else safeCurrentPos()
                    val url = if (usedFallback) item.fallbackUrl ?: item.streamUrl else item.streamUrl
                    scope.launch {
                        delay(1_000L shl (attempt - 1))
                        if (!playerReleased && playable.getOrNull(currentIndex)?.id == item.id) {
                            playItemUrl(url, item.type == ContentType.LIVE, resumeAt)
                        }
                    }
                    return
                }
                val fallback = item?.fallbackUrl
                if (!fallbackAttempted && !fallback.isNullOrBlank() && fallback != item.streamUrl) {
                    fallbackAttempted = true
                    usedFallback = true
                    statusBadge = "Switched to ALT stream"
                    playItemUrl(fallback, item.type == ContentType.LIVE, 0L)
                } else {
                    isBuffering = false
                    playbackError = friendlyPlaybackError(error)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            saveCurrentProgress()
            playerReleased = true
            runCatching { exoPlayer.removeListener(listener) }
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.release() }
        }
    }

    LaunchedEffect(playerReleased) {
        var ticks = 0
        while (!playerReleased) {
            positionMs = safeCurrentPos()
            durationMs = safeDuration()
            // Save the resume point every 30 seconds while playing, so it survives a crash,
            // a power cut or the TV being switched off.
            ticks++
            if (ticks % 30 == 0 && isPlaying) saveCurrentProgress()
            if (isBuffering && playbackError == null) {
                stallSeconds += 1
            } else {
                stallSeconds = 0
            }
            delay(1_000L)
        }
    }

    LaunchedEffect(endedItem) {
        val ended = endedItem ?: return@LaunchedEffect
        val found = findSuggestions(ended)
        if (found.isEmpty()) {
            endedItem = null
            showOverlay = true
        } else {
            trackPickerType = null
            suggestions = found
            showOverlay = false
        }
    }

    // Next-episode countdown: plays the next episode when it reaches zero.
    LaunchedEffect(nextUpSeconds) {
        val left = nextUpSeconds ?: return@LaunchedEffect
        if (left == NEXT_EPISODE_SECONDS) {
            delay(60L)
            runCatching { nextUpFocusRequester.requestFocus() }
        }
        if (left <= 0) {
            nextUpSeconds = null
            stepItem(1)
        } else {
            delay(1_000L)
            if (nextUpSeconds == left) nextUpSeconds = left - 1
        }
    }

    // Back first closes the picker, the next-episode card or the controls, then leaves the player.
    BackHandler(enabled = suggestions.isNotEmpty() || trackPickerType != null || nextUpSeconds != null || showOverlay) {
        when {
            suggestions.isNotEmpty() -> onExitPlayer()
            trackPickerType != null -> trackPickerType = null
            nextUpSeconds != null -> nextUpSeconds = null
            else -> showOverlay = false
        }
    }

    fun trackChoices(type: Int): List<TrackChoice> {
        if (playerReleased) return emptyList()
        val groups = runCatching { exoPlayer.currentTracks.groups }.getOrDefault(emptyList())
        val out = mutableListOf<TrackChoice>()
        for (group in groups) {
            if (group.type != type) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                out += TrackChoice(trackLabel(group.getTrackFormat(i), type, out.size + 1), group, i, group.isTrackSelected(i))
            }
        }
        return out
    }

    fun selectTrack(type: Int, choice: TrackChoice) {
        if (playerReleased) return
        runCatching {
            val group = choice.group
            exoPlayer.trackSelectionParameters = if (group == null) {
                exoPlayer.trackSelectionParameters.buildUpon().setTrackTypeDisabled(type, true).build()
            } else {
                exoPlayer.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(type, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, choice.index))
                    .build()
            }
        }
        trackPickerType = null
    }

    val audioChoices = remember(tracksVersion) { trackChoices(C.TRACK_TYPE_AUDIO) }
    val textChoices = remember(tracksVersion) { trackChoices(C.TRACK_TYPE_TEXT) }

    LaunchedEffect(showOverlay, isPlaying, currentIndex, lastInteraction) {
        if (showOverlay && isPlaying) {
            delay(6_000L)
            showOverlay = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusProperties { canFocus = suggestions.isEmpty() }
            .focusable()
            .onPreviewKeyEvent { composeKeyEvent ->
                val ev = composeKeyEvent.nativeKeyEvent
                if (ev.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                lastInteraction++
                // While the next-episode card is up, arrows and OK work its buttons.
                if (nextUpSeconds != null && ev.keyCode in DPAD_AND_OK) return@onPreviewKeyEvent false
                when (ev.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_PLAY,
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        togglePlayPause()
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT,
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        stepItem(1)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        stepItem(-1)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekBy(10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekBy(-10_000L)
                        true
                    }
                    // Left/Right seek or zap when the controls are hidden (or the user is already
                    // seeking). When the controls were opened with OK/Up/Down, Left/Right move focus
                    // between the buttons; before this, Previous/Rewind/Forward/Next could not be
                    // reached with the remote at all.
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (showOverlay && !seekKeysActive) return@onPreviewKeyEvent false
                        seekKeysActive = true
                        if (currentItem?.type == ContentType.LIVE) stepItem(-1) else seekBy(-10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (showOverlay && !seekKeysActive) return@onPreviewKeyEvent false
                        seekKeysActive = true
                        if (currentItem?.type == ContentType.LIVE) stepItem(1) else seekBy(10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        seekKeysActive = false
                        if (!showOverlay) {
                            showOverlay = true
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        seekKeysActive = false
                        if (!showOverlay) {
                            showOverlay = true
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_MENU,
                    KeyEvent.KEYCODE_INFO -> {
                        showOverlay = !showOverlay
                        true
                    }
                    else -> false
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showOverlay = !showOverlay
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                }
            },
            update = { view ->
                view.resizeMode = resizeMode
                // Let the screensaver start if nobody picks a suggestion.
                view.keepScreenOn = suggestions.isEmpty()
            },
            onRelease = { view ->
                runCatching { view.player = null }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(color = accent, strokeWidth = 3.dp, modifier = Modifier.size(54.dp))
                Text(
                    if (stallSeconds >= 8) "Buffering (${stallSeconds}s) — try ALT stream" else "Buffering...",
                    color = Color.White,
                    fontSize = 15.sp
                )
                if (stallSeconds >= 8 && !currentItem?.fallbackUrl.isNullOrBlank()) {
                    TvButton(
                        onClick = {
                            usedFallback = true
                            fallbackAttempted = true
                            statusBadge = "Manual ALT switch"
                            playItemUrl(currentItem!!.fallbackUrl!!, currentItem.type == ContentType.LIVE, 0L)
                        }
                    ) {
                        Text("Switch to ALT Format")
                    }
                }
            }
        }

        if (playbackError != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE610152B))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Stream Unavailable", color = Color(0xFFFF8A80), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(playbackError!!, color = Color(0xFFD5DBEF), fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(onClick = {
                        currentItem?.let {
                            usedFallback = false
                            fallbackAttempted = false
                            playItemUrl(it.streamUrl, it.type == ContentType.LIVE, 0L)
                        }
                    }) { Text("Retry") }
                    if (!currentItem?.fallbackUrl.isNullOrBlank()) {
                        TvOutlinedButton(onClick = {
                            currentItem?.fallbackUrl?.let {
                                usedFallback = true
                                fallbackAttempted = true
                                playItemUrl(it, currentItem.type == ContentType.LIVE, 0L)
                            }
                        }) { Text("Try Alt Format", color = Color.White) }
                    }
                    TvOutlinedButton(onClick = onExitPlayer) { Text("Back", color = Color.White) }
                }
            }
        }

        if (showOverlay) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color(0xDD070B18), Color.Transparent)))
                    .padding(horizontal = 28.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onExitPlayer) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = currentItem?.title ?: "Playing",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = listOfNotNull(
                            currentItem?.category,
                            if (usedFallback) "ALT" else null,
                            statusBadge
                        ).joinToString("  •  ")
                        if (subtitle.isNotBlank()) {
                            Text(subtitle, color = Color(0xFF9FB0DC), fontSize = 14.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (audioChoices.size > 1) {
                        TvOutlinedButton(onClick = { trackPickerType = C.TRACK_TYPE_AUDIO }) {
                            Text("Audio", color = Color.White, fontSize = 14.sp)
                        }
                    }
                    if (textChoices.isNotEmpty()) {
                        TvOutlinedButton(onClick = { trackPickerType = C.TRACK_TYPE_TEXT }) {
                            Text("Subtitles", color = Color.White, fontSize = 14.sp)
                        }
                    }
                    TvOutlinedButton(onClick = {
                        resizeMode = nextResizeMode(resizeMode)
                        onResizeModeChange(resizeMode)
                        statusBadge = "Picture: ${resizeModeLabel(resizeMode)}"
                    }) {
                        Text(resizeModeLabel(resizeMode), color = Color.White, fontSize = 14.sp)
                    }
                    if (!currentItem?.fallbackUrl.isNullOrBlank()) {
                        TvOutlinedButton(
                            onClick = {
                                val nextUrl = if (usedFallback) currentItem!!.streamUrl else currentItem!!.fallbackUrl!!
                                usedFallback = !usedFallback
                                fallbackAttempted = true
                                statusBadge = if (usedFallback) "ALT (.m3u8/.ts)" else "Primary"
                                playItemUrl(nextUrl, currentItem.type == ContentType.LIVE, 0L)
                            }
                        ) {
                            Text(if (usedFallback) "Primary" else "Alt Stream", color = Color.White, fontSize = 14.sp)
                        }
                    }
                    Surface(color = Color(0x33FFFFFF), shape = RoundedCornerShape(16.dp)) {
                        Text(
                            text = "${currentIndex + 1} / ${playable.size.coerceAtLeast(1)}",
                            color = Color.White,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE070B18))))
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val sliderMax = if (durationMs > 0L) durationMs.toFloat() else 1f
                val sliderVal = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs).toFloat() else 0f

                Slider(
                    value = sliderVal,
                    onValueChange = { value ->
                        if (durationMs > 0L) {
                            positionMs = value.toLong()
                            showOverlay = true
                        }
                    },
                    onValueChangeFinished = {
                        if (durationMs > 0L && !playerReleased) {
                            runCatching {
                                exoPlayer.seekTo(positionMs)
                                saveCurrentProgress()
                            }
                        }
                    },
                    valueRange = 0f..sliderMax,
                    enabled = durationMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatDuration(positionMs), color = Color(0xFFD0D5EE), fontSize = 15.sp)
                    Text(
                        if (durationMs > 0L) formatDuration(durationMs) else "LIVE STREAM",
                        color = if (durationMs > 0L) Color(0xFFD0D5EE) else accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TransportButton(Icons.Default.SkipPrevious, "Previous", 50) { stepItem(-1) }
                    TransportButton(Icons.Default.Replay10, "Rewind 10s", 50) { seekBy(-10_000L) }

                    var playFocused by remember { mutableStateOf(false) }
                    IconButton(
                        onClick = { togglePlayPause() },
                        modifier = Modifier
                            .size(64.dp)
                            .focusRequester(playPauseFocusRequester)
                            .onFocusChanged { playFocused = it.isFocused }
                            .background(if (playFocused) FocusFill else accent, CircleShape)
                            .border(if (playFocused) 3.dp else 0.dp, accent, CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFF071021),
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    TransportButton(Icons.Default.Forward10, "Forward 10s", 50) { seekBy(10_000L) }
                    TransportButton(Icons.Default.SkipNext, "Next", 50) { stepItem(1) }
                }
            }
        }

        val upNext = nextUpSeconds?.let { playable.getOrNull(currentIndex + 1) }
        if (nextUpSeconds != null && upNext != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(32.dp)
                    .width(360.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEE0B1022))
                    .padding(18.dp)
            ) {
                Text("Next episode in ${nextUpSeconds}s", color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(upNext.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvButton(
                        onClick = {
                            nextUpSeconds = null
                            stepItem(1)
                        },
                        modifier = Modifier.focusRequester(nextUpFocusRequester),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF061022))
                    ) { Text("Play now") }
                    TvOutlinedButton(onClick = {
                        nextUpSeconds = null
                        showOverlay = true
                    }) { Text("Cancel", color = Color.White) }
                }
            }
        }
    }

    // Over the player, not inside it: the player's own click area would take OK and Back.
    val ended = endedItem
    if (ended != null && suggestions.isNotEmpty()) {
        WatchNextScreen(
            finished = ended,
            suggestions = suggestions,
            favoriteIds = favoriteIds,
            newItemIds = newItemIds,
            onPlay = onPlaySuggestion,
            onDetails = onOpenSuggestion,
            onBack = onExitPlayer
        )
    }

    val pickerType = trackPickerType
    if (pickerType != null) {
        val choices = if (pickerType == C.TRACK_TYPE_TEXT) {
            listOf(TrackChoice("Off", null, -1, textChoices.none { it.selected })) + textChoices
        } else {
            audioChoices
        }
        AlertDialog(
            onDismissRequest = { trackPickerType = null },
            containerColor = Color(0xFF10162B),
            title = { Text(if (pickerType == C.TRACK_TYPE_TEXT) "Subtitles" else "Audio", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.forEach { choice ->
                        TvTextButton(onClick = { selectTrack(pickerType, choice) }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                (if (choice.selected) "●  " else "○  ") + choice.label,
                                color = if (choice.selected) accent else Color.White,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TvTextButton(onClick = { trackPickerType = null }) { Text("Close", color = Color.White) }
            }
        )
    }
}

/** Turns the provider's HTTP answer into a sentence a viewer can act on. */
@OptIn(UnstableApi::class)
private fun friendlyPlaybackError(error: PlaybackException): String {
    var cause: Throwable? = error.cause
    while (cause != null && cause !is HttpDataSource.InvalidResponseCodeException) cause = cause.cause
    val code = (cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
    return when {
        code == 401 || code == 403 || code == 458 ->
            "The provider refused this stream (HTTP $code). Your account may already be streaming on another device, or it may have expired."
        code == 404 || code == 410 ->
            "This channel or title isn't available from the provider right now (HTTP $code)."
        code != null && code >= 500 ->
            "The provider's server had a problem (HTTP $code). Try again in a minute."
        error.errorCode in 2000..2999 ->
            "Couldn't reach the stream. Check the Fire TV's internet connection, then press Retry."
        else -> error.localizedMessage ?: "Playback failed (${error.errorCodeName})"
    }
}

private val DPAD_AND_OK = setOf(
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_NUMPAD_ENTER
)

@OptIn(UnstableApi::class)
private fun nextResizeMode(mode: Int): Int = when (mode) {
    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
}

@OptIn(UnstableApi::class)
private fun resizeModeLabel(mode: Int): String = when (mode) {
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
    else -> "Fit"
}

/** "English", "Hindi 5.1", "English (forced)", or "Track 2" when the stream has no labels. */
private fun trackLabel(format: Format, type: Int, number: Int): String {
    val language = format.language
        ?.takeIf { it.isNotBlank() && it != "und" && it != C.LANGUAGE_UNDETERMINED }
        ?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
    val base = format.label?.takeIf { it.isNotBlank() } ?: language ?: "Track $number"
    val extra = when {
        type == C.TRACK_TYPE_AUDIO && format.channelCount >= 6 -> " 5.1"
        type == C.TRACK_TYPE_AUDIO && format.channelCount == 2 -> " stereo"
        type == C.TRACK_TYPE_TEXT && (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0 -> " (forced)"
        else -> ""
    }
    return base + extra
}

@Composable
private fun TransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    sizeDp: Int,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(sizeDp.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) FocusFill else Color(0x2EFFFFFF), CircleShape)
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (focused) FocusText else Color.White, modifier = Modifier.size(28.dp))
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}
