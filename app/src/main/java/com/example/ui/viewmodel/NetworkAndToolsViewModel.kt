package com.example.ui.viewmodel

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AuraPlayApplication
import com.example.audio.AudioProcessingEngine
import com.example.audio.ProcessedAudioResult
import com.example.audio.RingtoneTarget
import android.provider.OpenableColumns
import com.example.data.local.CustomAudioSourceEntity
import com.example.data.local.InstalledPluginEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.NetworkProtocol
import com.example.data.local.NetworkServerEntity
import com.example.data.local.ThirdPartySourceType
import com.example.data.network.RemoteEntry
import com.example.data.network.ThirdPartyTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class NetworkBrowserState(
    val activeServer: NetworkServerEntity? = null,
    val currentPath: String = "",
    val currentTitle: String = "",
    val pathStack: List<Pair<String, String>> = emptyList(),
    val entries: List<RemoteEntry> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isTestingConnection: Boolean = false,
    val testResultMessage: String? = null
)

data class ThirdPartyBrowserState(
    val activeSource: CustomAudioSourceEntity? = null,
    val query: String = "",
    val tracks: List<ThirdPartyTrack> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class ConversionUiState(
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val result: ProcessedAudioResult? = null,
    val resultMediaItem: MediaItemEntity? = null,
    val errorMessage: String? = null
)

data class TrimmerUiState(
    val waveformPeaks: List<Float> = List(56) { 0.3f },
    val isLoadingWaveform: Boolean = false,
    val isPreviewing: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val result: ProcessedAudioResult? = null,
    val errorMessage: String? = null
)

class NetworkAndToolsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AuraPlayApplication
    private val networkRepository = app.networkRepository
    private val mediaRepository = app.mediaRepository
    val audioEngine = AudioProcessingEngine(app)

    val servers: StateFlow<List<NetworkServerEntity>> = networkRepository.servers.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val customSources: StateFlow<List<CustomAudioSourceEntity>> = networkRepository.customAudioSources.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val installedPlugins: StateFlow<List<InstalledPluginEntity>> = networkRepository.installedPlugins.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    private val _isImportingPlugin = MutableStateFlow(false)
    val isImportingPlugin: StateFlow<Boolean> = _isImportingPlugin.asStateFlow()

    private val _browserState = MutableStateFlow(NetworkBrowserState())
    val browserState: StateFlow<NetworkBrowserState> = _browserState.asStateFlow()

    private val _thirdPartyState = MutableStateFlow(ThirdPartyBrowserState())
    val thirdPartyState: StateFlow<ThirdPartyBrowserState> = _thirdPartyState.asStateFlow()

    private val _conversionState = MutableStateFlow(ConversionUiState())
    val conversionState: StateFlow<ConversionUiState> = _conversionState.asStateFlow()

    private val _trimmerState = MutableStateFlow(TrimmerUiState())
    val trimmerState: StateFlow<TrimmerUiState> = _trimmerState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var activeConvertJob: Job? = null
    private var activeTrimJob: Job? = null
    private var previewPlayer: MediaPlayer? = null
    private var previewMonitorJob: Job? = null

    // ---------------- Network (WebDAV & SMB) ----------------

    fun openServer(server: NetworkServerEntity) {
        loadRemoteDirectory(server, path = "", title = "", stack = emptyList())
    }

    fun closeServerBrowser() {
        _browserState.update {
            it.copy(
                activeServer = null,
                currentPath = "",
                currentTitle = "",
                pathStack = emptyList(),
                entries = emptyList(),
                errorMessage = null
            )
        }
    }

    fun navigateUpDirectory(): Boolean {
        val state = _browserState.value
        val server = state.activeServer ?: return false
        if (state.currentPath.isEmpty() && state.pathStack.isEmpty()) {
            closeServerBrowser()
            return true
        }
        if (state.pathStack.isNotEmpty()) {
            val (prevPath, prevTitle) = state.pathStack.last()
            loadRemoteDirectory(server, path = prevPath, title = prevTitle, stack = state.pathStack.dropLast(1))
        } else {
            val parent = state.currentPath.substringBeforeLast('/', "")
            loadRemoteDirectory(server, path = parent, title = parent, stack = emptyList())
        }
        return true
    }

    fun openDirectory(entry: RemoteEntry) {
        val state = _browserState.value
        val server = state.activeServer ?: return
        val nextStack = state.pathStack + (state.currentPath to state.currentTitle)
        loadRemoteDirectory(server, path = entry.relativePath, title = entry.name, stack = nextStack)
    }

    fun refreshCurrentDirectory() {
        val state = _browserState.value
        val server = state.activeServer ?: return
        loadRemoteDirectory(server, path = state.currentPath, title = state.currentTitle, stack = state.pathStack)
    }

    private fun loadRemoteDirectory(
        server: NetworkServerEntity,
        path: String,
        title: String,
        stack: List<Pair<String, String>>
    ) {
        viewModelScope.launch {
            _browserState.update {
                it.copy(
                    activeServer = server,
                    currentPath = path,
                    currentTitle = title,
                    pathStack = stack,
                    isLoading = true,
                    errorMessage = null
                )
            }
            runCatching {
                networkRepository.browseDirectory(server, path)
            }.onSuccess { list ->
                _browserState.update {
                    it.copy(entries = list, isLoading = false, errorMessage = null)
                }
            }.onFailure { err ->
                _browserState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "无法连接到远程服务器，请检查地址与网络"
                    )
                }
            }
        }
    }

    fun buildRemoteQueue(clickedEntry: RemoteEntry): Pair<List<MediaItemEntity>, Int>? {
        val state = _browserState.value
        val server = state.activeServer ?: return null
        val targetType = clickedEntry.mediaType ?: return null
        val matching = state.entries.filter { !it.isDirectory && it.mediaType == targetType }
        if (matching.isEmpty()) return null
        val entities = matching.map { networkRepository.toPlayableMediaEntity(server, it) }
        val startIdx = matching.indexOfFirst { it.relativePath == clickedEntry.relativePath }.coerceAtLeast(0)
        return entities to startIdx
    }

    fun clearTestMessage() {
        _browserState.update { it.copy(testResultMessage = null) }
    }

    fun testServerConnection(
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        password: String
    ) {
        viewModelScope.launch {
            _browserState.update { it.copy(isTestingConnection = true, testResultMessage = null) }
            val result = networkRepository.testConnection(
                protocol = protocol,
                hostOrUrl = hostOrUrl,
                port = port,
                shareName = shareName,
                basePath = basePath,
                domain = domain,
                username = username,
                plainPassword = password
            )
            _browserState.update {
                it.copy(
                    isTestingConnection = false,
                    testResultMessage = result.fold(
                        onSuccess = { count -> "连接成功！根目录读取到 $count 个项目" },
                        onFailure = { e -> "连接失败：${e.message ?: "请检查网络和凭证"}" }
                    )
                )
            }
        }
    }

    fun saveServer(
        id: Long = 0L,
        name: String,
        protocol: NetworkProtocol,
        hostOrUrl: String,
        port: Int,
        shareName: String,
        basePath: String,
        domain: String,
        username: String,
        password: String,
        keepExistingPasswordIfBlank: Boolean = false
    ) {
        viewModelScope.launch {
            networkRepository.saveServer(
                id = id,
                name = name,
                protocol = protocol,
                hostOrUrl = hostOrUrl,
                port = port,
                shareName = shareName,
                basePath = basePath,
                domain = domain,
                username = username,
                plainPassword = password,
                keepExistingPasswordIfBlank = keepExistingPasswordIfBlank
            )
            _events.tryEmit("已保存服务器「${name.ifBlank { hostOrUrl }}」")
        }
    }

    fun deleteServer(server: NetworkServerEntity) {
        viewModelScope.launch {
            networkRepository.deleteServer(server.id)
            if (_browserState.value.activeServer?.id == server.id) {
                closeServerBrowser()
            }
            _events.tryEmit("已移除服务器「${server.name}」")
        }
    }

    // ---------------- Third-Party Audio Sources ----------------

    fun openCustomSource(source: CustomAudioSourceEntity) {
        fetchThirdPartyTracks(source, "")
    }

    fun searchCustomSource(query: String) {
        val src = _thirdPartyState.value.activeSource ?: return
        _thirdPartyState.update { it.copy(query = query) }
        fetchThirdPartyTracks(src, query)
    }

    fun updateCustomSourceQuery(query: String) {
        _thirdPartyState.update { it.copy(query = query) }
    }

    fun refreshCustomSource() {
        val st = _thirdPartyState.value
        val src = st.activeSource ?: return
        fetchThirdPartyTracks(src, st.query)
    }

    fun closeCustomSource() {
        _thirdPartyState.value = ThirdPartyBrowserState()
    }

    private fun fetchThirdPartyTracks(source: CustomAudioSourceEntity, query: String) {
        viewModelScope.launch {
            _thirdPartyState.update {
                it.copy(
                    activeSource = source,
                    query = query,
                    isLoading = true,
                    errorMessage = null
                )
            }
            runCatching {
                networkRepository.fetchThirdPartyTracks(source, query)
            }.onSuccess { tracks ->
                _thirdPartyState.update {
                    it.copy(tracks = tracks, isLoading = false, errorMessage = null)
                }
            }.onFailure { err ->
                _thirdPartyState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "无法解析该第三方音源，请检查接口地址与网络"
                    )
                }
            }
        }
    }

    fun seedBuiltInSourcesIfNeeded() {
        viewModelScope.launch {
            runCatching {
                networkRepository.seedBuiltInAudioSourcesIfNeeded(app.playerPreferences)
            }
        }
    }

    fun resolveAndBuildThirdPartyQueue(
        clickedTrack: ThirdPartyTrack,
        onReady: (List<MediaItemEntity>, Int) -> Unit
    ) {
        val st = _thirdPartyState.value
        val source = st.activeSource ?: return
        val sameType = st.tracks.filter { it.mediaType == clickedTrack.mediaType }
        if (sameType.isEmpty()) return
        val startIndex = sameType.indexOfFirst { it.id == clickedTrack.id }.coerceAtLeast(0)

        val lowerUrl = clickedTrack.streamUrl.substringBefore('?').lowercase()
        val needsResolution = clickedTrack.streamUrl.isBlank() ||
            lowerUrl.endsWith(".pls") ||
            lowerUrl.endsWith(".m3u") ||
            source.playUrlTemplate.isNotBlank() ||
            (source.lyricUrlTemplate.isNotBlank() && clickedTrack.lyricsText.isNullOrBlank())

        if (!needsResolution) {
            val entities = sameType.map { networkRepository.toPlayableMediaEntity(source.name, it) }
            onReady(entities, startIndex)
            return
        }

        viewModelScope.launch {
            runCatching {
                networkRepository.resolveThirdPartyTrack(source, clickedTrack)
            }.onSuccess { resolved ->
                if (resolved.streamUrl.isBlank()) {
                    _events.tryEmit("未能解析到该曲目的有效播放流地址")
                    return@onSuccess
                }
                val updatedTracks = sameType.map { if (it.id == resolved.id) resolved else it }
                val entities = updatedTracks.map { networkRepository.toPlayableMediaEntity(source.name, it) }
                onReady(entities, startIndex)
            }.onFailure { err ->
                _events.tryEmit("播放地址解析失败：${err.message ?: "请检查音源模板"}")
            }
        }
    }

    fun saveCustomSource(
        id: Long = 0L,
        name: String,
        sourceType: ThirdPartySourceType,
        endpointUrl: String,
        headerName: String,
        headerValue: String,
        keepExistingHeaderIfBlank: Boolean = false,
        playUrlTemplate: String = "",
        lyricUrlTemplate: String = ""
    ) {
        viewModelScope.launch {
            networkRepository.saveCustomAudioSource(
                id = id,
                name = name,
                sourceType = sourceType,
                endpointUrl = endpointUrl,
                headerName = headerName,
                plainHeaderValue = headerValue,
                keepExistingHeaderIfBlank = keepExistingHeaderIfBlank,
                playUrlTemplate = playUrlTemplate,
                lyricUrlTemplate = lyricUrlTemplate
            )
            _events.tryEmit("已保存音源「${name.ifBlank { endpointUrl }}」")
        }
    }

    fun deleteCustomSource(source: CustomAudioSourceEntity) {
        viewModelScope.launch {
            networkRepository.deleteCustomAudioSource(source.id)
            if (_thirdPartyState.value.activeSource?.id == source.id) {
                closeCustomSource()
            }
            _events.tryEmit("已移除音源「${source.name}」")
        }
    }

    // ---------------- Declarative Plugins (LX / MoeKoe Manifests) ----------------

    fun importPluginFromUrl(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            _events.tryEmit("请输入有效的 http:// 或 https:// 清单链接")
            return
        }
        viewModelScope.launch {
            _isImportingPlugin.value = true
            runCatching {
                networkRepository.importPluginFromUrl(clean)
            }.onSuccess { parsed ->
                val plugin = parsed.plugin
                _events.tryEmit("已导入插件「${plugin.name}」并注册 ${plugin.registeredSourceCount} 个音源")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "插件清单导入失败")
            }
            _isImportingPlugin.value = false
        }
    }

    fun importPluginFromUri(uri: Uri) {
        viewModelScope.launch {
            _isImportingPlugin.value = true
            val readResult = runCatching {
                withContext(Dispatchers.IO) {
                    val cr = app.contentResolver
                    var displayName = uri.lastPathSegment ?: "manifest.json"
                    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) {
                                displayName = cursor.getString(idx) ?: displayName
                            }
                        }
                    }
                    val bytes = cr.openInputStream(uri)?.use { stream ->
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = stream.read(chunk)
                            if (n <= 0) break
                            total += n
                            if (total > 2 * 1024 * 1024) {
                                throw IllegalArgumentException("插件清单包超过 2MB 限制")
                            }
                            buffer.write(chunk, 0, n)
                        }
                        buffer.toByteArray()
                    } ?: throw IllegalArgumentException("无法读取所选插件文件")
                    displayName to bytes
                }
            }
            readResult.fold(
                onSuccess = { (fileName, bytes) ->
                    runCatching {
                        networkRepository.importPluginFromBytes(fileName, bytes)
                    }.onSuccess { parsed ->
                        val plugin = parsed.plugin
                        _events.tryEmit("已导入插件「${plugin.name}」并注册 ${plugin.registeredSourceCount} 个音源")
                    }.onFailure { err ->
                        _events.tryEmit(err.message ?: "插件清单解析失败")
                    }
                },
                onFailure = { err ->
                    _events.tryEmit(err.message ?: "读取插件文件失败")
                }
            )
            _isImportingPlugin.value = false
        }
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        viewModelScope.launch {
            networkRepository.setPluginEnabled(pluginId, enabled)
        }
    }

    fun deletePlugin(plugin: InstalledPluginEntity) {
        viewModelScope.launch {
            networkRepository.deleteInstalledPlugin(plugin.pluginId)
            _events.tryEmit("已卸载插件「${plugin.name}」")
        }
    }

    // ---------------- Video -> MP3 Converter ----------------

    fun resetConversionState() {
        activeConvertJob?.cancel()
        activeConvertJob = null
        _conversionState.value = ConversionUiState()
    }

    fun startVideoToMp3(video: MediaItemEntity, outputName: String, bitrateKbps: Int) {
        if (_conversionState.value.isRunning) return
        activeConvertJob = viewModelScope.launch {
            _conversionState.value = ConversionUiState(
                isRunning = true,
                progress = 0.02f,
                statusText = "正在准备音轨提取…"
            )
            runCatching {
                val result = audioEngine.convertVideoToMp3(
                    sourceUri = Uri.parse(video.uri),
                    outputBaseName = outputName,
                    bitrateKbps = bitrateKbps,
                    onProgress = { p, msg ->
                        _conversionState.update { it.copy(progress = p, statusText = msg) }
                    }
                )
                mediaRepository.importFiles(listOf(result.uri), MediaType.AUDIO)
                val imported = mediaRepository.getMediaByUri(result.uri.toString())
                result to imported
            }.onSuccess { (result, imported) ->
                _conversionState.value = ConversionUiState(
                    isRunning = false,
                    progress = 1f,
                    statusText = "已提取并保存：${result.displayName}",
                    result = result,
                    resultMediaItem = imported
                )
                _events.tryEmit("视频转 MP3 完成：${result.displayName}")
            }.onFailure { err ->
                _conversionState.value = ConversionUiState(
                    isRunning = false,
                    errorMessage = err.message ?: "视频转 MP3 失败，请确认视频包含音频轨"
                )
            }
        }
    }

    fun cancelConversion() {
        activeConvertJob?.cancel()
        activeConvertJob = null
        _conversionState.update { it.copy(isRunning = false, statusText = "已取消转换") }
    }

    // ---------------- MP3 Trimmer & Ringtone Maker ----------------

    fun prepareTrimmer(audio: MediaItemEntity) {
        stopClipPreview()
        activeTrimJob?.cancel()
        _trimmerState.value = TrimmerUiState(isLoadingWaveform = true)
        viewModelScope.launch {
            val peaks = audioEngine.extractWaveformPeaks(Uri.parse(audio.uri))
            _trimmerState.update { it.copy(waveformPeaks = peaks, isLoadingWaveform = false) }
        }
    }

    fun startClipPreview(audioUri: String, startMs: Long, endMs: Long) {
        stopClipPreview()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(app, Uri.parse(audioUri))
                prepare()
                seekTo(startMs.toInt().coerceAtLeast(0))
                start()
            }
            previewPlayer = mp
            _trimmerState.update { it.copy(isPreviewing = true) }
            previewMonitorJob = viewModelScope.launch {
                while (isActive) {
                    val current = runCatching { mp.currentPosition.toLong() }.getOrDefault(endMs)
                    val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                    if (!playing || current >= endMs) {
                        stopClipPreview()
                        break
                    }
                    delay(120L)
                }
            }
        }.onFailure {
            _trimmerState.update { it.copy(isPreviewing = false, errorMessage = "试听启动失败") }
        }
    }

    fun stopClipPreview() {
        previewMonitorJob?.cancel()
        previewMonitorJob = null
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        _trimmerState.update { it.copy(isPreviewing = false) }
    }

    fun executeTrimAndSave(
        audio: MediaItemEntity,
        clipName: String,
        startMs: Long,
        endMs: Long,
        target: RingtoneTarget
    ) {
        if (_trimmerState.value.isProcessing) return
        stopClipPreview()
        activeTrimJob = viewModelScope.launch {
            _trimmerState.update {
                it.copy(
                    isProcessing = true,
                    progress = 0.04f,
                    statusText = "正在裁剪选定音频片段…",
                    errorMessage = null,
                    result = null
                )
            }
            runCatching {
                val res = audioEngine.trimAudioToMp3(
                    sourceUri = Uri.parse(audio.uri),
                    outputBaseName = clipName,
                    startMs = startMs,
                    endMs = endMs,
                    bitrateKbps = 192,
                    target = target,
                    onProgress = { p, msg ->
                        _trimmerState.update { it.copy(progress = p, statusText = msg) }
                    }
                )
                if (target == RingtoneTarget.MUSIC_ONLY) {
                    mediaRepository.importFiles(listOf(res.uri), MediaType.AUDIO)
                }
                res
            }.onSuccess { res ->
                val doneMsg = when {
                    res.appliedAsRingtone -> "已成功设为${target.label}（${res.displayName}）"
                    target.ringtoneManagerType != null -> "已保存铃声文件 ${res.displayName}，授权系统设置后可自动应用"
                    else -> "已保存裁剪 MP3 并加入音乐库：${res.displayName}"
                }
                _trimmerState.update {
                    it.copy(
                        isProcessing = false,
                        progress = 1f,
                        statusText = doneMsg,
                        result = res
                    )
                }
                _events.tryEmit(doneMsg)
            }.onFailure { err ->
                _trimmerState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = err.message ?: "裁剪或生成 MP3 失败"
                    )
                }
            }
        }
    }

    override fun onCleared() {
        stopClipPreview()
        activeConvertJob?.cancel()
        activeTrimJob?.cancel()
        super.onCleared()
    }
}
