package com.singline.app

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val SPOTIFY_PACKAGES = setOf(
    "com.spotify.music",
    "com.spotify.lite"
)

private data class Palette(
    val bgTop: Color,
    val bgBottom: Color,
    val active: Color,
    val accent: Color
)

private val LyricPalettes = listOf(
    Palette(Color(0xFF1A1025), Color(0xFF0A0910), Color(0xFFFFD166), Color(0xFFFF6B8A)),
    Palette(Color(0xFF0B2228), Color(0xFF070D11), Color(0xFF6EE7B7), Color(0xFF38BDF8)),
    Palette(Color(0xFF28121B), Color(0xFF0E080D), Color(0xFFFF9F80), Color(0xFFF472B6)),
    Palette(Color(0xFF101C36), Color(0xFF070B14), Color(0xFFA5B4FC), Color(0xFF67E8F9)),
    Palette(Color(0xFF241B0D), Color(0xFF0E0B07), Color(0xFFFDE047), Color(0xFFFB923C)),
    Palette(Color(0xFF11261E), Color(0xFF070E0B), Color(0xFF86EFAC), Color(0xFFF9A8D4))
)

private data class TrackInfo(
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SinglineApp(onClose = { finish() })
            }
        }
    }
}

private fun hasNotificationAccess(context: Context): Boolean {
    return NotificationManagerCompat
        .getEnabledListenerPackages(context)
        .contains(context.packageName)
}

private fun findSpotifyController(context: Context): MediaController? {
    val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    val listenerComponent = ComponentName(context, SpotifyListenerService::class.java)
    val sessions = try {
        manager.getActiveSessions(listenerComponent)
    } catch (_: SecurityException) {
        return null
    }
    return sessions.firstOrNull { it.packageName in SPOTIFY_PACKAGES }
}

private fun computeCurrentPositionMs(state: PlaybackState?, durationMs: Long): Long {
    if (state == null) return 0L
    val raw = if (state.state == PlaybackState.STATE_PLAYING) {
        val elapsed = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
        val speed = if (state.playbackSpeed > 0f) state.playbackSpeed else 1f
        state.position + (elapsed * speed).toLong()
    } else {
        state.position
    }
    return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
}

private fun extractTrack(metadata: MediaMetadata?): TrackInfo? {
    if (metadata == null) return null
    val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
        ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        ?: return null
    val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
        ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        ?: ""
    val album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)
    val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)
    if (title.isBlank()) return null
    return TrackInfo(title = title, artist = artist, album = album, durationMs = duration)
}

@Composable
private fun SinglineApp(onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var permissionGranted by remember { mutableStateOf(hasNotificationAccess(context)) }
    var spotifyController by remember { mutableStateOf<MediaController?>(null) }
    var currentTrack by remember { mutableStateOf<TrackInfo?>(null) }
    var playbackState by remember { mutableStateOf<PlaybackState?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }

    var lyricsState by remember { mutableStateOf<LyricsResult?>(null) }
    var isLoadingLyrics by remember { mutableStateOf(false) }
    var retryCounter by remember { mutableIntStateOf(0) }

    var fontSizeSp by remember { mutableFloatStateOf(28f) }
    var timingOffsetMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }
    var controlsTouchTick by remember { mutableIntStateOf(0) }

    // Leave full screen on Back gesture / button
    BackHandler(enabled = isFullScreen) {
        isFullScreen = false
    }

    // Apply full screen immersive bars
    LaunchedEffect(isFullScreen) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSPARENT_BARS_BY_SWIPE
        if (isFullScreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Keep screen on while lyrics are showing
    val lyricsShowing = lyricsState is LyricsResult.Synced || lyricsState is LyricsResult.Plain
    DisposableEffect(lyricsShowing) {
        view.keepScreenOn = lyricsShowing
        onDispose {
            view.keepScreenOn = false
        }
    }

    // Re-check permission whenever returning from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = hasNotificationAccess(context)
                permissionGranted = granted
                if (granted) {
                    spotifyController = findSpotifyController(context)
                } else {
                    spotifyController = null
                    currentTrack = null
                    playbackState = null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Listen for active MediaSession changes
    DisposableEffect(permissionGranted) {
        if (!permissionGranted) return@DisposableEffect onDispose {}
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val listenerComponent = ComponentName(context, SpotifyListenerService::class.java)
        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            spotifyController = controllers?.firstOrNull { it.packageName in SPOTIFY_PACKAGES }
        }
        try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
            spotifyController = findSpotifyController(context)
        } catch (_: SecurityException) {
            permissionGranted = false
        }
        onDispose {
            try {
                manager.removeOnActiveSessionsChangedListener(sessionsListener)
            } catch (_: Exception) {
            }
        }
    }

    // Listen for metadata & playback state updates from Spotify's controller
    DisposableEffect(spotifyController) {
        val controller = spotifyController
        if (controller == null) {
            currentTrack = null
            playbackState = null
            positionMs = 0L
            return@DisposableEffect onDispose {}
        }

        val initialTrack = extractTrack(controller.metadata)
        currentTrack = initialTrack
        playbackState = controller.playbackState
        positionMs = computeCurrentPositionMs(controller.playbackState, initialTrack?.durationMs ?: 0L)

        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                val next = extractTrack(metadata)
                currentTrack = next
                positionMs = computeCurrentPositionMs(controller.playbackState, next?.durationMs ?: 0L)
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                playbackState = state
                positionMs = computeCurrentPositionMs(state, currentTrack?.durationMs ?: 0L)
            }

            override fun onSessionDestroyed() {
                spotifyController = null
                currentTrack = null
                playbackState = null
                positionMs = 0L
            }
        }
        controller.registerCallback(callback)
        onDispose {
            controller.unregisterCallback(callback)
        }
    }

    // High-frequency live position ticker while playing
    val isPlaying = playbackState?.state == PlaybackState.STATE_PLAYING
    LaunchedEffect(playbackState, currentTrack, isPlaying) {
        val duration = currentTrack?.durationMs ?: 0L
        while (true) {
            positionMs = computeCurrentPositionMs(playbackState, duration)
            if (!isPlaying) break
            delay(60L)
        }
    }

    // Fetch synced lyrics whenever the song changes (or user taps Retry)
    val trackKey = currentTrack?.let { "${it.artist}|${it.title}" }
    LaunchedEffect(trackKey, retryCounter) {
        val track = currentTrack
        if (track == null) {
            lyricsState = null
            isLoadingLyrics = false
            return@LaunchedEffect
        }
        isLoadingLyrics = true
        lyricsState = LyricsRepository.fetchLyrics(
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            forceRefresh = retryCounter > 0
        )
        isLoadingLyrics = false
    }

    // Determine active lyric line index
    val syncedLines = (lyricsState as? LyricsResult.Synced)?.lines.orEmpty()
    val adjustedPositionMs = positionMs + timingOffsetMs
    val activeIndex = remember(syncedLines, adjustedPositionMs) {
        if (syncedLines.isEmpty()) -1
        else {
            var idx = -1
            for (i in syncedLines.indices) {
                if (adjustedPositionMs >= syncedLines[i].timeMs) {
                    idx = i
                } else {
                    break
                }
            }
            idx
        }
    }

    // Smoothly shifting palette tied to the active line
    val paletteIndex = if (activeIndex >= 0) activeIndex % LyricPalettes.size else 0
    val palette = LyricPalettes[paletteIndex]
    val bgTop by animateColorAsState(palette.bgTop, tween(900), label = "bgTop")
    val bgBottom by animateColorAsState(palette.bgBottom, tween(900), label = "bgBottom")
    val activeColor by animateColorAsState(palette.active, tween(600), label = "activeColor")
    val accentColor by animateColorAsState(palette.accent, tween(600), label = "accentColor")

    // Auto-hide controls after 6 seconds of inactivity
    LaunchedEffect(showControls, controlsTouchTick) {
        if (showControls) {
            delay(6_000L)
            showControls = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        showControls = !showControls
                        controlsTouchTick++
                    },
                    onDoubleTap = {
                        isFullScreen = !isFullScreen
                    }
                )
            }
    ) {
        when {
            !permissionGranted -> {
                StatusMessageCard(
                    icon = Icons.Rounded.Settings,
                    accent = accentColor,
                    title = "Notification access needed",
                    subtitle = "Grant Notification access so Singline can read the song title, artist, and live playback position from Spotify.",
                    buttonLabel = "Open Notification Access",
                    onButtonClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                )
            }

            currentTrack == null -> {
                StatusMessageCard(
                    icon = Icons.Rounded.MusicNote,
                    accent = accentColor,
                    title = "No song playing",
                    subtitle = "Play any track in Spotify on this phone and synced lyrics will appear here automatically."
                )
            }

            isLoadingLyrics -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = accentColor, strokeWidth = 3.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = currentTrack?.title.orEmpty(),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    if (!currentTrack?.artist.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = currentTrack?.artist.orEmpty(),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Finding lyrics on LRCLIB…",
                        color = accentColor,
                        fontSize = 14.sp
                    )
                }
            }

            lyricsState is LyricsResult.Synced -> {
                SyncedLyricsView(
                    track = currentTrack!!,
                    lines = syncedLines,
                    activeIndex = activeIndex,
                    fontSizeSp = fontSizeSp,
                    activeColor = activeColor,
                    accentColor = accentColor,
                    isFullScreen = isFullScreen
                )
            }

            lyricsState is LyricsResult.Plain -> {
                PlainLyricsView(
                    track = currentTrack!!,
                    lines = (lyricsState as LyricsResult.Plain).lines,
                    fontSizeSp = fontSizeSp,
                    accentColor = accentColor,
                    isFullScreen = isFullScreen
                )
            }

            lyricsState is LyricsResult.Error -> {
                val err = (lyricsState as LyricsResult.Error).message
                StatusMessageCard(
                    icon = Icons.Rounded.Refresh,
                    accent = accentColor,
                    title = "Couldn't load lyrics",
                    subtitle = "${currentTrack?.title} — ${currentTrack?.artist}\n$err",
                    buttonLabel = "Retry",
                    onButtonClick = { retryCounter++ }
                )
            }

            else -> {
                StatusMessageCard(
                    icon = Icons.Rounded.MusicNote,
                    accent = accentColor,
                    title = "No lyrics found",
                    subtitle = "No synced lyrics were found on LRCLIB for \"${currentTrack?.title}\" by ${currentTrack?.artist}.",
                    buttonLabel = "Retry",
                    onButtonClick = { retryCounter++ }
                )
            }
        }

        // Top song header (hidden in full screen unless controls are shown)
        AnimatedVisibility(
            visible = currentTrack != null && lyricsShowing && (!isFullScreen || showControls),
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = currentTrack?.title.orEmpty(),
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!currentTrack?.artist.isNullOrBlank()) {
                    Text(
                        text = currentTrack?.artist.orEmpty(),
                        color = accentColor.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Overlay control bar toggled by single tap
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            ControlOverlayBar(
                offsetMs = timingOffsetMs,
                isFullScreen = isFullScreen,
                accentColor = accentColor,
                onDecreaseText = {
                    fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(16f)
                    controlsTouchTick++
                },
                onIncreaseText = {
                    fontSizeSp = (fontSizeSp + 2f).coerceAtMost(48f)
                    controlsTouchTick++
                },
                onShiftEarlier = {
                    timingOffsetMs -= 500L
                    controlsTouchTick++
                },
                onShiftLater = {
                    timingOffsetMs += 500L
                    controlsTouchTick++
                },
                onToggleFullScreen = {
                    isFullScreen = !isFullScreen
                    controlsTouchTick++
                },
                onClose = {
                    scope.launch { onClose() }
                }
            )
        }
    }
}

@Composable
private fun SyncedLyricsView(
    track: TrackInfo,
    lines: List<LyricLine>,
    activeIndex: Int,
    fontSizeSp: Float,
    activeColor: Color,
    accentColor: Color,
    isFullScreen: Boolean
) {
    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && activeIndex < lines.size) {
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = -360
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (isFullScreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
        contentPadding = PaddingValues(
            start = 24.dp,
            end = 24.dp,
            top = 140.dp,
            bottom = 260.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            val isActive = index == activeIndex
            val isPast = activeIndex >= 0 && index < activeIndex

            val distance = if (activeIndex >= 0) kotlin.math.abs(index - activeIndex) else 1
            val targetAlpha = when {
                isActive -> 1f
                isPast -> 0.34f
                distance == 1 -> 0.62f
                distance == 2 -> 0.42f
                else -> 0.24f
            }
            val alpha by animateFloatAsState(targetAlpha, tween(450), label = "lineAlpha")
            val scale by animateFloatAsState(
                targetValue = if (isActive) 1.07f else 0.96f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f),
                label = "lineScale"
            )
            val color by animateColorAsState(
                targetValue = when {
                    isActive -> activeColor
                    isPast -> Color.White.copy(alpha = 0.7f)
                    else -> Color.White
                },
                animationSpec = tween(500),
                label = "lineColor"
            )

            // Mix serif, sans-serif, and monospace accents across lines for an expressive lyric feel
            val fontFamily = when {
                isActive -> if (index % 2 == 0) FontFamily.Serif else FontFamily.SansSerif
                index % 3 == 0 -> FontFamily.Serif
                else -> FontFamily.SansSerif
            }
            val fontStyle = when {
                isActive && index % 2 == 0 -> FontStyle.Italic
                !isActive && index % 4 == 1 -> FontStyle.Italic
                else -> FontStyle.Normal
            }
            val fontWeight = when {
                isActive -> FontWeight.Bold
                else -> FontWeight.Medium
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .alpha(alpha)
            ) {
                Text(
                    text = line.text,
                    color = color,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.28f).sp,
                    fontFamily = fontFamily,
                    fontStyle = fontStyle,
                    fontWeight = fontWeight
                )
                if (isActive && track.title.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .height(3.dp)
                            .fillMaxWidth(0.22f)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlainLyricsView(
    track: TrackInfo,
    lines: List<String>,
    fontSizeSp: Float,
    accentColor: Color,
    isFullScreen: Boolean
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isFullScreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
        contentPadding = PaddingValues(
            start = 24.dp,
            end = 24.dp,
            top = 96.dp,
            bottom = 120.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Unsynced lyrics · ${track.title}",
                color = accentColor,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(8.dp))
        }
        itemsIndexed(lines) { index, line ->
            Text(
                text = line,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = (fontSizeSp * 0.78f).sp,
                lineHeight = (fontSizeSp * 1.15f).sp,
                fontFamily = if (index % 2 == 0) FontFamily.Serif else FontFamily.SansSerif
            )
        }
    }
}

@Composable
private fun ControlOverlayBar(
    offsetMs: Long,
    isFullScreen: Boolean,
    accentColor: Color,
    onDecreaseText: () -> Unit,
    onIncreaseText: () -> Unit,
    onShiftEarlier: () -> Unit,
    onShiftLater: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onClose: () -> Unit
) {
    val offsetSec = offsetMs / 1000f
    val offsetLabel = String.format(Locale.US, "%+.1fs", offsetSec)

    Surface(
        color = Color(0xCC12101A),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onDecreaseText) {
                Icon(Icons.Rounded.TextDecrease, contentDescription = "Smaller text", tint = Color.White)
            }
            IconButton(onClick = onIncreaseText) {
                Icon(Icons.Rounded.TextIncrease, contentDescription = "Bigger text", tint = Color.White)
            }
            IconButton(onClick = onShiftEarlier) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Delay lyrics -0.5s", tint = accentColor)
            }
            Text(
                text = if (offsetMs == 0L) "0.0s" else offsetLabel,
                color = Color.White,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            IconButton(onClick = onShiftLater) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Advance lyrics +0.5s", tint = accentColor)
            }
            IconButton(onClick = onToggleFullScreen) {
                Icon(
                    imageVector = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "Toggle full screen",
                    tint = Color.White
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFFFF7B7B))
            }
        }
    }
}

@Composable
private fun StatusMessageCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    buttonLabel: String? = null,
    onButtonClick: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 24.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center
            )
            if (buttonLabel != null && onButtonClick != null) {
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onButtonClick,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0E0B16)),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(buttonLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
