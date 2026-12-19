package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.audio.AudioProcessingEngine
import com.example.audio.RingtoneTarget
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.SlateMutedText
import com.example.ui.viewmodel.ConversionUiState
import com.example.ui.viewmodel.TrimmerUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoToMp3Sheet(
    video: MediaItemEntity,
    state: ConversionUiState,
    onDismiss: () -> Unit,
    onStartConvert: (outputName: String, bitrateKbps: Int) -> Unit,
    onCancelConvert: () -> Unit,
    onPlayConvertedMp3: (MediaItemEntity) -> Unit,
    onTrimConvertedMp3: (MediaItemEntity) -> Unit
) {
    var outputName by remember(video.uri) { mutableStateOf(video.title) }
    var bitrate by remember { mutableIntStateOf(192) }
    val bitrates = listOf(128, 192, 320)

    ModalBottomSheet(
        onDismissRequest = {
            if (!state.isRunning) onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("video_to_mp3_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = LuminousCyan)
                Text(stringResource(R.string.converter_title), style = MaterialTheme.typography.titleLarge)
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaArtwork(
                        thumbnailPath = video.thumbnailPath,
                        mediaType = MediaType.VIDEO,
                        contentDescription = video.title,
                        modifier = Modifier
                            .size(width = 76.dp, height = 46.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "时长 ${formatDuration(video.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            OutlinedTextField(
                value = outputName,
                onValueChange = { outputName = it },
                singleLine = true,
                enabled = !state.isRunning,
                label = { Text(stringResource(R.string.converter_output_name)) },
                suffix = { Text(".mp3") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("converter_filename_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.converter_bitrate),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    bitrates.forEach { kbps ->
                        FilterChip(
                            selected = bitrate == kbps,
                            enabled = !state.isRunning,
                            onClick = { bitrate = kbps },
                            label = { Text("$kbps kbps") }
                        )
                    }
                }
            }

            if (state.isRunning) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = state.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = LuminousCyan
                    )
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = LuminousCyan
                    )
                    FilledTonalButton(
                        onClick = onCancelConvert,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            } else if (state.result != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = LuminousCyan)
                            Text(
                                text = state.statusText,
                                style = MaterialTheme.typography.titleSmall,
                                color = LuminousCyan
                            )
                        }
                        state.resultMediaItem?.let { mp3Item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onPlayConvertedMp3(mp3Item) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("立即播放")
                                }
                                FilledTonalButton(
                                    onClick = { onTrimConvertedMp3(mp3Item) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("截取铃声")
                                }
                            }
                        }
                    }
                }
            } else {
                if (state.errorMessage != null) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = { onStartConvert(outputName, bitrate) },
                    enabled = outputName.trim().isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_video_to_mp3_btn")
                ) {
                    Text(stringResource(R.string.action_start_convert))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Mp3RingtoneTrimmerSheet(
    audio: MediaItemEntity,
    state: TrimmerUiState,
    audioEngine: AudioProcessingEngine,
    onDismiss: () -> Unit,
    onStartPreview: (startMs: Long, endMs: Long) -> Unit,
    onStopPreview: () -> Unit,
    onExecuteTrim: (clipName: String, startMs: Long, endMs: Long, target: RingtoneTarget) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val totalMs = audio.durationMs.coerceAtLeast(5_000L)
    val defaultEndMs = minOf(totalMs, 30_000L).coerceAtLeast(1_000L)

    var range by remember(audio.uri, totalMs) { mutableStateOf(0f..defaultEndMs.toFloat()) }
    var clipName by remember(audio.uri) { mutableStateOf("${audio.title}_铃声") }
    var selectedTarget by remember { mutableStateOf(RingtoneTarget.RINGTONE) }
    var canWriteSettings by remember { mutableStateOf(audioEngine.canWriteSystemSettings()) }

    // Re-check WRITE_SETTINGS permission whenever returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canWriteSettings = audioEngine.canWriteSystemSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onStopPreview()
        }
    }

    LaunchedEffect(audio.uri) {
        canWriteSettings = audioEngine.canWriteSystemSettings()
    }

    val startMs = range.start.toLong().coerceIn(0L, totalMs)
    val endMs = range.endInclusive.toLong().coerceIn(startMs + 500L, totalMs)
    val clipDurationMs = (endMs - startMs).coerceAtLeast(0L)
    val needsWritePermission = selectedTarget.ringtoneManagerType != null && !canWriteSettings

    ModalBottomSheet(
        onDismissRequest = {
            if (!state.isProcessing) {
                onStopPreview()
                onDismiss()
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("mp3_ringtone_trimmer_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = CinemaAmber)
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.trimmer_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = audio.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Visual Waveform Timeline with Active Selection Window
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val startFrac = (startMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    val endFrac = (endMs.toFloat() / totalMs.toFloat()).coerceIn(startFrac, 1f)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                    ) {
                        val peaks = state.waveformPeaks
                        val count = peaks.size.coerceAtLeast(1)
                        val gap = 2.5.dp.toPx()
                        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                        val centerY = size.height / 2f

                        // Highlight selected range window
                        val selLeft = size.width * startFrac
                        val selWidth = (size.width * (endFrac - startFrac)).coerceAtLeast(4f)
                        drawRoundRect(
                            color = LuminousCyan.copy(alpha = 0.14f),
                            topLeft = Offset(selLeft, 0f),
                            size = Size(selWidth, size.height),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )

                        for (i in 0 until count) {
                            val frac = i.toFloat() / count.toFloat()
                            val inSelection = frac in startFrac..endFrac
                            val h = (peaks[i] * size.height * 0.85f).coerceAtLeast(6f)
                            val x = i * (barW + gap)
                            drawRoundRect(
                                color = if (inSelection) LuminousCyan else SlateMutedText.copy(alpha = 0.45f),
                                topLeft = Offset(x, centerY - h / 2f),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                        }
                    }

                    RangeSlider(
                        value = range,
                        onValueChange = { updated ->
                            if (updated.endInclusive - updated.start >= 500f) {
                                range = updated
                            }
                        },
                        valueRange = 0f..totalMs.toFloat(),
                        enabled = !state.isProcessing,
                        colors = SliderDefaults.colors(
                            thumbColor = CinemaAmber,
                            activeTrackColor = LuminousCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trimmer_range_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("起点 ${formatDuration(startMs)}", style = MaterialTheme.typography.labelMedium, color = LuminousCyan)
                        Text("截取 ${formatDuration(clipDurationMs)}", style = MaterialTheme.typography.labelMedium, color = CinemaAmber)
                        Text("终点 ${formatDuration(endMs)}", style = MaterialTheme.typography.labelMedium, color = LuminousCyan)
                    }
                }
            }

            // Preview Clip Button
            FilledTonalButton(
                onClick = {
                    if (state.isPreviewing) onStopPreview() else onStartPreview(startMs, endMs)
                },
                enabled = !state.isProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("trimmer_preview_btn")
            ) {
                Icon(
                    if (state.isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (state.isPreviewing) CinemaAmber else LuminousCyan
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (state.isPreviewing) stringResource(R.string.action_stop_preview) else stringResource(R.string.action_preview_clip)
                )
            }

            OutlinedTextField(
                value = clipName,
                onValueChange = { clipName = it },
                singleLine = true,
                enabled = !state.isProcessing,
                label = { Text(stringResource(R.string.trimmer_clip_name)) },
                suffix = { Text(".mp3") },
                modifier = Modifier.fillMaxWidth()
            )

            // Target selection (Phone Ringtone / Notification / Alarm / MP3 Only)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RingtoneTarget.entries) { target ->
                    FilterChip(
                        selected = selectedTarget == target,
                        enabled = !state.isProcessing,
                        onClick = { selectedTarget = target },
                        label = { Text(target.label) },
                        modifier = Modifier.testTag("ringtone_target_${target.name.lowercase()}")
                    )
                }
            }

            if (needsWritePermission) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ringtone_perm_needed),
                            style = MaterialTheme.typography.bodySmall,
                            color = CinemaAmber,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { context.startActivity(audioEngine.buildWriteSettingsIntent()) },
                            modifier = Modifier.testTag("grant_write_settings_btn")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_grant_write_settings))
                        }
                    }
                }
            }

            if (state.isProcessing) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.statusText, style = MaterialTheme.typography.bodySmall, color = LuminousCyan)
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = CinemaAmber
                    )
                }
            } else {
                if (state.errorMessage != null) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (state.result != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.statusText,
                            style = MaterialTheme.typography.titleSmall,
                            color = LuminousCyan,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Button(
                    onClick = { onExecuteTrim(clipName, startMs, endMs, selectedTarget) },
                    enabled = clipName.trim().isNotEmpty() && clipDurationMs >= 500L,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("confirm_trim_ringtone_btn")
                ) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (selectedTarget == RingtoneTarget.MUSIC_ONLY) {
                            stringResource(R.string.action_save_mp3_only)
                        } else {
                            "截取并${selectedTarget.label}"
                        }
                    )
                }
            }
        }
    }
}
