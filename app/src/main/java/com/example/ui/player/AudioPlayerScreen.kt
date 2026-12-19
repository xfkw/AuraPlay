package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.LyricLine
import com.example.audio.LyricsParser
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.preferences.RepeatModePref
import com.example.playback.EqualizerUiState
import com.example.playback.SleepTimerState
import com.example.ui.components.MediaArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CoverPaletteColors
import com.example.ui.theme.ImmersiveCoverMeshBackground
import com.example.ui.theme.rememberDynamicCoverPalette
import com.example.ui.viewmodel.PlayerUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.sin

enum class PlayerStageMode(val label: String) {
    COVER_SWIPE("封面"),
    LYRICS("歌词"),
    SPECTRUM("频谱")
}

@Composable
fun AudioPlayerScreen(
    uiState: PlayerUiState,
    visualizerBands: FloatArray,
    eqState: EqualizerUiState,
    sleepTimerState: SleepTimerState,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenLyricsEditor: () -> Unit,
    onAutoMatchMetadata: () -> Unit = {},
    isMatchingMetadata: Boolean = false,
    onOpenCarModePreview: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSpeed: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onTrimRingtone: () -> Unit,
    onSwitchToVideoView: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onCollapse() }
    val media = uiState.currentMedia ?: return

    var stageMode by remember { mutableStateOf(PlayerStageMode.COVER_SWIPE) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }

    val duration = uiState.durationMs.coerceAtLeast(1L)
    val sliderPos = if (isScrubbing) scrubPosition else uiState.positionMs.toFloat().coerceIn(0f, duration.toFloat())

    val coverPalette = rememberDynamicCoverPalette(
        thumbnailPath = media.thumbnailPath,
        mediaType = media.mediaType
    )

    val parsedLyrics = remember(media.lyricsText) {
        LyricsParser.parse(media.lyricsText)
    }
    val activeLyricIndex = remember(parsedLyrics, uiState.positionMs) {
        LyricsParser.findActiveIndex(parsedLyrics, uiState.positionMs)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "apple_wave_glow")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("audio_player_screen")
    ) {
        // Apple Music dynamic cover-extracted liquid mesh backdrop
        ImmersiveCoverMeshBackground(
            palette = coverPalette,
            isPlaying = uiState.isPlaying,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Apple-style Drag Pill & Bar
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.34f))
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onCollapse, modifier = Modifier.testTag("audio_player_back")) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // Frosted Stage Switcher Pill (封面 / 歌词 / 频谱)
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f))
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            PlayerStageMode.entries.forEach { mode ->
                                val selected = stageMode == mode
                                Surface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { stageMode = mode }
                                        .testTag("stage_tab_${mode.name.lowercase()}"),
                                    shape = CircleShape,
                                    color = if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (media.mediaType == MediaType.VIDEO) {
                        IconButton(onClick = onSwitchToVideoView) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = "返回视频画面",
                                tint = coverPalette.accentGlow
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onOpenCarModePreview,
                            modifier = Modifier.testTag("audio_open_car_mode")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsCar,
                                contentDescription = "车机模式",
                                tint = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            // Center Stage: Cover Swipe Pager | Apple Synced Lyrics | Expanded Dynamic Spectrum
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = stageMode,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
                    label = "player_stage_content"
                ) { mode ->
                    when (mode) {
                        PlayerStageMode.COVER_SWIPE -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CoverSwipePager(
                                    queue = uiState.queue.ifEmpty { listOf(media) },
                                    currentIndex = uiState.currentIndex.coerceAtLeast(0),
                                    isPlaying = uiState.isPlaying,
                                    palette = coverPalette,
                                    onSelectIndex = onSelectQueueIndex,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                )

                                Spacer(Modifier.height(12.dp))

                                // Compact Live Lyric Preview (tap to open full synced lyrics)
                                val currentLyric = parsedLyrics.getOrNull(activeLyricIndex)?.text
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { stageMode = PlayerStageMode.LYRICS }
                                        .testTag("compact_lyric_preview"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = currentLyric ?: "点击查看或导入 LRC 同步歌词",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (currentLyric != null) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (currentLyric != null) Color.White else Color.White.copy(alpha = 0.62f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 9.dp)
                                    )
                                }

                                Spacer(Modifier.height(10.dp))

                                // Real-time Cover-Colored Spectrum Strip
                                DynamicSpectrumCanvas(
                                    bands = visualizerBands,
                                    isPlaying = uiState.isPlaying,
                                    phase = phase,
                                    palette = coverPalette,
                                    expanded = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .clickable { stageMode = PlayerStageMode.SPECTRUM }
                                        .testTag("audio_waveform_strip")
                                )
                            }
                        }

                        PlayerStageMode.LYRICS -> {
                            AppleSyncedLyricsView(
                                lines = parsedLyrics,
                                activeIndex = activeLyricIndex,
                                accentColor = coverPalette.accentGlow,
                                largeCarTypography = false,
                                onSeekTo = onSeekTo,
                                onOpenLyricsEditor = onOpenLyricsEditor,
                                isMatchingOnline = isMatchingMetadata,
                                onAutoMatchOnline = onAutoMatchMetadata,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 8.dp)
                            )
                        }

                        PlayerStageMode.SPECTRUM -> {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.08f)
                                    .clip(RoundedCornerShape(30.dp))
                                    .clickable { stageMode = PlayerStageMode.COVER_SWIPE }
                                    .testTag("audio_full_visualizer_stage"),
                                shape = RoundedCornerShape(30.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, coverPalette.accentGlow.copy(alpha = 0.45f))
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    DynamicSpectrumCanvas(
                                        bands = visualizerBands,
                                        isPlaying = uiState.isPlaying,
                                        phase = phase,
                                        palette = coverPalette,
                                        expanded = true,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp, vertical = 22.dp)
                                    )
                                    Text(
                                        text = "实时动态取色声学频谱 • 点击返回封面",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Track Metadata & Quick Action Icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${media.artist} · ${media.album}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (sleepTimerState.isActive) {
                            Text(
                                text = if (sleepTimerState.stopAtEndOfTrack) "播完停止" else formatDuration(sleepTimerState.remainingMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaAmber
                            )
                        }
                    }
                }
                if (media.mediaType == MediaType.AUDIO) {
                    IconButton(
                        onClick = onAutoMatchMetadata,
                        enabled = !isMatchingMetadata,
                        modifier = Modifier.testTag("audio_auto_match_btn")
                    ) {
                        if (isMatchingMetadata) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = coverPalette.accentGlow,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "在线匹配封面与歌词",
                                tint = coverPalette.accentGlow
                            )
                        }
                    }
                }
                IconButton(onClick = onToggleFavorite, modifier = Modifier.testTag("audio_player_favorite")) {
                    Icon(
                        imageVector = if (media.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (media.isFavorite) stringResource(R.string.cd_unfavorite) else stringResource(R.string.cd_favorite),
                        tint = if (media.isFavorite) coverPalette.accentGlow else Color.White.copy(alpha = 0.75f)
                    )
                }
                val isLocalAudio = media.mediaType == MediaType.AUDIO &&
                    !media.uri.startsWith("auradav://") &&
                    !media.uri.startsWith("aurasmb://") &&
                    !media.uri.startsWith("http://") &&
                    !media.uri.startsWith("https://")
                if (isLocalAudio) {
                    IconButton(onClick = onTrimRingtone, modifier = Modifier.testTag("audio_player_trim_ringtone")) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCut,
                            contentDescription = stringResource(R.string.action_trim_ringtone),
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
                IconButton(onClick = onAddToPlaylist, modifier = Modifier.testTag("audio_player_add_playlist")) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistAdd,
                        contentDescription = stringResource(R.string.action_add_to_playlist),
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // Apple-style Clean Seek Slider
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = sliderPos,
                    onValueChange = {
                        isScrubbing = true
                        scrubPosition = it
                    },
                    onValueChangeFinished = {
                        onSeekTo(scrubPosition.toLong())
                        isScrubbing = false
                    },
                    valueRange = 0f..duration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_seek_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDuration(sliderPos.toLong()),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                    Text(
                        text = formatDuration(uiState.durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
            }

            // Main Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle, modifier = Modifier.testTag("audio_shuffle_btn")) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = if (uiState.shuffleEnabled) coverPalette.accentGlow else Color.White.copy(alpha = 0.65f)
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.testTag("audio_prev_btn")) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Surface(
                    modifier = Modifier
                        .size(70.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("audio_play_pause_btn"),
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 14.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (uiState.isPlaying) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
                            tint = coverPalette.deepBase,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                IconButton(onClick = onNext, modifier = Modifier.testTag("audio_next_btn")) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.cd_next),
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = onCycleRepeat, modifier = Modifier.testTag("audio_repeat_btn")) {
                    val (icon, tint) = when (uiState.repeatMode) {
                        RepeatModePref.LIST -> Icons.Rounded.Repeat to coverPalette.accentGlow
                        RepeatModePref.ONE -> Icons.Rounded.RepeatOne to CinemaAmber
                        RepeatModePref.OFF -> Icons.Rounded.Repeat to Color.White.copy(alpha = 0.65f)
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = stringResource(R.string.cd_repeat_mode),
                        tint = tint
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Bottom Apple-style Frosted Utility Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassPlayerAction(
                    icon = Icons.Rounded.EditNote,
                    label = "歌词",
                    active = stageMode == PlayerStageMode.LYRICS,
                    accent = coverPalette.accentGlow,
                    onClick = onOpenLyricsEditor,
                    tag = "audio_lyrics_edit_btn"
                )
                GlassPlayerAction(
                    icon = Icons.Rounded.Speed,
                    label = "${uiState.playbackSpeed}x",
                    active = uiState.playbackSpeed != 1.0f,
                    accent = coverPalette.accentGlow,
                    onClick = onOpenSpeed,
                    tag = "audio_speed_btn"
                )
                GlassPlayerAction(
                    icon = Icons.Rounded.Equalizer,
                    label = "音效",
                    active = eqState.isEnabled,
                    accent = coverPalette.accentGlow,
                    onClick = onOpenEqualizer,
                    tag = "audio_eq_btn"
                )
                GlassPlayerAction(
                    icon = Icons.Rounded.Bedtime,
                    label = if (sleepTimerState.isActive) "定时中" else "定时",
                    active = sleepTimerState.isActive,
                    accent = CinemaAmber,
                    onClick = onOpenSleepTimer,
                    tag = "audio_sleep_timer_btn"
                )
                GlassPlayerAction(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "队列",
                    active = false,
                    accent = coverPalette.accentGlow,
                    onClick = onOpenQueue,
                    tag = "audio_player_queue_btn"
                )
            }
        }
    }
}

/**
 * Apple-inspired swipable album cover pager with 3D cover-flow depth, scaling,
 * and bidirectional synchronization with the active Media3 playback queue.
 */
@Composable
fun CoverSwipePager(
    queue: List<MediaItemEntity>,
    currentIndex: Int,
    isPlaying: Boolean,
    palette: CoverPaletteColors,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPaddingHorizontal: androidx.compose.ui.unit.Dp = 34.dp
) {
    val safeList = queue.ifEmpty { return }
    val safeIndex = currentIndex.coerceIn(0, safeList.lastIndex)
    val latestCurrentIndex by rememberUpdatedState(safeIndex)
    val latestOnSelectIndex by rememberUpdatedState(onSelectIndex)

    val pagerState = rememberPagerState(
        initialPage = safeIndex,
        pageCount = { safeList.size }
    )
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var userDragged by remember { mutableStateOf(false) }

    // Track actual user touch drags so button clicks never feed back into onSelectIndex
    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userDragged = true
            }
        }
    }

    // Player track changed externally (Prev/Next button or auto-advance) -> animate cover smoothly
    LaunchedEffect(safeIndex, safeList.size) {
        if (pagerState.currentPage != safeIndex && safeIndex in safeList.indices) {
            userDragged = false
            isProgrammaticScroll = true
            try {
                pagerState.animateScrollToPage(safeIndex)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    // Only switch track when a real user swipe settles onto a different cover
    LaunchedEffect(pagerState, safeList.size) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.currentPage }
            .distinctUntilChanged()
            .collect { (inProgress, page) ->
                if (!inProgress && userDragged && !isProgrammaticScroll) {
                    userDragged = false
                    if (page != latestCurrentIndex && page in safeList.indices) {
                        latestOnSelectIndex(page)
                    }
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = contentPaddingHorizontal),
        pageSpacing = 14.dp,
        modifier = modifier.testTag("cover_swipe_pager")
    ) { page ->
        val item = safeList[page]
        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            .coerceIn(-1.2f, 1.2f)
        val absOffset = abs(pageOffset).coerceIn(0f, 1f)
        val playingScale = if (page == safeIndex && isPlaying) 1f else 0.94f
        val scale = (playingScale - 0.12f * absOffset).coerceIn(0.78f, 1f)
        val alpha = (1f - 0.42f * absOffset).coerceIn(0.45f, 1f)

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        rotationY = pageOffset * -10f
                        cameraDistance = 14f * density
                    },
                shape = RoundedCornerShape(26.dp),
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f),
                            palette.accentGlow.copy(alpha = if (page == safeIndex && isPlaying) 0.65f else 0.18f)
                        )
                    )
                ),
                shadowElevation = if (page == safeIndex) 22.dp else 8.dp
            ) {
                MediaArtwork(
                    thumbnailPath = item.thumbnailPath,
                    mediaType = item.mediaType,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Apple Music-inspired glowing synced LRC lyrics list with automatic smooth centering
 * and tap-to-seek timestamp jumping. Shared between Portrait Player and Landscape Car Mode.
 */
@Composable
fun AppleSyncedLyricsView(
    lines: List<LyricLine>,
    activeIndex: Int,
    accentColor: Color,
    largeCarTypography: Boolean,
    onSeekTo: (Long) -> Unit,
    onOpenLyricsEditor: () -> Unit,
    modifier: Modifier = Modifier,
    isMatchingOnline: Boolean = false,
    onAutoMatchOnline: (() -> Unit)? = null
) {
    if (lines.isEmpty()) {
        Box(
            modifier = modifier.testTag("lyrics_empty_state"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = "暂无同步歌词",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "支持在线自动匹配 LRCLIB 同步歌词与高清专辑封面，或导入本地 .lrc 文件",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center
                    )
                    if (onAutoMatchOnline != null) {
                        FilledTonalButton(
                            onClick = onAutoMatchOnline,
                            enabled = !isMatchingOnline,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accentColor.copy(alpha = 0.30f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("empty_lyrics_auto_match_btn")
                        ) {
                            if (isMatchingOnline) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("正在匹配封面与歌词…")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("在线匹配封面与歌词")
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = onOpenLyricsEditor,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("empty_lyrics_import_btn")
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导入 .lrc / 粘贴歌词")
                    }
                }
            }
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && activeIndex < lines.size) {
            listState.animateScrollToItem(
                index = (activeIndex - 1).coerceAtLeast(0)
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.testTag("synced_lyrics_list"),
        contentPadding = PaddingValues(vertical = 36.dp, horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (largeCarTypography) 18.dp else 14.dp)
    ) {
        itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timestampMs}" }) { index, line ->
            val isActive = index == activeIndex
            val activeSize = if (largeCarTypography) 25.sp else 22.sp
            val inactiveSize = if (largeCarTypography) 18.sp else 16.sp
            val lineHeight = if (isActive) {
                if (largeCarTypography) 33.sp else 30.sp
            } else {
                if (largeCarTypography) 25.sp else 23.sp
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = line.timestampMs >= 0L) {
                        if (line.timestampMs >= 0L) onSeekTo(line.timestampMs)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = line.text,
                    fontSize = if (isActive) activeSize else inactiveSize,
                    lineHeight = lineHeight,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.42f)
                )
                if (!line.translation.isNullOrBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = line.translation,
                        fontSize = if (isActive) 15.sp else 13.sp,
                        color = if (isActive) accentColor.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.30f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassPlayerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(14.dp),
        color = if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
        border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accent else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) Color.White else Color.White.copy(alpha = 0.82f)
            )
        }
    }
}

/**
 * Cover-palette-tinted reactive PCM spectrum canvas shared by Portrait Apple Player
 * and Landscape Automotive Headunit Cockpit.
 */
@Composable
fun DynamicSpectrumCanvas(
    bands: FloatArray,
    isPlaying: Boolean,
    phase: Float,
    palette: CoverPaletteColors,
    expanded: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val count = bands.size.coerceAtLeast(18)
        val w = size.width
        val h = size.height
        val centerY = h / 2f
        val gap = if (expanded) 5.dp.toPx() else 3.2.dp.toPx()
        val barWidth = ((w - gap * (count - 1)) / count).coerceAtLeast(2f)

        val barBrush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                palette.accentGlow,
                palette.orbPrimary.copy(alpha = 0.85f)
            )
        )

        val curvePath = Path()
        for (i in 0 until count) {
            val raw = bands.getOrElse(i) { 0f }
            val ambient = if (isPlaying) {
                (0.11f + 0.09f * sin(phase + i * 0.42f)).coerceAtLeast(0.05f)
            } else {
                0.06f
            }
            val level = maxOf(raw, ambient).coerceIn(0.04f, 1f)
            val barHeight = (level * h * if (expanded) 0.86f else 0.92f).coerceAtLeast(4f)
            val left = i * (barWidth + gap)
            val top = centerY - barHeight / 2f

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )

            val cx = left + barWidth / 2f
            val waveY = centerY + sin(phase * 1.4f + i * 0.45f) * (barHeight * 0.34f)
            if (i == 0) {
                curvePath.moveTo(cx, waveY)
            } else {
                curvePath.lineTo(cx, waveY)
            }
        }

        if (expanded) {
            drawPath(
                path = curvePath,
                color = Color.White.copy(alpha = 0.50f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}
