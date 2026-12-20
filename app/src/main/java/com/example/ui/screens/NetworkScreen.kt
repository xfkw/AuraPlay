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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import com.example.R
import com.example.data.local.CustomAudioSourceEntity
import com.example.data.local.InstalledPluginEntity
import com.example.data.local.MediaType
import com.example.data.local.NetworkProtocol
import com.example.data.local.NetworkServerEntity
import com.example.data.local.ThirdPartySourceType
import com.example.data.network.RemoteEntry
import com.example.data.network.ThirdPartyTrack
import com.example.ui.components.MediaArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaViolet
import com.example.ui.theme.LuminousCyan
import com.example.ui.viewmodel.NetworkBrowserState
import com.example.ui.viewmodel.ThirdPartyBrowserState
import java.util.Locale

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}

@Composable
fun NetworkScreen(
    servers: List<NetworkServerEntity>,
    browserState: NetworkBrowserState,
    customSources: List<CustomAudioSourceEntity>,
    thirdPartyState: ThirdPartyBrowserState,
    installedPlugins: List<InstalledPluginEntity>,
    isImportingPlugin: Boolean,
    onOpenServer: (NetworkServerEntity) -> Unit,
    onNavigateUp: () -> Boolean,
    onOpenDirectory: (RemoteEntry) -> Unit,
    onRefreshDirectory: () -> Unit,
    onPlayRemoteEntry: (RemoteEntry) -> Unit,
    onSaveServer: (
        id: Long,
        name: String,
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        password: String,
        keepExistingPwd: Boolean
    ) -> Unit,
    onTestConnection: (
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        password: String
    ) -> Unit,
    onClearTestMessage: () -> Unit,
    onDeleteServer: (NetworkServerEntity) -> Unit,
    onOpenCustomSource: (CustomAudioSourceEntity) -> Unit,
    onCloseCustomSource: () -> Unit,
    onUpdateCustomSourceQuery: (String) -> Unit,
    onSearchCustomSource: (String) -> Unit,
    onRefreshCustomSource: () -> Unit,
    onPlayThirdPartyTrack: (ThirdPartyTrack) -> Unit,
    onSaveCustomSource: (
        id: Long,
        name: String,
        sourceType: ThirdPartySourceType,
        endpointUrl: String,
        headerName: String,
        headerValue: String,
        keepExistingHeaderIfBlank: Boolean,
        playUrlTemplate: String,
        lyricUrlTemplate: String
    ) -> Unit,
    onDeleteCustomSource: (CustomAudioSourceEntity) -> Unit,
    onImportPluginUrl: (String) -> Unit,
    onImportPluginFile: () -> Unit,
    onTogglePlugin: (String, Boolean) -> Unit,
    onDeletePlugin: (InstalledPluginEntity) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    var activeSegment by remember { mutableIntStateOf(0) } // 0 = 第三方音源, 1 = 插件协议, 2 = WebDAV/SMB
    var showServerEditor by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<NetworkServerEntity?>(null) }
    var showSourceEditor by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<CustomAudioSourceEntity?>(null) }
    var pluginUrlInput by remember { mutableStateOf("") }

    val activeServer = browserState.activeServer
    if (activeServer != null) {
        BackHandler { onNavigateUp() }
        RemoteDirectoryBrowser(
            server = activeServer,
            browserState = browserState,
            onNavigateUp = { onNavigateUp() },
            onRefresh = onRefreshDirectory,
            onOpenDirectory = onOpenDirectory,
            onPlayEntry = onPlayRemoteEntry,
            contentBottomPadding = contentBottomPadding,
            modifier = modifier
        )
        return
    }

    val activeThirdParty = thirdPartyState.activeSource
    if (activeThirdParty != null) {
        BackHandler { onCloseCustomSource() }
        ThirdPartyTrackBrowser(
            source = activeThirdParty,
            state = thirdPartyState,
            onBack = onCloseCustomSource,
            onQueryChange = onUpdateCustomSourceQuery,
            onSearch = onSearchCustomSource,
            onRefresh = onRefreshCustomSource,
            onPlayTrack = onPlayThirdPartyTrack,
            contentBottomPadding = contentBottomPadding,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("network_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "network_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (activeSegment) {
                            0 -> "音源与在线电台"
                            1 -> "LX / MusicFree / MoeKoe 协议"
                            else -> stringResource(R.string.network_title)
                        },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = when (activeSegment) {
                            0 -> "内置公开电台源，支持 JSON / M3U / LX / MusicFree 接口"
                            1 -> "支持声明式 LX、MusicFree (plugins.json) 与 MoeKoe 清单"
                            else -> stringResource(R.string.network_subtitle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeSegment != 1) {
                    FilledTonalButton(
                        onClick = {
                            if (activeSegment == 2) {
                                editingServer = null
                                onClearTestMessage()
                                showServerEditor = true
                            } else {
                                editingSource = null
                                showSourceEditor = true
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag(if (activeSegment == 2) "add_network_server_btn" else "add_third_party_source_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("添加")
                    }
                }
            }
        }

        // Apple-style 3-Tab Segmented Switcher
        item(key = "network_segment_switcher") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentTabButton(
                        label = "音源 (${customSources.size})",
                        selected = activeSegment == 0,
                        onClick = { activeSegment = 0 },
                        tag = "segment_third_party_tab",
                        modifier = Modifier.weight(1f)
                    )
                    SegmentTabButton(
                        label = "插件 (${installedPlugins.size})",
                        selected = activeSegment == 1,
                        onClick = { activeSegment = 1 },
                        tag = "segment_plugins_tab",
                        modifier = Modifier.weight(1f)
                    )
                    SegmentTabButton(
                        label = "媒体库 (${servers.size})",
                        selected = activeSegment == 2,
                        onClick = { activeSegment = 2 },
                        tag = "segment_nas_tab",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        when (activeSegment) {
            0 -> {
                if (customSources.isEmpty()) {
                    item(key = "third_party_empty") {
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
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(Icons.Rounded.Podcasts, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
                                    Icon(Icons.Rounded.Radio, contentDescription = null, tint = LuminousCyan, modifier = Modifier.size(38.dp))
                                }
                                Text(
                                    text = "接入你的第三方音源",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "支持内置公开电台、自定义 JSON 曲库接口（{query}）、M3U 歌单与 LX / MusicFree / MoeKoe 声明式协议。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = {
                                        editingSource = null
                                        showSourceEditor = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("empty_add_source_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("添加第三方音源")
                                }
                            }
                        }
                    }
                } else {
                    items(customSources, key = { "src_${it.id}" }) { source ->
                        CustomSourceCard(
                            source = source,
                            onClick = { onOpenCustomSource(source) },
                            onEdit = {
                                editingSource = source
                                showSourceEditor = true
                            },
                            onDelete = { onDeleteCustomSource(source) }
                        )
                    }
                }
            }
            1 -> {
                item(key = "plugin_import_panel") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Extension, contentDescription = null, tint = CinemaViolet)
                                Text("导入声明式插件清单", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "支持导入 LX 声明式 JSON 清单、MusicFree 声明式插件/plugins.json 订阅，以及 MoeKoe manifest.json / .zip 包（采用安全声明式端点在线播放，不执行远端 .js 脚本或侵权破解源）。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = pluginUrlInput,
                                onValueChange = { pluginUrlInput = it },
                                singleLine = true,
                                label = { Text("清单/订阅链接（https://.../plugins.json 或 manifest.json）") },
                                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("plugin_url_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onImportPluginUrl(pluginUrlInput)
                                        pluginUrlInput = ""
                                    },
                                    enabled = !isImportingPlugin && pluginUrlInput.trim().startsWith("http", ignoreCase = true),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("import_plugin_url_btn")
                                ) {
                                    if (isImportingPlugin) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text("从链接导入")
                                    }
                                }
                                OutlinedButton(
                                    onClick = onImportPluginFile,
                                    enabled = !isImportingPlugin,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("import_plugin_file_btn")
                                ) {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("导入 .json/.zip")
                                }
                            }
                        }
                    }
                }

                if (installedPlugins.isEmpty()) {
                    item(key = "plugin_empty_hint") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("尚未安装自定义清单插件", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "支持的声明式 JSON 清单字段示例：\n• LX 声明式: name, version, sources[{name, searchUrl, playUrl, lyricUrl}]\n• MusicFree 声明式: platform, version, searchUrl, mediaSourceUrl, lyricUrl（或 plugins.json 订阅数组）\n• MoeKoe: plugin_id, name, version, audio_sources[{name, searchUrl, playUrlTemplate, lyricUrlTemplate}]",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(installedPlugins, key = { "plugin_${it.pluginId}" }) { plugin ->
                        InstalledPluginCard(
                            plugin = plugin,
                            onToggle = { enabled -> onTogglePlugin(plugin.pluginId, enabled) },
                            onDelete = { onDeletePlugin(plugin) }
                        )
                    }
                }
            }
            else -> {
                if (servers.isEmpty()) {
                    item(key = "network_empty") {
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
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = CinemaViolet, modifier = Modifier.size(34.dp))
                                    Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                                    Icon(Icons.Rounded.Cloud, contentDescription = null, tint = LuminousCyan, modifier = Modifier.size(34.dp))
                                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(34.dp))
                                }
                                Text(
                                    text = stringResource(R.string.network_empty_title),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = stringResource(R.string.network_empty_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = {
                                        editingServer = null
                                        onClearTestMessage()
                                        showServerEditor = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("empty_add_server_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_add_server))
                                }
                            }
                        }
                    }
                } else {
                    items(servers, key = { it.id }) { server ->
                        ServerCard(
                            server = server,
                            onClick = { onOpenServer(server) },
                            onEdit = {
                                editingServer = server
                                onClearTestMessage()
                                showServerEditor = true
                            },
                            onDelete = { onDeleteServer(server) }
                        )
                    }
                }
            }
        }
    }

    if (showServerEditor) {
        NetworkServerEditorSheet(
            existing = editingServer,
            isTesting = browserState.isTestingConnection,
            testResultMessage = browserState.testResultMessage,
            onDismiss = { showServerEditor = false },
            onTest = onTestConnection,
            onSave = { name, protocol, hostOrUrl, port, shareName, basePath, domain, username, password ->
                onSaveServer(
                    editingServer?.id ?: 0L,
                    name,
                    protocol,
                    hostOrUrl,
                    port,
                    shareName,
                    basePath,
                    domain,
                    username,
                    password,
                    editingServer != null
                )
                showServerEditor = false
            }
        )
    }

    if (showSourceEditor) {
        ThirdPartySourceEditorSheet(
            existing = editingSource,
            onDismiss = { showSourceEditor = false },
            onSave = { name, type, url, headerName, headerValue, playUrlTemplate, lyricUrlTemplate ->
                onSaveCustomSource(
                    editingSource?.id ?: 0L,
                    name,
                    type,
                    url,
                    headerName,
                    headerValue,
                    editingSource != null,
                    playUrlTemplate,
                    lyricUrlTemplate
                )
                showSourceEditor = false
            }
        )
    }
}

@Composable
private fun InstalledPluginCard(
    plugin: InstalledPluginEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, CinemaViolet.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("installed_plugin_${plugin.pluginId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CinemaViolet.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Extension, contentDescription = null, tint = CinemaViolet)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${plugin.name} v${plugin.version}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${plugin.protocolType} • 已注册 ${plugin.registeredSourceCount} 个音源",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (plugin.description.isNotBlank()) {
                    Text(
                        text = plugin.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(
                checked = plugin.isEnabled,
                onCheckedChange = onToggle
            )
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "卸载插件",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SegmentTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CustomSourceCard(
    source: CustomAudioSourceEntity,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val accent = when (source.sourceType) {
        ThirdPartySourceType.JSON_API -> MaterialTheme.colorScheme.primary
        ThirdPartySourceType.M3U_PLAYLIST -> LuminousCyan
        ThirdPartySourceType.DIRECT_STREAM -> CinemaAmber
        ThirdPartySourceType.LX_MANIFEST -> CinemaViolet
        ThirdPartySourceType.MUSICFREE_PLUGIN -> CinemaAmber
        ThirdPartySourceType.MOEKOE_PLUGIN -> LuminousCyan
    }
    val icon = when (source.sourceType) {
        ThirdPartySourceType.JSON_API -> Icons.Rounded.Podcasts
        ThirdPartySourceType.M3U_PLAYLIST -> Icons.Rounded.MusicNote
        ThirdPartySourceType.DIRECT_STREAM -> Icons.Rounded.Radio
        ThirdPartySourceType.LX_MANIFEST -> Icons.Rounded.Extension
        ThirdPartySourceType.MUSICFREE_PLUGIN -> Icons.Rounded.Extension
        ThirdPartySourceType.MOEKOE_PLUGIN -> Icons.Rounded.Extension
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("custom_source_card_${source.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (source.isBuiltIn) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LuminousCyan.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "内置",
                                style = MaterialTheme.typography.labelSmall,
                                color = LuminousCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = source.sourceType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = source.endpointUrl,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                        text = { Text("编辑音源") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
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
private fun ThirdPartyTrackBrowser(
    source: CustomAudioSourceEntity,
    state: ThirdPartyBrowserState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (ThirdPartyTrack) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("third_party_browser")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("third_party_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = source.sourceType.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (source.sourceType != ThirdPartySourceType.DIRECT_STREAM) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("搜索歌名、歌手或关键词…") },
                trailingIcon = {
                    IconButton(onClick = { onSearch(state.query) }) {
                        Icon(Icons.Rounded.Search, contentDescription = "搜索")
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch(state.query) }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("third_party_search_input")
            )
        }

        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text("正在加载第三方音源曲目…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            state.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Button(onClick = onRefresh, modifier = Modifier.height(48.dp)) {
                                Text("重试")
                            }
                        }
                    }
                }
            }
            state.tracks.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "未返回可播放曲目，请尝试更换关键词或检查接口格式",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = contentBottomPadding + 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.tracks, key = { it.id }) { track ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onPlayTrack(track) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MediaArtwork(
                                    thumbnailPath = track.coverUrl,
                                    mediaType = track.mediaType,
                                    contentDescription = track.title,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = buildString {
                                        append(track.artist)
                                        if (track.durationMs > 0L) {
                                            append(" • ")
                                            append(formatDuration(track.durationMs))
                                        }
                                        if (!track.lyricsText.isNullOrBlank()) {
                                            append(" • 含歌词")
                                        }
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThirdPartySourceEditorSheet(
    existing: CustomAudioSourceEntity?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        sourceType: ThirdPartySourceType,
        endpointUrl: String,
        headerName: String,
        headerValue: String,
        playUrlTemplate: String,
        lyricUrlTemplate: String
    ) -> Unit
) {
    var sourceType by remember(existing) { mutableStateOf(existing?.sourceType ?: ThirdPartySourceType.JSON_API) }
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var endpointUrl by remember(existing) { mutableStateOf(existing?.endpointUrl.orEmpty()) }
    var playUrlTemplate by remember(existing) { mutableStateOf(existing?.playUrlTemplate.orEmpty()) }
    var lyricUrlTemplate by remember(existing) { mutableStateOf(existing?.lyricUrlTemplate.orEmpty()) }
    var headerName by remember(existing) { mutableStateOf(existing?.headerName.orEmpty()) }
    var headerValue by remember(existing) { mutableStateOf("") }
    var secretVisible by remember { mutableStateOf(false) }

    val validUrl = endpointUrl.trim().startsWith("http://", ignoreCase = true) ||
        endpointUrl.trim().startsWith("https://", ignoreCase = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("third_party_source_editor"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "添加第三方音源" else "编辑第三方音源",
                style = MaterialTheme.typography.titleLarge
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(ThirdPartySourceType.entries) { t ->
                    FilterChip(
                        selected = sourceType == t,
                        onClick = { sourceType = t },
                        label = { Text(t.label, maxLines = 1) }
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("音源名称（如：自建曲库 / Hi-Fi 电台）") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = endpointUrl,
                onValueChange = { endpointUrl = it },
                singleLine = true,
                label = {
                    Text(
                        when (sourceType) {
                            ThirdPartySourceType.JSON_API -> "JSON 接口地址（支持 {query} 搜索占位符）"
                            ThirdPartySourceType.M3U_PLAYLIST -> "M3U / M3U8 歌单链接"
                            ThirdPartySourceType.DIRECT_STREAM -> "音频流 / 电台直链（https://…）"
                            ThirdPartySourceType.LX_MANIFEST -> "LX 搜索/列表接口（支持 {query}）"
                            ThirdPartySourceType.MUSICFREE_PLUGIN -> "MusicFree 搜索接口（支持 {query} / {page}）"
                            ThirdPartySourceType.MOEKOE_PLUGIN -> "MoeKoe 音源接口（支持 {query}）"
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("third_party_url_input")
            )

            if (sourceType == ThirdPartySourceType.LX_MANIFEST ||
                sourceType == ThirdPartySourceType.MUSICFREE_PLUGIN ||
                sourceType == ThirdPartySourceType.MOEKOE_PLUGIN
            ) {
                OutlinedTextField(
                    value = playUrlTemplate,
                    onValueChange = { playUrlTemplate = it },
                    singleLine = true,
                    label = { Text("播放链接解析模板（可选，支持 {id} / {quality}）") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lyricUrlTemplate,
                    onValueChange = { lyricUrlTemplate = it },
                    singleLine = true,
                    label = { Text("歌词解析模板（可选，支持 {id}）") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (sourceType != ThirdPartySourceType.DIRECT_STREAM) {
                OutlinedTextField(
                    value = headerName,
                    onValueChange = { headerName = it },
                    singleLine = true,
                    label = { Text("鉴权请求头名称（可选，如 Authorization）") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = headerValue,
                    onValueChange = { headerValue = it },
                    singleLine = true,
                    label = {
                        Text(
                            if (existing != null) "鉴权密钥（留空则保持原加密密钥）" else "鉴权请求头值 / Token（本地加密存储）"
                        )
                    },
                    visualTransformation = if (secretVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { secretVisible = !secretVisible }) {
                            Icon(
                                if (secretVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "显示或隐藏密钥"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    onSave(
                        name,
                        sourceType,
                        endpointUrl,
                        headerName,
                        headerValue,
                        playUrlTemplate,
                        lyricUrlTemplate
                    )
                },
                enabled = validUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_third_party_source_btn")
            ) {
                Text("保存第三方音源")
            }
        }
    }
}

@Composable
private fun ServerCard(
    server: NetworkServerEntity,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val accent = when (server.protocol) {
        NetworkProtocol.WEBDAV -> LuminousCyan
        NetworkProtocol.SMB -> CinemaAmber
        NetworkProtocol.SUBSONIC -> CinemaViolet
        NetworkProtocol.JELLYFIN -> MaterialTheme.colorScheme.primary
    }
    val icon = when (server.protocol) {
        NetworkProtocol.WEBDAV -> Icons.Rounded.Cloud
        NetworkProtocol.SMB -> Icons.Rounded.Dns
        NetworkProtocol.SUBSONIC -> Icons.Rounded.LibraryMusic
        NetworkProtocol.JELLYFIN -> Icons.Rounded.LiveTv
    }
    val protocolBadge = when (server.protocol) {
        NetworkProtocol.WEBDAV -> "WebDAV"
        NetworkProtocol.SMB -> "SMB"
        NetworkProtocol.SUBSONIC -> "Subsonic"
        NetworkProtocol.JELLYFIN -> "Jellyfin"
    }
    val subtitleText = when (server.protocol) {
        NetworkProtocol.SMB -> "smb://${server.hostOrUrl}:${server.port}/${server.shareName}"
        NetworkProtocol.WEBDAV,
        NetworkProtocol.SUBSONIC,
        NetworkProtocol.JELLYFIN -> server.hostOrUrl
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("server_card_${server.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = protocolBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                        text = { Text("编辑配置") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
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
private fun RemoteDirectoryBrowser(
    server: NetworkServerEntity,
    browserState: NetworkBrowserState,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDirectory: (RemoteEntry) -> Unit,
    onPlayEntry: (RemoteEntry) -> Unit,
    contentBottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("remote_directory_browser")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateUp, modifier = Modifier.testTag("remote_browser_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = browserState.currentTitle.ifBlank { "/${browserState.currentPath}" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = MaterialTheme.colorScheme.primary)
            }
        }

        when {
            browserState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "正在读取远程目录…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            browserState.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = browserState.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Button(onClick = onRefresh, modifier = Modifier.height(48.dp)) {
                                Text("重试连接")
                            }
                        }
                    }
                }
            }
            browserState.entries.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "当前目录没有子文件夹或可播放的音视频文件",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = contentBottomPadding + 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(browserState.entries, key = { "${it.isDirectory}_${it.relativePath}" }) { entry ->
                        val icon = when {
                            entry.isDirectory -> Icons.Rounded.Folder
                            entry.mediaType == MediaType.VIDEO -> Icons.Rounded.Movie
                            else -> Icons.Rounded.MusicNote
                        }
                        val tint = when {
                            entry.isDirectory -> CinemaAmber
                            entry.mediaType == MediaType.VIDEO -> LuminousCyan
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable {
                                    if (entry.isDirectory) onOpenDirectory(entry) else onPlayEntry(entry)
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!entry.coverUrl.isNullOrBlank()) {
                                    MediaArtwork(
                                        thumbnailPath = entry.coverUrl,
                                        mediaType = entry.mediaType ?: MediaType.AUDIO,
                                        contentDescription = entry.name,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tint.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = if (entry.isDirectory) {
                                        entry.artist?.takeIf { it.isNotBlank() } ?: "远程目录"
                                    } else {
                                        val parts = buildList {
                                            entry.artist?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            entry.album?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            if (entry.durationMs > 0L) add(formatDuration(entry.durationMs))
                                            val sizeLabel = formatBytes(entry.sizeBytes)
                                            if (sizeLabel.isNotEmpty()) add(sizeLabel)
                                        }
                                        if (parts.isNotEmpty()) {
                                            parts.joinToString(" • ")
                                        } else {
                                            if (entry.mediaType == MediaType.VIDEO) "在线视频" else "在线音频"
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkServerEditorSheet(
    existing: NetworkServerEntity?,
    isTesting: Boolean,
    testResultMessage: String?,
    onDismiss: () -> Unit,
    onTest: (
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        password: String
    ) -> Unit,
    onSave: (
        name: String,
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        password: String
    ) -> Unit
) {
    var protocol by remember(existing) { mutableStateOf(existing?.protocol ?: NetworkProtocol.WEBDAV) }
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var hostOrUrl by remember(existing) { mutableStateOf(existing?.hostOrUrl.orEmpty()) }
    var portText by remember(existing) { mutableStateOf((existing?.port ?: 445).toString()) }
    var shareName by remember(existing) { mutableStateOf(existing?.shareName.orEmpty()) }
    var basePath by remember(existing) { mutableStateOf(existing?.basePath.orEmpty()) }
    var domain by remember(existing) { mutableStateOf(existing?.domain.orEmpty()) }
    var username by remember(existing) { mutableStateOf(existing?.username.orEmpty()) }
    var password by remember(existing) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val canSubmit = hostOrUrl.trim().isNotEmpty() &&
        (protocol != NetworkProtocol.SMB || shareName.trim().isNotEmpty())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("network_server_editor"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) stringResource(R.string.action_add_server) else "编辑媒体服务器",
                style = MaterialTheme.typography.titleLarge
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "chip_subsonic") {
                    FilterChip(
                        selected = protocol == NetworkProtocol.SUBSONIC,
                        onClick = { protocol = NetworkProtocol.SUBSONIC },
                        label = { Text(stringResource(R.string.protocol_subsonic), maxLines = 1) },
                        modifier = Modifier.testTag("protocol_chip_subsonic")
                    )
                }
                item(key = "chip_jellyfin") {
                    FilterChip(
                        selected = protocol == NetworkProtocol.JELLYFIN,
                        onClick = { protocol = NetworkProtocol.JELLYFIN },
                        label = { Text(stringResource(R.string.protocol_jellyfin), maxLines = 1) },
                        modifier = Modifier.testTag("protocol_chip_jellyfin")
                    )
                }
                item(key = "chip_webdav") {
                    FilterChip(
                        selected = protocol == NetworkProtocol.WEBDAV,
                        onClick = { protocol = NetworkProtocol.WEBDAV },
                        label = { Text(stringResource(R.string.protocol_webdav), maxLines = 1) },
                        modifier = Modifier.testTag("protocol_chip_webdav")
                    )
                }
                item(key = "chip_smb") {
                    FilterChip(
                        selected = protocol == NetworkProtocol.SMB,
                        onClick = { protocol = NetworkProtocol.SMB },
                        label = { Text(stringResource(R.string.protocol_smb), maxLines = 1) },
                        modifier = Modifier.testTag("protocol_chip_smb")
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.server_name_label)) },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = hostOrUrl,
                onValueChange = { hostOrUrl = it },
                singleLine = true,
                label = {
                    Text(
                        when (protocol) {
                            NetworkProtocol.WEBDAV -> stringResource(R.string.webdav_url_label)
                            NetworkProtocol.SMB -> stringResource(R.string.smb_host_label)
                            NetworkProtocol.SUBSONIC -> stringResource(R.string.subsonic_url_label)
                            NetworkProtocol.JELLYFIN -> stringResource(R.string.jellyfin_url_label)
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_host_input")
            )

            if (protocol == NetworkProtocol.SMB) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = shareName,
                        onValueChange = { shareName = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.smb_share_label)) },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("server_share_input")
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(stringResource(R.string.smb_port_label)) },
                        modifier = Modifier.weight(0.9f)
                    )
                }
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.smb_domain_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (protocol == NetworkProtocol.WEBDAV || protocol == NetworkProtocol.SMB) {
                OutlinedTextField(
                    value = basePath,
                    onValueChange = { basePath = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.server_path_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                singleLine = true,
                label = {
                    Text(
                        when (protocol) {
                            NetworkProtocol.SUBSONIC -> stringResource(R.string.subsonic_username_label)
                            NetworkProtocol.JELLYFIN -> stringResource(R.string.jellyfin_username_label)
                            NetworkProtocol.WEBDAV, NetworkProtocol.SMB -> stringResource(R.string.server_username_label)
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                singleLine = true,
                label = {
                    Text(
                        when {
                            existing != null -> "密码 / 密钥（留空则保持原加密凭证）"
                            protocol == NetworkProtocol.SUBSONIC -> stringResource(R.string.subsonic_password_label)
                            protocol == NetworkProtocol.JELLYFIN -> stringResource(R.string.jellyfin_password_label)
                            else -> stringResource(R.string.server_password_label)
                        }
                    )
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "显示或隐藏密码"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (testResultMessage != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = testResultMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testResultMessage.startsWith("连接成功")) LuminousCyan else CinemaAmber,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onTest(
                            protocol,
                            hostOrUrl,
                            portText.toIntOrNull() ?: 445,
                            shareName,
                            basePath,
                            domain,
                            username,
                            password
                        )
                    },
                    enabled = canSubmit && !isTesting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("test_connection_btn")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.action_test_connection))
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            name,
                            protocol,
                            hostOrUrl,
                            portText.toIntOrNull() ?: 445,
                            shareName,
                            basePath,
                            domain,
                            username,
                            password
                        )
                    },
                    enabled = canSubmit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_server_btn")
                ) {
                    Text(stringResource(R.string.action_save_server))
                }
            }
        }
    }
}
