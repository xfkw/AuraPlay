package com.example.ui.car

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.LyricsParser
import com.example.data.local.CustomAudioSourceEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.NetworkServerEntity
import com.example.data.preferences.AppThemeStyle
import com.example.playback.EqualizerUiState
import com.example.playback.SleepTimerState
import com.example.ui.components.MediaArtwork
import com.example.ui.components.formatDuration
import com.example.ui.player.AppleSyncedLyricsView
import com.example.ui.player.CoverSwipePager
import com.example.ui.player.DynamicSpectrumCanvas
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CoverPaletteColors
import com.example.ui.theme.ImmersiveCoverMeshBackground
import com.example.ui.theme.rememberDynamicCoverPalette
import com.example.ui.viewmodel.LibraryUiState
import com.example.ui.viewmodel.PlayerUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CarPanelTab(val label: String, val icon: ImageVector) {
    LYRICS("歌词", Icons.Rounded.Lyrics),
    QUEUE("队列", Icons.AutoMirrored.Rounded.QueueMusic),
    MUSIC("音乐", Icons.Rounded.MusicNote),
    VIDEO("视频", Icons.Rounded.Movie),
    SOURCES("音源", Icons.Rounded.Podcasts)
}

/**
 * Adaptive Landscape Automotive / Car Headunit Cockpit Mode (车机版).
 * Dynamically adapts to ultra-wide strips (1280x480 / 1920x480), standard 16:9 car screens
 * (1280x720 / 1920x1080), and ultra-wide panoramic headunits (2560x1080) with large
 * driver-safe touch targets, Cover Swipe, Dynamic Cover Mesh background, Synced Lyrics,
 * Real-Time Spectrum, and instant source switching.
 */
@Composable
fun CarModeScreen(
    libraryState: LibraryUiState,
    playerState: PlayerUiState,
    visualizerBands: FloatArray,
    eqState: EqualizerUiState,
    sleepTimerState: SleepTimerState,
    themeStyle: AppThemeStyle,
    servers: List<NetworkServerEntity>,
    customSources: List<CustomAudioSourceEntity>,
    isManualPreview: Boolean,
    onExitManualPreview: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayQueue: (List<MediaItemEntity>, Int) -> Unit,
    onOpenLyricsEditor: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onImportFolder: () -> Unit,
    onOpenNetworkTab: () -> Unit,
    onQuickPlayCustomSource: (CustomAudioSourceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isManualPreview) {
        BackHandler { onExitManualPreview() }
    }

    var activeTab by remember { mutableStateOf(CarPanelTab.LYRICS) }
    var clockText by remember { mutableStateOf(formatNowClock()) }

    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatNowClock()
            delay(15_000L)
        }
    }

    val media = playerState.currentMedia ?: libraryState.music.firstOrNull() ?: libraryState.allMedia.firstOrNull()
    val palette = rememberDynamicCoverPalette(
        thumbnailPath = media?.thumbnailPath,
        mediaType = media?.mediaType ?: MediaType.AUDIO
    )

    val parsedLyrics = remember(media?.lyricsText) { LyricsParser.parse(media?.lyricsText) }
    val activeLyricIndex = remember(parsedLyrics, playerState.positionMs) {
        LyricsParser.findActiveIndex(parsedLyrics, playerState.positionMs)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "car_spectrum_phase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "car_wave_phase"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("car_mode_screen")
    ) {
        // Immersive cover-colored background (OLED-darkened when COCKPIT_OLED theme is active)
        ImmersiveCoverMeshBackground(
            palette = if (themeStyle == AppThemeStyle.COCKPIT_OLED) {
                palette.copy(deepBase = Color.Black)
            } else {
                palette
            },
            isPlaying = playerState.isPlaying,
            modifier = Modifier.fillMaxSize()
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Ultra-wide / low-height car bars (e.g., 1280x480, 1920x480) vs standard/tall headunits
            val isCompactHeight = maxHeight < 430.dp
            val isUltraWide = maxWidth >= 900.dp
            val showTabLabels = maxWidth >= 700.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp)
            ) {
                // Top Cockpit HUD Bar
                CarHudTopBar(
                    clockText = clockText,
                    themeStyle = themeStyle,
                    eqEnabled = eqState.isEnabled,
                    sleepTimerState = sleepTimerState,
                    isManualPreview = isManualPreview,
                    accent = palette.accentGlow,
                    onExitManualPreview = onExitManualPreview,
                    onOpenThemePicker = onOpenThemePicker,
                    onOpenEqualizer = onOpenEqualizer,
                    onOpenSleepTimer = onOpenSleepTimer,
                    onImportFolder = onImportFolder
                )

                // Main Split Cockpit Body
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(if (isUltraWide) 20.dp else 14.dp)
                ) {
                    // LEFT PANE: Swipable Album Cover + Spectrum + Oversized Driver Transport
                    CarLeftPlayerPane(
                        media = media,
                        playerState = playerState,
                        libraryMusic = libraryState.music,
                        visualizerBands = visualizerBands,
                        phase = phase,
                        palette = palette,
                        isCompactHeight = isCompactHeight,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onSeekTo = onSeekTo,
                        onSelectQueueIndex = onSelectQueueIndex,
                        onToggleFavorite = onToggleFavorite,
                        onPlayAllMusic = {
                            if (libraryState.music.isNotEmpty()) {
                                onPlayQueue(libraryState.music, 0)
                            } else if (libraryState.allMedia.isNotEmpty()) {
                                onPlayQueue(libraryState.allMedia, 0)
                            }
                        },
                        onImportFolder = onImportFolder,
                        modifier = Modifier
                            .weight(if (isUltraWide) 0.44f else 0.48f)
                            .fillMaxHeight()
                    )

                    // RIGHT PANE: Frosted Glass Cockpit Panel (Lyrics / Queue / Music / Video / Sources)
                    Surface(
                        modifier = Modifier
                            .weight(if (isUltraWide) 0.56f else 0.52f)
                            .fillMaxHeight(),
                        shape = RoundedCornerShape(26.dp),
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (isCompactHeight) 10.dp else 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Driver-friendly Tab Strip (all >= 48.dp touch height)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CarPanelTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { activeTab = tab }
                                            .testTag("car_tab_${tab.name.lowercase()}"),
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) {
                                            Color.White.copy(alpha = 0.24f)
                                        } else {
                                            Color.White.copy(alpha = 0.06f)
                                        },
                                        border = if (selected) {
                                            BorderStroke(1.dp, palette.accentGlow.copy(alpha = 0.7f))
                                        } else null
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.label,
                                                tint = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            if (showTabLabels) {
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = tab.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.7f),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Active Panel Content
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                when (activeTab) {
                                    CarPanelTab.LYRICS -> {
                                        AppleSyncedLyricsView(
                                            lines = parsedLyrics,
                                            activeIndex = activeLyricIndex,
                                            accentColor = palette.accentGlow,
                                            largeCarTypography = !isCompactHeight,
                                            onSeekTo = onSeekTo,
                                            onOpenLyricsEditor = onOpenLyricsEditor,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    CarPanelTab.QUEUE -> {
                                        CarMediaListPanel(
                                            items = playerState.queue,
                                            currentUri = playerState.currentMedia?.uri,
                                            emptyText = "当前播放队列为空，去「音乐」选择曲目吧",
                                            accent = palette.accentGlow,
                                            onItemClick = { idx, _ -> onSelectQueueIndex(idx) }
                                        )
                                    }

                                    CarPanelTab.MUSIC -> {
                                        CarMediaListPanel(
                                            items = libraryState.music,
                                            currentUri = playerState.currentMedia?.uri,
                                            emptyText = "暂未发现本地音乐，可点击右上角导入音乐文件夹",
                                            accent = palette.accentGlow,
                                            onItemClick = { idx, _ -> onPlayQueue(libraryState.music, idx) }
                                        )
                                    }

                                    CarPanelTab.VIDEO -> {
                                        CarMediaListPanel(
                                            items = libraryState.videos,
                                            currentUri = playerState.currentMedia?.uri,
                                            emptyText = "暂未发现本地视频",
                                            accent = palette.accentGlow,
                                            onItemClick = { idx, _ -> onPlayQueue(libraryState.videos, idx) }
                                        )
                                    }

                                    CarPanelTab.SOURCES -> {
                                        CarSourcesPanel(
                                            servers = servers,
                                            customSources = customSources,
                                            accent = palette.accentGlow,
                                            onOpenNetworkManager = {
                                                if (isManualPreview) onExitManualPreview()
                                                onOpenNetworkTab()
                                            },
                                            onQuickPlaySource = onQuickPlayCustomSource
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarHudTopBar(
    clockText: String,
    themeStyle: AppThemeStyle,
    eqEnabled: Boolean,
    sleepTimerState: SleepTimerState,
    isManualPreview: Boolean,
    accent: Color,
    onExitManualPreview: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onImportFolder: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = clockText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f),
                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "声影车机沉浸版",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CarHudPillButton(
                icon = Icons.Rounded.Palette,
                label = themeStyle.displayName.take(4),
                active = false,
                accent = accent,
                onClick = onOpenThemePicker,
                tag = "car_theme_btn"
            )
            CarHudPillButton(
                icon = Icons.Rounded.Equalizer,
                label = "音效",
                active = eqEnabled,
                accent = accent,
                onClick = onOpenEqualizer,
                tag = "car_eq_btn"
            )
            CarHudPillButton(
                icon = Icons.Rounded.Bedtime,
                label = if (sleepTimerState.isActive) formatDuration(sleepTimerState.remainingMs) else "定时",
                active = sleepTimerState.isActive,
                accent = CinemaAmber,
                onClick = onOpenSleepTimer,
                tag = "car_sleep_btn"
            )
            CarHudPillButton(
                icon = Icons.Rounded.CreateNewFolder,
                label = "目录",
                active = false,
                accent = accent,
                onClick = onImportFolder,
                tag = "car_import_btn"
            )
            if (isManualPreview) {
                IconButton(
                    onClick = onExitManualPreview,
                    modifier = Modifier.testTag("car_exit_preview_btn")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "退出车机预览",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarHudPillButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = CircleShape,
        color = if (active) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f),
        border = BorderStroke(0.8.dp, if (active) accent else Color.White.copy(alpha = 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.White else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CarLeftPlayerPane(
    media: MediaItemEntity?,
    playerState: PlayerUiState,
    libraryMusic: List<MediaItemEntity>,
    visualizerBands: FloatArray,
    phase: Float,
    palette: CoverPaletteColors,
    isCompactHeight: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayAllMusic: () -> Unit,
    onImportFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (media == null) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(26.dp),
            color = Color.White.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = palette.accentGlow,
                    modifier = Modifier.size(52.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "准备出发 · 声影车机已就绪",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "导入本地音乐文件夹或接入第三方音源，即刻开启沉浸驾驶听觉体验",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onImportFolder,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("导入本地媒体目录", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    val duration = playerState.durationMs.coerceAtLeast(media.durationMs).coerceAtLeast(1L)
    val sliderPos = if (isScrubbing) scrubPosition else playerState.positionMs.toFloat().coerceIn(0f, duration.toFloat())
    val hasActiveQueue = playerState.currentMedia != null

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isCompactHeight) {
            // Ultra-wide / low-height car dashboard (e.g. 1280x480): Side-by-side artwork + title + spectrum
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f)
                ) {
                    CoverSwipePager(
                        queue = playerState.queue.ifEmpty { listOf(media) },
                        currentIndex = playerState.currentIndex.coerceAtLeast(0),
                        isPlaying = playerState.isPlaying,
                        palette = palette,
                        onSelectIndex = onSelectQueueIndex,
                        contentPaddingHorizontal = 4.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = media.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = media.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    DynamicSpectrumCanvas(
                        bands = visualizerBands,
                        isPlaying = playerState.isPlaying,
                        phase = phase,
                        palette = palette,
                        expanded = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )
                }
            }
        } else {
            // Standard & Panoramic Car Display: Large swipable cover + title + spectrum
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CoverSwipePager(
                    queue = playerState.queue.ifEmpty { libraryMusic.ifEmpty { listOf(media) } },
                    currentIndex = playerState.currentIndex.coerceAtLeast(0),
                    isPlaying = playerState.isPlaying,
                    palette = palette,
                    onSelectIndex = { idx ->
                        if (hasActiveQueue) onSelectQueueIndex(idx) else onPlayAllMusic()
                    },
                    contentPaddingHorizontal = 46.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = media.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${media.artist} · ${media.album}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (media.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = if (media.isFavorite) palette.accentGlow else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            DynamicSpectrumCanvas(
                bands = visualizerBands,
                isPlaying = playerState.isPlaying,
                phase = phase,
                palette = palette,
                expanded = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            )
        }

        // Progress Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatDuration(sliderPos.toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.74f)
            )
            Slider(
                value = sliderPos,
                onValueChange = {
                    isScrubbing = true
                    scrubPosition = it
                },
                onValueChangeFinished = {
                    if (hasActiveQueue) onSeekTo(scrubPosition.toLong())
                    isScrubbing = false
                },
                valueRange = 0f..duration.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.26f)
                ),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = formatDuration(duration),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.74f)
            )
        }

        // Oversized Driver-Safe Transport Row (56.dp - 64.dp touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier
                    .size(if (isCompactHeight) 52.dp else 60.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onPrevious)
                    .testTag("car_prev_btn"),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .size(if (isCompactHeight) 58.dp else 68.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (hasActiveQueue) onTogglePlayPause() else onPlayAllMusic()
                    }
                    .testTag("car_play_pause_btn"),
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 12.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playerState.isPlaying) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
                        tint = palette.deepBase,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .size(if (isCompactHeight) 52.dp else 60.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNext)
                    .testTag("car_next_btn"),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.cd_next),
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CarMediaListPanel(
    items: List<MediaItemEntity>,
    currentUri: String?,
    emptyText: String,
    accent: Color,
    onItemClick: (Int, MediaItemEntity) -> Unit
) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(items, key = { idx, item -> "car_${idx}_${item.uri}" }) { index, item ->
            val playing = item.uri == currentUri
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onItemClick(index, item) },
                shape = RoundedCornerShape(16.dp),
                color = if (playing) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                border = if (playing) BorderStroke(1.dp, accent.copy(alpha = 0.65f)) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaArtwork(
                        thumbnailPath = item.thumbnailPath,
                        mediaType = item.mediaType,
                        contentDescription = item.title,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (playing) FontWeight.Bold else FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.artist} · ${formatDuration(item.durationMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (playing) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CarSourcesPanel(
    servers: List<NetworkServerEntity>,
    customSources: List<CustomAudioSourceEntity>,
    accent: Color,
    onOpenNetworkManager: () -> Unit,
    onQuickPlaySource: (CustomAudioSourceEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (customSources.isNotEmpty()) {
            item(key = "car_hdr_3p") {
                Text(
                    text = "第三方音源",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            itemsIndexed(customSources, key = { _, it -> "car_3p_${it.id}" }) { _, src ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onQuickPlaySource(src) },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Podcasts, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                            Text(src.sourceType.label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f))
                        }
                    }
                }
            }
        }

        if (servers.isNotEmpty()) {
            item(key = "car_hdr_nas") {
                Text(
                    text = "WebDAV / SMB 服务器",
                    style = MaterialTheme.typography.labelLarge,
                    color = CinemaAmber,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
            }
            itemsIndexed(servers, key = { _, it -> "car_nas_${it.id}" }) { _, srv ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenNetworkManager),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Cloud, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(srv.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                            Text(srv.hostOrUrl, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f), maxLines = 1)
                        }
                    }
                }
            }
        }

        item(key = "car_manage_sources") {
            Button(
                onClick = onOpenNetworkManager,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.18f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(top = 4.dp)
            ) {
                Text("管理第三方音源与 WebDAV / SMB")
            }
        }
    }
}

private fun formatNowClock(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
