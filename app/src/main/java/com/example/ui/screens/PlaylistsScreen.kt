package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.PlaylistWithSummary
import com.example.ui.components.AudioTrackRow
import com.example.ui.components.MediaArtwork
import com.example.ui.components.PlaylistNameDialog
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.LuminousCyan
import com.example.ui.viewmodel.LibraryUiState
import kotlinx.coroutines.flow.Flow

sealed interface PlaylistDetailTarget {
    data object Favorites : PlaylistDetailTarget
    data class Custom(val id: Long, val name: String) : PlaylistDetailTarget
}

@Composable
fun PlaylistsScreen(
    libraryState: LibraryUiState,
    currentMediaUri: String?,
    activeDetail: PlaylistDetailTarget?,
    onOpenDetail: (PlaylistDetailTarget?) -> Unit,
    observePlaylistItems: (Long) -> Flow<List<MediaItemEntity>>,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long, String) -> Unit,
    onRemoveFromPlaylist: (Long, MediaItemEntity) -> Unit,
    onPlayQueue: (List<MediaItemEntity>, Int) -> Unit,
    onShufflePlay: (List<MediaItemEntity>) -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onAddToPlaylist: (MediaItemEntity) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistWithSummary?>(null) }

    if (activeDetail != null) {
        BackHandler { onOpenDetail(null) }
        val detailItems: List<MediaItemEntity> = when (activeDetail) {
            is PlaylistDetailTarget.Favorites -> libraryState.favorites
            is PlaylistDetailTarget.Custom -> {
                val flow = remember(activeDetail.id) { observePlaylistItems(activeDetail.id) }
                flow.collectAsStateWithLifecycle(initialValue = emptyList()).value
            }
        }
        val title = when (activeDetail) {
            is PlaylistDetailTarget.Favorites -> stringResource(R.string.favorites_title)
            is PlaylistDetailTarget.Custom -> activeDetail.name
        }

        PlaylistDetailView(
            title = title,
            items = detailItems,
            currentMediaUri = currentMediaUri,
            isFavorites = activeDetail is PlaylistDetailTarget.Favorites,
            onBack = { onOpenDetail(null) },
            onPlayQueue = onPlayQueue,
            onShufflePlay = onShufflePlay,
            onToggleFavorite = onToggleFavorite,
            onAddToPlaylist = onAddToPlaylist,
            onRemoveItem = if (activeDetail is PlaylistDetailTarget.Custom) {
                { media -> onRemoveFromPlaylist(activeDetail.id, media) }
            } else null,
            contentBottomPadding = contentBottomPadding,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("playlists_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "playlists_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.nav_playlists),
                    style = MaterialTheme.typography.headlineMedium
                )
                FilledTonalButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("create_playlist_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("新建片单")
                }
            }
        }

        // Favorites Hero Card
        item(key = "favorites_card") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onOpenDetail(PlaylistDetailTarget.Favorites) }
                    .testTag("favorites_playlist_card"),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.45f)),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    CinemaAmber.copy(alpha = 0.16f),
                                    MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        )
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CinemaAmber.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = CinemaAmber,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.favorites_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${libraryState.favorites.size} 项已收藏的音乐与视频",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "custom_playlists_heading") {
            Text(
                text = stringResource(R.string.playlists_section_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (libraryState.playlists.isEmpty()) {
            item(key = "playlists_empty") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = LuminousCyan,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "创建你的主题歌单或片单",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "可将喜欢的无损音乐与电影混排整理，随时一键播放。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(libraryState.playlists, key = { it.playlist.id }) { summary ->
                PlaylistSummaryCard(
                    summary = summary,
                    onClick = {
                        onOpenDetail(PlaylistDetailTarget.Custom(summary.playlist.id, summary.playlist.name))
                    },
                    onRename = { renameTarget = summary },
                    onDelete = { onDeletePlaylist(summary.playlist.id, summary.playlist.name) }
                )
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.action_create_playlist),
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = stringResource(R.string.action_rename),
            initialValue = target.playlist.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                onRenamePlaylist(target.playlist.id, name)
                renameTarget = null
            }
        )
    }
}

@Composable
private fun PlaylistSummaryCard(
    summary: PlaylistWithSummary,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("playlist_card_${summary.playlist.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaArtwork(
                thumbnailPath = summary.coverPath,
                mediaType = MediaType.AUDIO,
                contentDescription = summary.playlist.name,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${summary.itemCount} 个媒体项目",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete)) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistDetailView(
    title: String,
    items: List<MediaItemEntity>,
    currentMediaUri: String?,
    isFavorites: Boolean,
    onBack: () -> Unit,
    onPlayQueue: (List<MediaItemEntity>, Int) -> Unit,
    onShufflePlay: (List<MediaItemEntity>) -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onAddToPlaylist: (MediaItemEntity) -> Unit,
    onRemoveItem: ((MediaItemEntity) -> Unit)?,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("playlist_detail_view"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = contentBottomPadding + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "detail_top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("playlist_detail_back")) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (isFavorites) CinemaAmber else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${items.size} 个媒体项目",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (items.isNotEmpty()) {
            item(key = "detail_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlayQueue(items, 0) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_play_all))
                    }
                    FilledTonalButton(
                        onClick = { onShufflePlay(items) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_shuffle_all))
                    }
                }
            }

            itemsIndexed(items, key = { _, it -> it.uri }) { index, media ->
                AudioTrackRow(
                    item = media,
                    isCurrentlyPlaying = media.uri == currentMediaUri,
                    onClick = { onPlayQueue(items, index) },
                    onToggleFavorite = { onToggleFavorite(media) },
                    onAddToPlaylist = { onAddToPlaylist(media) },
                    onRemove = onRemoveItem?.let { fn -> { fn(media) } },
                    removeLabel = stringResource(R.string.action_remove_from_playlist)
                )
            }
        } else {
            item(key = "detail_empty") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.playlist_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        }
    }
}
