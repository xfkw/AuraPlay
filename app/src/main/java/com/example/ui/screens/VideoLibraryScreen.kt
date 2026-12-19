package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.ui.components.VideoGridCard
import com.example.ui.theme.LuminousCyan
import com.example.ui.viewmodel.LibraryUiState
import com.example.ui.viewmodel.VideoSortOrder

@Composable
fun VideoLibraryScreen(
    libraryState: LibraryUiState,
    currentMediaUri: String?,
    onSearchChange: (String) -> Unit,
    onSortChange: (VideoSortOrder) -> Unit,
    onFolderFilterChange: (String?) -> Unit,
    onImportVideo: () -> Unit,
    onImportFolder: () -> Unit,
    onManualScan: () -> Unit,
    onPlayQueue: (List<MediaItemEntity>, Int) -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onAddToPlaylist: (MediaItemEntity) -> Unit,
    onConvertToMp3: (MediaItemEntity) -> Unit,
    onRemoveMedia: (MediaItemEntity) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val videoFolders = remember(libraryState.allMedia) {
        libraryState.allMedia
            .filter { it.mediaType == com.example.data.local.MediaType.VIDEO }
            .map { it.folderName }
            .distinct()
            .sorted()
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 166.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("video_library_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 20.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "video_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.nav_video),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "共 ${libraryState.videos.size} 部本地视频",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onManualScan,
                        modifier = Modifier.testTag("video_manual_scan_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "手动扫描本地视频",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onImportFolder,
                        modifier = Modifier.testTag("video_import_folder_btn")
                    ) {
                        Icon(
                            Icons.Rounded.CreateNewFolder,
                            contentDescription = stringResource(R.string.action_import_folder),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onImportVideo,
                        modifier = Modifier.testTag("video_import_file_btn")
                    ) {
                        Icon(
                            Icons.Rounded.VideoLibrary,
                            contentDescription = stringResource(R.string.action_import_video),
                            tint = LuminousCyan
                        )
                    }
                }
            }
        }

        item(key = "video_search", span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = libraryState.searchQuery,
                onValueChange = onSearchChange,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (libraryState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                        }
                    }
                },
                shape = MaterialTheme.shapes.large,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = LuminousCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item(key = "video_sort_and_folders", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VideoSortOrder.entries) { order ->
                        FilterChip(
                            selected = libraryState.videoSort == order,
                            onClick = { onSortChange(order) },
                            label = { Text(order.label) }
                        )
                    }
                }
                if (videoFolders.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = libraryState.selectedFolderFilter == null,
                                onClick = { onFolderFilterChange(null) },
                                label = { Text("全部目录") }
                            )
                        }
                        items(videoFolders) { folder ->
                            FilterChip(
                                selected = libraryState.selectedFolderFilter == folder,
                                onClick = { onFolderFilterChange(folder) },
                                label = { Text(folder) }
                            )
                        }
                    }
                }
            }
        }

        if (libraryState.videos.isEmpty()) {
            item(key = "video_empty", span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = LuminousCyan,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_video_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.empty_video_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onImportVideo, modifier = Modifier.height(48.dp)) {
                                Text(stringResource(R.string.action_import_video))
                            }
                            FilledTonalButton(onClick = onImportFolder, modifier = Modifier.height(48.dp)) {
                                Text(stringResource(R.string.action_import_folder))
                            }
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = libraryState.videos,
                key = { _, it -> it.uri }
            ) { index, video ->
                VideoGridCard(
                    item = video,
                    isCurrentlyPlaying = video.uri == currentMediaUri,
                    onClick = { onPlayQueue(libraryState.videos, index) },
                    onAddToPlaylist = { onAddToPlaylist(video) },
                    onToggleFavorite = { onToggleFavorite(video) },
                    onConvertToMp3 = { onConvertToMp3(video) },
                    onRemove = { onRemoveMedia(video) }
                )
            }
        }
    }
}
