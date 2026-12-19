package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.ui.components.AudioTrackRow
import com.example.ui.components.EmptyCinemaHero
import com.example.ui.components.MediaArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaViolet
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.ObsidianBackground
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun HomeScreen(
    libraryState: LibraryUiState,
    currentMediaUri: String?,
    onImportFolder: () -> Unit,
    onImportMusic: () -> Unit,
    onImportVideo: () -> Unit,
    onManualScan: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenCloudAccount: () -> Unit,
    onOpenAboutSheet: () -> Unit = {},
    hasUpdateAvailable: Boolean = false,
    isCloudSignedIn: Boolean = true,
    onOpenFoldersSheet: () -> Unit,
    onOpenEqualizerSheet: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenCarModePreview: () -> Unit,
    onOpenFavorites: () -> Unit,
    onPlayQueue: (List<MediaItemEntity>, Int) -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onAddToPlaylist: (MediaItemEntity) -> Unit,
    onTrimRingtone: (MediaItemEntity) -> Unit,
    onRemoveMedia: (MediaItemEntity) -> Unit,
    contentBottomPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    var importMenuExpanded by remember { mutableStateOf(false) }
    val primaryAccent = MaterialTheme.colorScheme.primary

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        primaryAccent.copy(alpha = 0.25f),
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.20f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = primaryAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenAiAssistant,
                        modifier = Modifier.testTag("home_ai_assistant_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Gemini AI 音乐助手",
                            tint = CinemaAmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenCloudAccount,
                        modifier = Modifier.testTag("home_cloud_account_button")
                    ) {
                        Icon(
                            imageVector = if (isCloudSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.PhoneAndroid,
                            contentDescription = if (isCloudSignedIn) "Google 云端同步与账号" else "本地模式 · 点击切换登录",
                            tint = if (isCloudSignedIn) LuminousCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenCarModePreview,
                        modifier = Modifier.testTag("home_car_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = "车机模式",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenThemePicker,
                        modifier = Modifier.testTag("home_theme_picker_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = "切换主题风格",
                            tint = primaryAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { importMenuExpanded = true },
                            modifier = Modifier.testTag("home_import_menu_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.home_quick_import),
                                        tint = primaryAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    if (hasUpdateAvailable) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(LuminousCyan)
                                        )
                                    }
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = importMenuExpanded,
                            onDismissRequest = { importMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("手动扫描本地媒体") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    importMenuExpanded = false
                                    onManualScan()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_import_folder)) },
                                leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null) },
                                onClick = {
                                    importMenuExpanded = false
                                    onImportFolder()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_import_music)) },
                                leadingIcon = { Icon(Icons.Rounded.AudioFile, contentDescription = null) },
                                onClick = {
                                    importMenuExpanded = false
                                    onImportMusic()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_import_video)) },
                                leadingIcon = { Icon(Icons.Rounded.VideoLibrary, contentDescription = null) },
                                onClick = {
                                    importMenuExpanded = false
                                    onImportVideo()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("关于软件 · 声明与检查更新") },
                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                onClick = {
                                    importMenuExpanded = false
                                    onOpenAboutSheet()
                                }
                            )
                        }
                    }
                }
            }
        }

        if (hasUpdateAvailable) {
            item(key = "top_update_banner") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable(onClick = onOpenAboutSheet)
                        .testTag("home_top_update_banner"),
                    shape = MaterialTheme.shapes.large,
                    color = LuminousCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = LuminousCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "检测到新版本可用",
                                style = MaterialTheme.typography.titleSmall,
                                color = LuminousCyan
                            )
                            Text(
                                text = "点击前往查看更新说明并下载最新安装包",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = LuminousCyan.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "去更新",
                                style = MaterialTheme.typography.labelSmall,
                                color = LuminousCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        if (libraryState.isScanning) {
            item(key = "scanning_banner") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.scanning_in_progress)} 已发现 ${libraryState.scannedCount} 个文件",
                            style = MaterialTheme.typography.titleSmall,
                            color = LuminousCyan
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape),
                            color = LuminousCyan
                        )
                    }
                }
            }
        }

        if (libraryState.allMedia.isEmpty()) {
            item(key = "empty_hero") {
                EmptyCinemaHero(
                    onImportFolder = onImportFolder,
                    onImportMusic = onImportMusic,
                    onImportVideo = onImportVideo
                )
            }
        } else {
            // Continue Playing Hero
            val continueItem = libraryState.recentlyPlayed.firstOrNull() ?: libraryState.allMedia.first()
            item(key = "continue_hero") {
                ContinuePlayingHeroCard(
                    item = continueItem,
                    onPlay = {
                        val queue = if (continueItem.mediaType == MediaType.VIDEO) {
                            libraryState.videos.ifEmpty { listOf(continueItem) }
                        } else {
                            libraryState.music.ifEmpty { listOf(continueItem) }
                        }
                        val idx = queue.indexOfFirst { it.uri == continueItem.uri }.coerceAtLeast(0)
                        onPlayQueue(queue, idx)
                    }
                )
            }

            // Quick Actions Grid (2x2)
            item(key = "quick_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionTile(
                            title = stringResource(R.string.home_quick_favorites),
                            subtitle = "${libraryState.favorites.size} 项收藏",
                            icon = Icons.Rounded.Favorite,
                            accent = CinemaAmber,
                            onClick = onOpenFavorites,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_favorites_tile")
                        )
                        QuickActionTile(
                            title = stringResource(R.string.home_quick_folders),
                            subtitle = "${libraryState.folders.size} 个本地目录",
                            icon = Icons.Rounded.Folder,
                            accent = LuminousCyan,
                            onClick = onOpenFoldersSheet,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_folders_tile")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionTile(
                            title = stringResource(R.string.home_quick_equalizer),
                            subtitle = "影院声学调节",
                            icon = Icons.Rounded.Equalizer,
                            accent = CinemaViolet,
                            onClick = onOpenEqualizerSheet,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_equalizer_tile")
                        )
                        QuickActionTile(
                            title = "手动扫描本地",
                            subtitle = if (libraryState.isScanning) "正在扫描中…" else "点击刷新曲库",
                            icon = Icons.Rounded.Refresh,
                            accent = LuminousCyan,
                            onClick = onManualScan,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_manual_scan_tile")
                        )
                    }
                }
            }

            // Recent Videos Horizontal Gallery
            if (libraryState.videos.isNotEmpty()) {
                item(key = "recent_videos_header") {
                    Text(
                        text = stringResource(R.string.home_recent_videos),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                item(key = "recent_videos_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = libraryState.videos.take(8),
                            key = { _, it -> it.uri }
                        ) { index, video ->
                            CompactVideoBannerCard(
                                item = video,
                                isPlaying = video.uri == currentMediaUri,
                                onClick = { onPlayQueue(libraryState.videos, index) }
                            )
                        }
                    }
                }
            }

            // Recent Music List
            if (libraryState.music.isNotEmpty()) {
                item(key = "recent_music_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_recent_music),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${libraryState.music.size} 首",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                itemsIndexed(
                    items = libraryState.music.take(10),
                    key = { _, it -> "home_music_${it.uri}" }
                ) { index, track ->
                    AudioTrackRow(
                        item = track,
                        isCurrentlyPlaying = track.uri == currentMediaUri,
                        onClick = { onPlayQueue(libraryState.music, index) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onTrimRingtone = { onTrimRingtone(track) },
                        onRemove = { onRemoveMedia(track) }
                    )
                }
            }
        }

        // Software Statement, GitHub Repo & Online Update Entry Card
        item(key = "about_footer_card") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onOpenAboutSheet)
                    .testTag("home_about_update_card"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (hasUpdateAvailable) LuminousCyan.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(LuminousCyan.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = LuminousCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "关于软件 · 声明与在线更新",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "开源免责声明 · GitHub 仓库 · 检查最新版本",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasUpdateAvailable) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = LuminousCyan.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "可更新",
                                style = MaterialTheme.typography.labelSmall,
                                color = LuminousCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinuePlayingHeroCard(
    item: MediaItemEntity,
    onPlay: () -> Unit
) {
    val progress = if (item.durationMs > 0L && item.lastPositionMs > 0L) {
        (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onPlay)
            .testTag("continue_playing_hero"),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            MediaArtwork(
                thumbnailPath = item.thumbnailPath,
                mediaType = item.mediaType,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                ObsidianBackground.copy(alpha = 0.92f),
                                ObsidianBackground.copy(alpha = 0.62f),
                                ObsidianBackground.copy(alpha = 0.25f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.22f),
                    border = BorderStroke(0.5.dp, accent.copy(alpha = 0.60f))
                ) {
                    Text(
                        text = if (item.lastPlayedAt > 0L) {
                            "${stringResource(R.string.home_continue_playing)} • ${if (item.mediaType == MediaType.VIDEO) "视频" else "音乐"}"
                        } else {
                            "推荐播放 • ${if (item.mediaType == MediaType.VIDEO) "视频" else "音乐"}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (item.lastPositionMs > 0L) {
                                "已播 ${formatDuration(item.lastPositionMs)} / ${formatDuration(item.durationMs)}"
                            } else {
                                "${item.artist} • ${formatDuration(item.durationMs)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = accent,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
            if (progress > 0.01f) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter),
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.16f)
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactVideoBannerCard(
    item: MediaItemEntity,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(210.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isPlaying) LuminousCyan.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                MediaArtwork(
                    thumbnailPath = item.thumbnailPath,
                    mediaType = MediaType.VIDEO,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = ObsidianBackground.copy(alpha = 0.82f)
                ) {
                    Text(
                        text = formatDuration(item.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isPlaying) LuminousCyan else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}
