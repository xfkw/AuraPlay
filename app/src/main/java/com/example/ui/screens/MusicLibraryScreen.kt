package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.ui.components.AudioTrackRow
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.LuminousCyan
import com.example.ui.viewmodel.LibraryUiState
import com.example.ui.viewmodel.MusicFilterTab

@Composable
fun MusicLibraryScreen(
    libraryState: LibraryUiState,
    currentMediaUri: String?,
    onSearchChange: (String) -> Unit,
    onFilterChange: (MusicFilterTab) -> Unit,
    onImportMusic: () -> Unit,
    onImportFolder: () -> Unit,
    onManualScan: () -> Unit,
    onPlayQueue: (List<MediaItemEntity>, Int) -> Unit,
    onShufflePlay: (List<MediaItemEntity>) -> Unit,
    onToggleFavorite: (MediaItemEntity) -> Unit,
    onAddToPlaylist: (MediaItemEntity) -> Unit,
    onTrimRingtone: (MediaItemEntity) -> Unit,
    onRemoveMedia: (MediaItemEntity) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    var selectedGroupName by remember(libraryState.musicFilter) { mutableStateOf<String?>(null) }

    val groupedMap: Map<String, List<MediaItemEntity>> = remember(libraryState.music, libraryState.musicFilter) {
        when (libraryState.musicFilter) {
            MusicFilterTab.ALL -> emptyMap()
            MusicFilterTab.ARTISTS -> libraryState.music.groupBy { it.artist.ifBlank { "未知歌手" } }
            MusicFilterTab.ALBUMS -> libraryState.music.groupBy { it.album.ifBlank { "默认专辑" } }
            MusicFilterTab.FOLDERS -> libraryState.music.groupBy { it.folderName.ifBlank { "导入音乐" } }
        }
    }

    val displayedTracks = remember(libraryState.music, libraryState.musicFilter, selectedGroupName, groupedMap) {
        if (libraryState.musicFilter == MusicFilterTab.ALL) {
            libraryState.music
        } else if (selectedGroupName != null) {
            groupedMap[selectedGroupName].orEmpty()
        } else {
            emptyList()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("music_library_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "music_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.nav_music),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "共 ${libraryState.music.size} 首本地音频",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onManualScan,
                        modifier = Modifier.testTag("music_manual_scan_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "手动扫描本地音乐",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onImportFolder,
                        modifier = Modifier.testTag("music_import_folder_btn")
                    ) {
                        Icon(
                            Icons.Rounded.CreateNewFolder,
                            contentDescription = stringResource(R.string.action_import_folder),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onImportMusic,
                        modifier = Modifier.testTag("music_import_file_btn")
                    ) {
                        Icon(
                            Icons.Rounded.AudioFile,
                            contentDescription = stringResource(R.string.action_import_music),
                            tint = LuminousCyan
                        )
                    }
                }
            }
        }

        item(key = "music_search") {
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_search_input")
            )
        }

        item(key = "music_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MusicFilterTab.entries) { tab ->
                    FilterChip(
                        selected = libraryState.musicFilter == tab,
                        onClick = {
                            selectedGroupName = null
                            onFilterChange(tab)
                        },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("music_filter_${tab.name.lowercase()}")
                    )
                }
            }
        }

        if (libraryState.music.isEmpty()) {
            item(key = "music_empty") {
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
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = LuminousCyan,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_music_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.empty_music_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onImportMusic, modifier = Modifier.height(48.dp)) {
                                Text(stringResource(R.string.action_import_music))
                            }
                            FilledTonalButton(onClick = onImportFolder, modifier = Modifier.height(48.dp)) {
                                Text(stringResource(R.string.action_import_folder))
                            }
                        }
                    }
                }
            }
        } else if (libraryState.musicFilter != MusicFilterTab.ALL && selectedGroupName == null) {
            val groupEntries = groupedMap.entries.sortedByDescending { it.value.size }
            items(groupEntries, key = { it.key }) { (groupName, tracks) ->
                val icon = when (libraryState.musicFilter) {
                    MusicFilterTab.ARTISTS -> Icons.Rounded.Person
                    MusicFilterTab.ALBUMS -> Icons.Rounded.Album
                    MusicFilterTab.FOLDERS -> Icons.Rounded.Folder
                    MusicFilterTab.ALL -> Icons.Rounded.MusicNote
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { selectedGroupName = groupName },
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (libraryState.musicFilter == MusicFilterTab.FOLDERS) CinemaAmber else LuminousCyan
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(groupName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${tracks.size} 首歌曲",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            if (selectedGroupName != null) {
                item(key = "group_back_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedGroupName = null }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Text(
                            text = selectedGroupName.orEmpty(),
                            style = MaterialTheme.typography.titleLarge,
                            color = LuminousCyan
                        )
                    }
                }
            }

            item(key = "music_play_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onPlayQueue(displayedTracks, 0) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("music_play_all_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_play_all))
                    }
                    FilledTonalButton(
                        onClick = { onShufflePlay(displayedTracks) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("music_shuffle_all_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_shuffle_all))
                    }
                }
            }

            itemsIndexed(
                items = displayedTracks,
                key = { _, it -> it.uri }
            ) { index, track ->
                AudioTrackRow(
                    item = track,
                    isCurrentlyPlaying = track.uri == currentMediaUri,
                    onClick = { onPlayQueue(displayedTracks, index) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onTrimRingtone = { onTrimRingtone(track) },
                    onRemove = { onRemoveMedia(track) }
                )
            }
        }
    }
}
