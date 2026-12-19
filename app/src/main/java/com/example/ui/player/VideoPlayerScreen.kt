package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.preferences.VideoAspectMode
import com.example.playback.SleepTimerState
import com.example.ui.components.formatDuration
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.LuminousCyan
import com.example.ui.viewmodel.PlayerUiState
import kotlinx.coroutines.delay
import kotlin.math.abs

private enum class DragGestureMode {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    player: Player?,
    uiState: PlayerUiState,
    sleepTimerState: SleepTimerState,
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSetFastForward2x: (Boolean) -> Unit,
    onCycleAspectMode: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onSwitchToAudioMode: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var interactionNonce by remember { mutableLongStateOf(0L) }
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }

    // Gesture HUD state
    var dragMode by remember { mutableStateOf(DragGestureMode.NONE) }
    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudFraction by remember { mutableFloatStateOf(0f) }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var quickSeekIndicator by remember { mutableStateOf<String?>(null) }

    // Scrub slider state
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }

    BackHandler {
        if (isLocked) {
            isLocked = false
            controlsVisible = true
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            onBack()
        }
    }

    // Keep screen on & hide system bars in full-screen cinema mode
    DisposableEffect(activity, isInPipMode) {
        val window = activity?.window
        if (window != null && !isInPipMode) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                // Reset custom brightness back to system auto
                val lp = window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }
            if (!isInPipMode) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Auto-hide controls after 3.5 seconds while playing
    LaunchedEffect(controlsVisible, uiState.isPlaying, interactionNonce, isScrubbing, isInPipMode) {
        if (controlsVisible && uiState.isPlaying && !isScrubbing && !isInPipMode) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Clear quick double-tap indicator
    LaunchedEffect(quickSeekIndicator) {
        if (quickSeekIndicator != null) {
            delay(850L)
            quickSeekIndicator = null
        }
    }

    val resizeMode = when (uiState.videoAspectMode) {
        VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        VideoAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .testTag("video_player_screen")
    ) {
        // Pure Media3 Video Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    setKeepContentOnPlayerReset(true)
                    this.resizeMode = resizeMode
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) {
                    view.player = player
                }
                view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        // In PiP mode, show ONLY pure video surface without controls
        if (isInPipMode) return

        // Gesture Interceptor Surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, uiState.durationMs, uiState.positionMs) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            interactionNonce++
                        },
                        onDoubleTap = { offset ->
                            if (isLocked) return@detectTapGestures
                            val widthF = containerSize.width.coerceAtLeast(1).toFloat()
                            when {
                                offset.x < widthF * 0.36f -> {
                                    onSeekBy(-10_000L)
                                    quickSeekIndicator = "快退 10 秒"
                                }
                                offset.x > widthF * 0.64f -> {
                                    onSeekBy(10_000L)
                                    quickSeekIndicator = "快进 10 秒"
                                }
                                else -> {
                                    onTogglePlayPause()
                                }
                            }
                            interactionNonce++
                        },
                        onLongPress = {
                            if (!isLocked) {
                                onSetFastForward2x(true)
                            }
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (uiState.isFastForward2x) {
                                onSetFastForward2x(false)
                            }
                        }
                    )
                }
                .pointerInput(isLocked, uiState.durationMs, uiState.positionMs) {
                    var startBrightness = 0.5f
                    var startVolume = 0f
                    var maxVolume = 15
                    var startSeekPos = 0L
                    var totalDragX = 0f
                    var totalDragY = 0f

                    detectDragGestures(
                        onDragStart = { startOffset ->
                            if (isLocked) return@detectDragGestures
                            dragMode = DragGestureMode.NONE
                            totalDragX = 0f
                            totalDragY = 0f
                            startSeekPos = uiState.positionMs
                            val lp = activity?.window?.attributes
                            startBrightness = lp?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                            maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                            val widthF = containerSize.width.coerceAtLeast(1).toFloat()
                            dragMode = if (startOffset.x < widthF / 2f) {
                                DragGestureMode.BRIGHTNESS
                            } else {
                                DragGestureMode.VOLUME
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (isLocked) return@detectDragGestures
                            change.consume()
                            totalDragX += dragAmount.x
                            totalDragY += dragAmount.y

                            // Determine if user is scrubbing horizontally vs adjusting brightness/volume vertically
                            if (abs(totalDragX) > 32f && abs(totalDragX) > abs(totalDragY) * 1.25f) {
                                dragMode = DragGestureMode.SEEK
                            }

                            val heightF = containerSize.height.coerceAtLeast(1).toFloat()
                            val widthF = containerSize.width.coerceAtLeast(1).toFloat()

                            when (dragMode) {
                                DragGestureMode.BRIGHTNESS -> {
                                    val delta = -totalDragY / (heightF * 0.65f)
                                    val next = (startBrightness + delta).coerceIn(0.05f, 1.0f)
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = next
                                        w.attributes = lp
                                    }
                                    hudFraction = next
                                    hudLabel = "亮度 ${(next * 100).toInt()}%"
                                }
                                DragGestureMode.VOLUME -> {
                                    val delta = -totalDragY / (heightF * 0.65f)
                                    val next = (startVolume + delta).coerceIn(0f, 1.0f)
                                    val targetVol = (next * maxVolume).toInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    hudFraction = next
                                    hudLabel = "音量 ${(next * 100).toInt()}%"
                                }
                                DragGestureMode.SEEK -> {
                                    val duration = uiState.durationMs.coerceAtLeast(1L)
                                    val rangeMs = minOf(duration, 180_000L).coerceAtLeast(30_000L)
                                    val deltaMs = ((totalDragX / widthF) * rangeMs).toLong()
                                    val target = (startSeekPos + deltaMs).coerceIn(0L, duration)
                                    seekPreviewMs = target
                                    seekDeltaMs = target - startSeekPos
                                    val sign = if (seekDeltaMs >= 0L) "+" else "-"
                                    hudLabel = "${formatDuration(target)} ($sign${formatDuration(abs(seekDeltaMs))})"
                                    hudFraction = (target.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                                }
                                DragGestureMode.NONE -> Unit
                            }
                        },
                        onDragEnd = {
                            if (dragMode == DragGestureMode.SEEK) {
                                onSeekTo(seekPreviewMs)
                            }
                            dragMode = DragGestureMode.NONE
                            hudLabel = null
                        },
                        onDragCancel = {
                            dragMode = DragGestureMode.NONE
                            hudLabel = null
                        }
                    )
                }
        )

        // 2.0x Fast Forward Top Pill
        AnimatedVisibility(
            visible = uiState.isFastForward2x,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.FastForward, contentDescription = null, tint = LuminousCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.hud_fast_forward_2x),
                        style = MaterialTheme.typography.labelLarge,
                        color = LuminousCyan
                    )
                }
            }
        }

        // Center Gesture HUD Pill (Brightness / Volume / Seek / Double-tap)
        val activeHudText = hudLabel ?: quickSeekIndicator
        AnimatedVisibility(
            visible = activeHudText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (dragMode) {
                            DragGestureMode.BRIGHTNESS -> Icon(
                                Icons.Rounded.Brightness6,
                                contentDescription = null,
                                tint = CinemaAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            DragGestureMode.VOLUME -> Icon(
                                Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = LuminousCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            else -> Unit
                        }
                        Text(
                            text = activeHudText.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    if (dragMode == DragGestureMode.BRIGHTNESS || dragMode == DragGestureMode.VOLUME) {
                        LinearProgressIndicator(
                            progress = { hudFraction },
                            modifier = Modifier
                                .width(140.dp)
                                .height(4.dp)
                                .clip(CircleShape),
                            color = if (dragMode == DragGestureMode.BRIGHTNESS) CinemaAmber else LuminousCyan,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                    }
                }
            }
        }

        // Lock button alone when screen is locked
        AnimatedVisibility(
            visible = isLocked && controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 20.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.7f))
            ) {
                IconButton(onClick = {
                    isLocked = false
                    controlsVisible = true
                    interactionNonce++
                }) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.cd_unlock),
                        tint = CinemaAmber
                    )
                }
            }
        }

        // Full Cinema Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient & bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            onBack()
                        },
                        modifier = Modifier.testTag("video_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.currentMedia?.title ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sleepTimerState.isActive) {
                            Text(
                                text = if (sleepTimerState.stopAtEndOfTrack) "播完停止" else "定时 ${formatDuration(sleepTimerState.remainingMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CinemaAmber
                            )
                        }
                    }
                    IconButton(onClick = onSwitchToAudioMode, modifier = Modifier.testTag("video_audio_bg_btn")) {
                        Icon(
                            Icons.Rounded.Headphones,
                            contentDescription = stringResource(R.string.cd_background_audio),
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = onOpenSleepTimer, modifier = Modifier.testTag("video_sleep_timer_btn")) {
                        Icon(
                            Icons.Rounded.Bedtime,
                            contentDescription = stringResource(R.string.cd_sleep_timer),
                            tint = if (sleepTimerState.isActive) CinemaAmber else Color.White
                        )
                    }
                    IconButton(onClick = onEnterPip, modifier = Modifier.testTag("video_pip_btn")) {
                        Icon(
                            Icons.Rounded.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.cd_pip),
                            tint = LuminousCyan
                        )
                    }
                }

                // Center Play/Pause Quick Circle
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable {
                            onTogglePlayPause()
                            interactionNonce++
                        }
                        .testTag("video_center_play_pause"),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    border = BorderStroke(1.5.dp, LuminousCyan.copy(alpha = 0.7f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (uiState.isPlaying) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom gradient & controls
                val duration = uiState.durationMs.coerceAtLeast(1L)
                val sliderVal = if (isScrubbing) scrubValue else uiState.positionMs.toFloat().coerceIn(0f, duration.toFloat())
                val aspectText = when (uiState.videoAspectMode) {
                    VideoAspectMode.FIT -> stringResource(R.string.aspect_fit)
                    VideoAspectMode.FILL -> stringResource(R.string.aspect_fill)
                    VideoAspectMode.ZOOM -> stringResource(R.string.aspect_zoom)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatDuration(sliderVal.toLong()),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Slider(
                            value = sliderVal,
                            onValueChange = {
                                isScrubbing = true
                                scrubValue = it
                                interactionNonce++
                            },
                            onValueChangeFinished = {
                                onSeekTo(scrubValue.toLong())
                                isScrubbing = false
                                interactionNonce++
                            },
                            valueRange = 0f..duration.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = LuminousCyan,
                                activeTrackColor = LuminousCyan,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatDuration(uiState.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                onPrevious()
                                interactionNonce++
                            }) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.cd_previous), tint = Color.White)
                            }
                            IconButton(onClick = {
                                onTogglePlayPause()
                                interactionNonce++
                            }) {
                                Icon(
                                    if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (uiState.isPlaying) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
                                    tint = LuminousCyan
                                )
                            }
                            IconButton(onClick = {
                                onNext()
                                interactionNonce++
                            }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.cd_next), tint = Color.White)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onOpenSpeed()
                                        interactionNonce++
                                    }
                                    .testTag("video_speed_chip"),
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${uiState.playbackSpeed}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (uiState.playbackSpeed != 1.0f) LuminousCyan else Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onCycleAspectMode()
                                    interactionNonce++
                                },
                                modifier = Modifier.testTag("video_aspect_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.AspectRatio,
                                    contentDescription = aspectText,
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = {
                                    isLocked = true
                                    controlsVisible = true
                                },
                                modifier = Modifier.testTag("video_lock_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.LockOpen,
                                    contentDescription = stringResource(R.string.cd_lock),
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = {
                                    isLandscape = !isLandscape
                                    activity?.requestedOrientation = if (isLandscape) {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    }
                                    interactionNonce++
                                },
                                modifier = Modifier.testTag("video_rotate_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.ScreenRotation,
                                    contentDescription = stringResource(R.string.cd_rotate),
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
