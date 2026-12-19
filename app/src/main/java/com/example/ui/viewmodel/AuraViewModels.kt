package com.example.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.AuraPlayApplication
import com.example.BuildConfig
import com.example.data.local.FolderSourceEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.PlaylistWithSummary
import com.example.data.network.AppUpdateCheckState
import com.example.data.network.AppUpdateChecker
import com.example.data.preferences.AppThemeStyle
import com.example.data.preferences.EqualizerPreset
import com.example.data.preferences.RepeatModePref
import com.example.data.preferences.VideoAspectMode
import com.example.playback.AuraMediaSessionService
import com.example.playback.EqualizerUiState
import com.example.playback.SleepTimerState
import com.example.playback.VisualizerBridge
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MusicFilterTab(val label: String) {
    ALL("全部"),
    ARTISTS("歌手"),
    ALBUMS("专辑"),
    FOLDERS("文件夹")
}

enum class VideoSortOrder(val label: String) {
    RECENT("最新添加"),
    NAME("名称"),
    DURATION("时长")
}

data class LibraryUiState(
    val allMedia: List<MediaItemEntity> = emptyList(),
    val music: List<MediaItemEntity> = emptyList(),
    val videos: List<MediaItemEntity> = emptyList(),
    val favorites: List<MediaItemEntity> = emptyList(),
    val recentlyPlayed: List<MediaItemEntity> = emptyList(),
    val folders: List<FolderSourceEntity> = emptyList(),
    val playlists: List<PlaylistWithSummary> = emptyList(),
    val searchQuery: String = "",
    val musicFilter: MusicFilterTab = MusicFilterTab.ALL,
    val videoSort: VideoSortOrder = VideoSortOrder.RECENT,
    val selectedFolderFilter: String? = null,
    val isScanning: Boolean = false,
    val scannedCount: Int = 0
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AuraPlayApplication
    private val repository = app.mediaRepository
    private val preferences = app.playerPreferences

    private val _searchQuery = MutableStateFlow("")
    private val _musicFilter = MutableStateFlow(MusicFilterTab.ALL)
    private val _videoSort = MutableStateFlow(VideoSortOrder.RECENT)
    private val _selectedFolderFilter = MutableStateFlow<String?>(null)
    private val _isScanning = MutableStateFlow(false)
    private val _scannedCount = MutableStateFlow(0)
    private val _isMatchingMetadata = MutableStateFlow(false)
    val isMatchingMetadata: StateFlow<Boolean> = _isMatchingMetadata.asStateFlow()
    private val autoMatchedUris = mutableSetOf<String>()
    private var startupScanDone = false

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val themeStyle: StateFlow<AppThemeStyle> = preferences.settingsFlow
        .map { it.themeStyle }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AppThemeStyle.APPLE_DARK
        )

    val useLocalMode: StateFlow<Boolean> = preferences.useLocalModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = false
        )

    val githubRepoUrl: StateFlow<String> = preferences.githubRepoUrlFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = BuildConfig.DEFAULT_GITHUB_REPO
        )

    val autoCheckUpdates: StateFlow<Boolean> = preferences.autoCheckUpdatesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = true
        )

    val useGithubMirror: StateFlow<Boolean> = preferences.useGithubMirrorFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = true
        )

    val hasGithubToken: StateFlow<Boolean> = preferences.encryptedGithubTokenFlow
        .map { it.isNotBlank() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = false
        )

    private val _updateCheckState = MutableStateFlow<AppUpdateCheckState>(AppUpdateCheckState.Idle)
    val updateCheckState: StateFlow<AppUpdateCheckState> = _updateCheckState.asStateFlow()
    private var startupUpdateCheckDone = false

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(
            repository.allMedia,
            repository.allMusic,
            repository.allVideos,
            repository.favorites,
            repository.recentlyPlayed
        ) { all, music, videos, favs, recent ->
            MediaCollections(all, music, videos, favs, recent)
        },
        combine(
            repository.folders,
            repository.playlists,
            _searchQuery,
            _musicFilter,
            _videoSort
        ) { folders, playlists, query, musicFilter, videoSort ->
            LibraryControls(folders, playlists, query, musicFilter, videoSort)
        },
        combine(
            _selectedFolderFilter,
            _isScanning,
            _scannedCount
        ) { folderFilter, scanning, count ->
            Triple(folderFilter, scanning, count)
        }
    ) { collections, controls, scanTriple ->
        val q = controls.query.trim().lowercase()
        val filteredMusic = collections.music.filter { item ->
            (q.isEmpty() || item.title.lowercase().contains(q) ||
                item.artist.lowercase().contains(q) ||
                item.album.lowercase().contains(q) ||
                item.folderName.lowercase().contains(q))
        }
        val folderFilter = scanTriple.first
        val filteredVideos = collections.videos
            .filter { item ->
                (folderFilter == null || item.folderName == folderFilter) &&
                    (q.isEmpty() || item.title.lowercase().contains(q) ||
                        item.folderName.lowercase().contains(q))
            }
            .let { list ->
                when (controls.videoSort) {
                    VideoSortOrder.RECENT -> list.sortedByDescending { it.addedAt }
                    VideoSortOrder.NAME -> list.sortedBy { it.title.lowercase() }
                    VideoSortOrder.DURATION -> list.sortedByDescending { it.durationMs }
                }
            }

        LibraryUiState(
            allMedia = collections.all,
            music = filteredMusic,
            videos = filteredVideos,
            favorites = collections.favorites,
            recentlyPlayed = collections.recent,
            folders = controls.folders,
            playlists = controls.playlists,
            searchQuery = controls.query,
            musicFilter = controls.musicFilter,
            videoSort = controls.videoSort,
            selectedFolderFilter = folderFilter,
            isScanning = scanTriple.second,
            scannedCount = scanTriple.third
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LibraryUiState()
    )

    fun observePlaylistItems(playlistId: Long): Flow<List<MediaItemEntity>> =
        repository.observePlaylistItems(playlistId)

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setMusicFilter(tab: MusicFilterTab) {
        _musicFilter.value = tab
    }

    fun setVideoSort(sort: VideoSortOrder) {
        _videoSort.value = sort
    }

    fun setSelectedFolderFilter(folderName: String?) {
        _selectedFolderFilter.value = folderName
    }

    fun setThemeStyle(style: AppThemeStyle) {
        viewModelScope.launch {
            preferences.setThemeStyle(style)
            _events.tryEmit("已切换主题：${style.displayName}")
        }
    }

    fun runAutoScanOnStartup() {
        if (startupScanDone || _isScanning.value) return
        startupScanDone = true
        viewModelScope.launch {
            if (preferences.hasCompletedInitialScan()) return@launch
            _isScanning.value = true
            _scannedCount.value = 0
            runCatching {
                val count = repository.autoScanOnStartup()
                _scannedCount.value = count
                preferences.setInitialScanCompleted(true)
            }
            _isScanning.value = false
        }
    }

    fun manualScanLocalMedia() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            _scannedCount.value = 0
            val count = runCatching {
                val found = repository.autoScanOnStartup()
                preferences.setInitialScanCompleted(true)
                found
            }.getOrDefault(0)
            _scannedCount.value = count
            _isScanning.value = false
            _events.tryEmit(
                if (count > 0) "扫描完成，共索引 $count 个本地媒体文件"
                else "未发现新的可访问本地媒体，可点击「导入文件夹」授权音乐/视频目录"
            )
        }
    }

    fun importLyricsFile(mediaUri: String, lrcUri: Uri, onResult: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val text = app.localMediaScanner.readTextUri(lrcUri)
            if (text.isNullOrBlank()) {
                _events.tryEmit("无法读取该歌词文件")
                onResult(null)
            } else {
                repository.updateLyrics(mediaUri, text)
                _events.tryEmit("歌词导入成功")
                onResult(text)
            }
        }
    }

    fun setUseLocalMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUseLocalMode(enabled)
        }
    }

    fun saveGithubRepoUrl(rawInput: String) {
        val trimmed = rawInput.trim()
        viewModelScope.launch {
            if (trimmed.isEmpty()) {
                preferences.setGithubRepoUrl("")
                _updateCheckState.value = AppUpdateCheckState.Idle
                _events.tryEmit("已清空 GitHub 仓库地址")
                return@launch
            }
            val parsed = AppUpdateChecker.parseGitHubRepo(trimmed)
            if (parsed == null) {
                _updateCheckState.value = AppUpdateCheckState.Error(
                    "仓库地址格式不正确，请填写 https://github.com/用户名/仓库名 或 用户名/仓库名"
                )
                _events.tryEmit("仓库地址格式不正确")
                return@launch
            }
            preferences.setGithubRepoUrl(parsed.htmlUrl)
            _updateCheckState.value = AppUpdateCheckState.Idle
            _events.tryEmit("已保存 GitHub 仓库：${parsed.owner}/${parsed.repo}")
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoCheckUpdates(enabled)
        }
    }

    fun setUseGithubMirror(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUseGithubMirror(enabled)
        }
    }

    fun saveGithubToken(plainToken: String) {
        val trimmed = plainToken.trim()
        viewModelScope.launch {
            if (trimmed.isEmpty()) {
                preferences.setEncryptedGithubToken("")
                _events.tryEmit("已清除 GitHub 私有仓库 Token")
            } else {
                val encrypted = app.credentialVault.encrypt(trimmed)
                preferences.setEncryptedGithubToken(encrypted)
                _events.tryEmit("已加密保存 GitHub Token")
            }
        }
    }

    fun runStartupUpdateCheckIfEnabled() {
        if (startupUpdateCheckDone) return
        viewModelScope.launch {
            val enabled = preferences.autoCheckUpdatesFlow.first()
            val repo = preferences.githubRepoUrlFlow.first()
            if (!enabled || repo.isBlank()) return@launch
            checkForUpdatesInternal(silent = true, repoUrlOverride = null)
        }
    }

    fun checkForUpdates(silent: Boolean = false, repoUrlOverride: String? = null) {
        viewModelScope.launch {
            checkForUpdatesInternal(silent = silent, repoUrlOverride = repoUrlOverride)
        }
    }

    private suspend fun checkForUpdatesInternal(silent: Boolean, repoUrlOverride: String?) {
        val repoToUse = if (!repoUrlOverride.isNullOrBlank()) {
            val parsed = AppUpdateChecker.parseGitHubRepo(repoUrlOverride)
            if (parsed == null) {
                if (!silent) {
                    _updateCheckState.value = AppUpdateCheckState.Error(
                        "仓库地址格式不正确，请填写 https://github.com/用户名/仓库名 或 用户名/仓库名"
                    )
                }
                return
            }
            preferences.setGithubRepoUrl(parsed.htmlUrl)
            parsed.htmlUrl
        } else {
            preferences.githubRepoUrlFlow.first().trim()
        }

        if (repoToUse.isBlank()) {
            if (!silent) {
                _updateCheckState.value = AppUpdateCheckState.Error(
                    "请先填写并保存你的 GitHub 仓库地址（例如 https://github.com/xfkw/AuraPlay）"
                )
            }
            return
        }

        if (!silent) {
            _updateCheckState.value = AppUpdateCheckState.Checking
        }

        val encryptedToken = preferences.encryptedGithubTokenFlow.first()
        val plainToken = if (encryptedToken.isNotBlank()) {
            runCatching { app.credentialVault.decrypt(encryptedToken) }.getOrNull()
        } else null
        val allowMirror = preferences.useGithubMirrorFlow.first()

        val result = app.appUpdateChecker.checkLatestRelease(
            repoUrlOrSlug = repoToUse,
            currentVersionName = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE,
            githubToken = plainToken,
            allowMirrorFallback = allowMirror
        )
        result.onSuccess { release ->
            startupUpdateCheckDone = true
            if (release != null && release.isNewerVersion) {
                _updateCheckState.value = AppUpdateCheckState.Available(release)
                if (silent) {
                    _events.tryEmit("发现新版本 ${release.tagName}，点击顶部横幅或「关于与更新」前往下载")
                }
            } else {
                _updateCheckState.value = AppUpdateCheckState.UpToDate(release)
                if (!silent) {
                    _events.tryEmit(
                        if (release == null) "该仓库暂无已发布的 Release 版本"
                        else "当前 v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) 已是最新版本"
                    )
                }
            }
        }.onFailure { err ->
            val msg = err.message ?: "检查更新失败，请检查网络连接"
            if (!silent) {
                _updateCheckState.value = AppUpdateCheckState.Error(msg)
                _events.tryEmit(msg)
            } else {
                // Record error only if we have never succeeded, so opening About sheet immediately explains why background check failed
                if (_updateCheckState.value is AppUpdateCheckState.Idle) {
                    _updateCheckState.value = AppUpdateCheckState.Error("后台自动检查未成功：$msg")
                }
            }
        }
    }

    fun matchOnlineCoverAndLyrics(
        media: MediaItemEntity,
        silent: Boolean = false,
        forceRefresh: Boolean = false,
        onMatched: (thumbnailPath: String?, lyricsText: String?) -> Unit = { _, _ -> }
    ) {
        if (media.mediaType != MediaType.AUDIO) {
            if (!silent) _events.tryEmit("仅支持为音频曲目在线匹配封面与歌词")
            return
        }
        val isLiveRadio = media.durationMs <= 0L &&
            (media.uri.startsWith("http://", ignoreCase = true) || media.uri.startsWith("https://", ignoreCase = true))
        if (isLiveRadio) {
            if (!silent) _events.tryEmit("在线电台直播流暂不支持按曲目匹配歌词")
            return
        }

        val needCover = forceRefresh || media.thumbnailPath.isNullOrBlank()
        val needLyrics = forceRefresh || media.lyricsText.isNullOrBlank()
        if (!needCover && !needLyrics) {
            if (!silent) _events.tryEmit("当前歌曲已有封面与歌词")
            return
        }

        if (silent && autoMatchedUris.contains(media.uri)) return
        autoMatchedUris.add(media.uri)
        if (_isMatchingMetadata.value && !silent) return

        viewModelScope.launch {
            if (!silent) _isMatchingMetadata.value = true
            try {
                val result = app.onlineMetadataMatcher.matchCoverAndLyrics(
                    rawTitle = media.title,
                    rawArtist = media.artist,
                    rawAlbum = media.album,
                    durationMs = media.durationMs,
                    cacheKey = media.uri,
                    needCover = needCover,
                    needLyrics = needLyrics
                )
                if (result.matchedCover && !result.thumbnailPath.isNullOrBlank()) {
                    repository.updateThumbnailPath(media.uri, result.thumbnailPath)
                }
                if (result.matchedLyrics && !result.lyricsText.isNullOrBlank()) {
                    repository.updateLyrics(media.uri, result.lyricsText)
                }
                if (result.matchedCover || result.matchedLyrics) {
                    onMatched(result.thumbnailPath, result.lyricsText)
                }
                if (!silent) {
                    val msg = when {
                        result.matchedCover && result.matchedLyrics -> "已自动匹配高清封面与同步歌词"
                        result.matchedCover -> "已自动匹配高清专辑封面"
                        result.matchedLyrics -> "已自动匹配在线歌词"
                        else -> "暂未找到匹配的在线封面或歌词，可手动导入 .lrc 文件"
                    }
                    _events.tryEmit(msg)
                }
            } catch (_: Exception) {
                if (!silent) {
                    _events.tryEmit("在线匹配失败，请检查网络连接后重试")
                }
            } finally {
                if (!silent) _isMatchingMetadata.value = false
            }
        }
    }

    fun saveLyricsText(mediaUri: String, text: String?) {
        viewModelScope.launch {
            repository.updateLyrics(mediaUri, text?.takeIf { it.isNotBlank() })
            _events.tryEmit(if (text.isNullOrBlank()) "已清空歌词" else "已保存歌词")
        }
    }

    fun importFolder(treeUri: Uri) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            _scannedCount.value = 0
            runCatching {
                val (name, count) = repository.importFolder(treeUri) { progress ->
                    _scannedCount.value = progress
                }
                if (count > 0) {
                    _events.tryEmit("已从「$name」导入 $count 个本地媒体文件")
                } else {
                    _events.tryEmit("「$name」中未发现可播放的音频或视频文件")
                }
            }.onFailure {
                _events.tryEmit("文件夹扫描失败，请确认目录访问授权有效")
            }
            _isScanning.value = false
        }
    }

    fun importFiles(uris: List<Uri>, forcedType: MediaType? = null) {
        if (uris.isEmpty() || _isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            _scannedCount.value = 0
            runCatching {
                val count = repository.importFiles(uris, forcedType) { progress ->
                    _scannedCount.value = progress
                }
                if (count > 0) {
                    _events.tryEmit("成功导入 $count 个本地媒体文件")
                } else {
                    _events.tryEmit("未识别到支持的音视频格式")
                }
            }.onFailure {
                _events.tryEmit("导入文件时发生错误")
            }
            _isScanning.value = false
        }
    }

    fun rescanAllFolders() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            _scannedCount.value = 0
            val count = runCatching {
                repository.rescanAllFolders { progress -> _scannedCount.value = progress }
            }.getOrDefault(0)
            _isScanning.value = false
            _events.tryEmit(if (count > 0) "已刷新目录，共索引 $count 个媒体文件" else "暂无已授权的文件夹可刷新")
        }
    }

    fun pruneInvalidMedia() {
        viewModelScope.launch {
            val removed = repository.pruneInaccessibleMedia()
            _events.tryEmit(if (removed > 0) "已清理 $removed 个失效的本地媒体条目" else "全部本地媒体均可正常访问")
        }
    }

    fun removeFolder(treeUri: String, name: String) {
        viewModelScope.launch {
            repository.removeFolder(treeUri)
            _events.tryEmit("已移除文件夹「$name」及其媒体索引")
        }
    }

    fun removeMedia(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.removeMediaItem(item.uri)
            _events.tryEmit("已从媒体库移除「${item.title}」")
        }
    }

    fun toggleFavorite(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(item)
        }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.createPlaylist(trimmed)
            _events.tryEmit("已创建播放列表「$trimmed」")
        }
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, trimmed)
            _events.tryEmit("已重命名为「$trimmed」")
        }
    }

    fun deletePlaylist(playlistId: Long, name: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _events.tryEmit("已删除播放列表「$name」")
        }
    }

    fun addMediaToPlaylist(playlistId: Long, playlistName: String, item: MediaItemEntity) {
        viewModelScope.launch {
            repository.addMediaToPlaylist(playlistId, item.uri)
            _events.tryEmit("已将「${item.title}」加入「$playlistName」")
        }
    }

    fun removeMediaFromPlaylist(playlistId: Long, item: MediaItemEntity) {
        viewModelScope.launch {
            repository.removeMediaFromPlaylist(playlistId, item.uri)
            _events.tryEmit("已从列表移出「${item.title}」")
        }
    }
}

private data class MediaCollections(
    val all: List<MediaItemEntity>,
    val music: List<MediaItemEntity>,
    val videos: List<MediaItemEntity>,
    val favorites: List<MediaItemEntity>,
    val recent: List<MediaItemEntity>
)

private data class LibraryControls(
    val folders: List<FolderSourceEntity>,
    val playlists: List<PlaylistWithSummary>,
    val query: String,
    val musicFilter: MusicFilterTab,
    val videoSort: VideoSortOrder
)

data class PlayerUiState(
    val currentMedia: MediaItemEntity? = null,
    val queue: List<MediaItemEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isFastForward2x: Boolean = false,
    val repeatMode: RepeatModePref = RepeatModePref.LIST,
    val shuffleEnabled: Boolean = false,
    val videoAspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val showVisualizer: Boolean = true,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    val errorMessage: String? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AuraPlayApplication
    private val repository = app.mediaRepository
    private val preferences = app.playerPreferences
    val audioEffectController = app.audioEffectController
    val sleepTimerController = app.sleepTimerController

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val _player = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = _player.asStateFlow()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val equalizerState: StateFlow<EqualizerUiState> = audioEffectController.state
    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerController.state
    val visualizerBands: StateFlow<FloatArray> = VisualizerBridge.bands

    private val _openFullPlayerEvent = MutableSharedFlow<MediaType>(extraBufferCapacity = 4)
    val openFullPlayerEvent: SharedFlow<MediaType> = _openFullPlayerEvent.asSharedFlow()

    private val _playerToast = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val playerToast: SharedFlow<String> = _playerToast.asSharedFlow()

    private var savedNormalSpeed: Float = 1.0f
    private var lastSavedPositionTick = 0L

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                persistCurrentPositionNow()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val p = _player.value
            val dur = p?.duration?.takeIf { it > 0L } ?: _uiState.value.currentMedia?.durationMs ?: 0L
            _uiState.update { it.copy(isBuffering = buffering, durationMs = dur) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentIndexFromPlayer()
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = "无法读取该本地文件，可能已被移动或权限失效"
                )
            }
            _playerToast.tryEmit("播放失败：文件可能已被移动或删除")
        }
    }

    init {
        connectMediaController()
        observeSettings()
        observeFavoriteChanges()
        startProgressTicker()
    }

    private fun connectMediaController() {
        val token = SessionToken(app, ComponentName(app, AuraMediaSessionService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    _player.value = controller
                    controller.addListener(playerListener)
                    applyStoredPreferencesToPlayer(controller)
                    syncCurrentIndexFromPlayer()
                }
            },
            ContextCompat.getMainExecutor(app)
        )
    }

    private fun observeSettings() {
        viewModelScope.launch {
            preferences.settingsFlow.collect { settings ->
                savedNormalSpeed = settings.playbackSpeed
                _uiState.update {
                    it.copy(
                        playbackSpeed = if (it.isFastForward2x) 2.0f else settings.playbackSpeed,
                        repeatMode = settings.repeatMode,
                        shuffleEnabled = settings.shuffleEnabled,
                        videoAspectMode = settings.videoAspectMode,
                        showVisualizer = settings.showVisualizerDefault
                    )
                }
                _player.value?.let { p ->
                    p.repeatMode = when (settings.repeatMode) {
                        RepeatModePref.LIST -> Player.REPEAT_MODE_ALL
                        RepeatModePref.ONE -> Player.REPEAT_MODE_ONE
                        RepeatModePref.OFF -> Player.REPEAT_MODE_OFF
                    }
                    p.shuffleModeEnabled = settings.shuffleEnabled
                    if (!_uiState.value.isFastForward2x) {
                        p.playbackParameters = PlaybackParameters(settings.playbackSpeed)
                    }
                }
            }
        }
    }

    private fun applyStoredPreferencesToPlayer(player: Player) {
        viewModelScope.launch {
            val s = preferences.settingsFlow.first()
            player.repeatMode = when (s.repeatMode) {
                RepeatModePref.LIST -> Player.REPEAT_MODE_ALL
                RepeatModePref.ONE -> Player.REPEAT_MODE_ONE
                RepeatModePref.OFF -> Player.REPEAT_MODE_OFF
            }
            player.shuffleModeEnabled = s.shuffleEnabled
            player.playbackParameters = PlaybackParameters(s.playbackSpeed)
        }
    }

    private fun observeFavoriteChanges() {
        viewModelScope.launch {
            repository.allMedia.collect { list ->
                val map = list.associateBy { it.uri }
                _uiState.update { state ->
                    val updatedQueue = state.queue.mapNotNull { map[it.uri] ?: it }
                    val updatedCurrent = state.currentMedia?.let { map[it.uri] ?: it }
                    state.copy(
                        queue = updatedQueue,
                        currentMedia = updatedCurrent
                    )
                }
            }
        }
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (isActive) {
                val p = _player.value
                if (p != null && p.mediaItemCount > 0) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it > 0L } ?: _uiState.value.currentMedia?.durationMs ?: 0L
                    _uiState.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = p.isPlaying
                        )
                    }
                    val now = System.currentTimeMillis()
                    if (p.isPlaying && now - lastSavedPositionTick >= 4_000L) {
                        lastSavedPositionTick = now
                        val uri = _uiState.value.currentMedia?.uri
                        if (uri != null) {
                            repository.updatePlaybackProgress(uri, pos)
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun syncCurrentIndexFromPlayer() {
        val p = _player.value ?: return
        val mediaId = p.currentMediaItem?.mediaId ?: return
        val queue = _uiState.value.queue
        val idx = queue.indexOfFirst { it.uri == mediaId }
        if (idx >= 0) {
            val current = queue[idx]
            _uiState.update {
                it.copy(
                    currentIndex = idx,
                    currentMedia = current,
                    durationMs = p.duration.takeIf { d -> d > 0L } ?: current.durationMs,
                    videoWidth = if (current.width > 0) current.width else it.videoWidth,
                    videoHeight = if (current.height > 0) current.height else it.videoHeight,
                    errorMessage = null
                )
            }
        } else {
            viewModelScope.launch {
                val entity = repository.getMediaByUri(mediaId)
                if (entity != null) {
                    _uiState.update {
                        it.copy(
                            currentMedia = entity,
                            queue = if (it.queue.isEmpty()) listOf(entity) else it.queue,
                            currentIndex = 0,
                            durationMs = p.duration.takeIf { d -> d > 0L } ?: entity.durationMs
                        )
                    }
                }
            }
        }
    }

    fun playQueue(
        items: List<MediaItemEntity>,
        startIndex: Int = 0,
        openPlayerScreen: Boolean = true,
        resumeFromSavedPosition: Boolean = true
    ) {
        if (items.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        val target = items[safeIndex]

        viewModelScope.launch {
            val isRemoteStream = target.uri.startsWith("auradav://") ||
                target.uri.startsWith("aurasmb://") ||
                target.uri.startsWith("http://") ||
                target.uri.startsWith("https://")
            if (!isRemoteStream && !repository.isUriAccessible(target.uri)) {
                _playerToast.tryEmit("「${target.title}」文件不可访问，请重新导入对应文件夹")
                return@launch
            }
            val p = _player.value
            if (p == null) {
                _playerToast.tryEmit("播放引擎初始化中，请稍候重试")
                return@launch
            }

            val media3Items = items.map { entity ->
                val extras = Bundle().apply {
                    putString("mediaType", entity.mediaType.name)
                }
                val artworkUri = entity.thumbnailPath?.let { path ->
                    if (path.startsWith("http://", ignoreCase = true) || path.startsWith("https://", ignoreCase = true)) {
                        Uri.parse(path)
                    } else {
                        Uri.fromFile(java.io.File(path))
                    }
                }
                val metadata = MediaMetadata.Builder()
                    .setTitle(entity.title)
                    .setArtist(entity.artist)
                    .setAlbumTitle(entity.album)
                    .setArtworkUri(artworkUri)
                    .setExtras(extras)
                    .build()
                MediaItem.Builder()
                    .setMediaId(entity.uri)
                    .setUri(Uri.parse(entity.uri))
                    .setMediaMetadata(metadata)
                    .build()
            }

            val shouldResume = resumeFromSavedPosition &&
                target.lastPositionMs > 3_000L &&
                (target.durationMs <= 0L || target.lastPositionMs < target.durationMs - 5_000L)
            val startPos = if (shouldResume) target.lastPositionMs else 0L

            _uiState.update {
                it.copy(
                    queue = items,
                    currentIndex = safeIndex,
                    currentMedia = target,
                    positionMs = startPos,
                    durationMs = target.durationMs,
                    videoWidth = if (target.width > 0) target.width else 16,
                    videoHeight = if (target.height > 0) target.height else 9,
                    errorMessage = null
                )
            }

            p.setMediaItems(media3Items, safeIndex, startPos)
            p.prepare()
            p.play()
            repository.updatePlaybackProgress(target.uri, startPos)

            if (openPlayerScreen) {
                _openFullPlayerEvent.tryEmit(target.mediaType)
            }
        }
    }

    fun playQueueIndex(index: Int) {
        val p = _player.value ?: return
        val q = _uiState.value.queue
        if (index !in q.indices) return
        persistCurrentPositionNow()
        val target = q[index]
        _uiState.update {
            it.copy(
                currentIndex = index,
                currentMedia = target,
                positionMs = 0L,
                durationMs = target.durationMs,
                videoWidth = if (target.width > 0) target.width else it.videoWidth,
                videoHeight = if (target.height > 0) target.height else it.videoHeight,
                errorMessage = null
            )
        }
        if (p.mediaItemCount > index) {
            p.seekTo(index, 0L)
            if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
                p.prepare()
            }
            p.play()
        } else {
            playQueue(q, index, openPlayerScreen = false, resumeFromSavedPosition = false)
        }
    }

    fun togglePlayPause() {
        val p = _player.value ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_ENDED) {
                p.seekTo(0L)
            }
            p.play()
        }
    }

    fun pausePlayback() {
        _player.value?.pause()
    }

    fun skipNext() {
        val p = _player.value ?: return
        val q = _uiState.value.queue
        if (q.isEmpty()) return
        if (q.size == 1) {
            p.seekTo(0L)
            p.play()
            return
        }
        val currentIdx = _uiState.value.currentIndex.coerceIn(0, q.lastIndex)
        val nextIdx = if (p.shuffleModeEnabled && p.nextMediaItemIndex != C.INDEX_UNSET && p.nextMediaItemIndex in q.indices) {
            p.nextMediaItemIndex
        } else {
            (currentIdx + 1) % q.size
        }
        playQueueIndex(nextIdx)
    }

    fun skipPrevious() {
        val p = _player.value ?: return
        val q = _uiState.value.queue
        if (q.isEmpty()) return
        if (q.size == 1) {
            p.seekTo(0L)
            p.play()
            return
        }
        val currentIdx = _uiState.value.currentIndex.coerceIn(0, q.lastIndex)
        val prevIdx = if (p.shuffleModeEnabled && p.previousMediaItemIndex != C.INDEX_UNSET && p.previousMediaItemIndex in q.indices) {
            p.previousMediaItemIndex
        } else if (currentIdx > 0) {
            currentIdx - 1
        } else {
            q.lastIndex
        }
        playQueueIndex(prevIdx)
    }

    fun seekTo(positionMs: Long) {
        val p = _player.value ?: return
        val clamped = positionMs.coerceIn(0L, _uiState.value.durationMs.coerceAtLeast(1L))
        p.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_uiState.value.positionMs + deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        savedNormalSpeed = clamped
        _player.value?.playbackParameters = PlaybackParameters(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped, isFastForward2x = false) }
        viewModelScope.launch { preferences.setPlaybackSpeed(clamped) }
    }

    fun setTemporaryFastSpeed(enabled: Boolean) {
        val target = if (enabled) 2.0f else savedNormalSpeed
        _player.value?.playbackParameters = PlaybackParameters(target)
        _uiState.update { it.copy(playbackSpeed = target, isFastForward2x = enabled) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatModePref.LIST -> RepeatModePref.ONE
            RepeatModePref.ONE -> RepeatModePref.OFF
            RepeatModePref.OFF -> RepeatModePref.LIST
        }
        viewModelScope.launch { preferences.setRepeatMode(next) }
        val msg = when (next) {
            RepeatModePref.LIST -> "列表循环"
            RepeatModePref.ONE -> "单曲循环"
            RepeatModePref.OFF -> "顺序播放"
        }
        _playerToast.tryEmit(msg)
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        viewModelScope.launch { preferences.setShuffleEnabled(next) }
        _playerToast.tryEmit(if (next) "已开启随机播放" else "已关闭随机播放")
    }

    fun cycleVideoAspectMode() {
        val next = when (_uiState.value.videoAspectMode) {
            VideoAspectMode.FIT -> VideoAspectMode.FILL
            VideoAspectMode.FILL -> VideoAspectMode.ZOOM
            VideoAspectMode.ZOOM -> VideoAspectMode.FIT
        }
        viewModelScope.launch { preferences.setVideoAspectMode(next) }
    }

    fun toggleVisualizerView() {
        val next = !_uiState.value.showVisualizer
        viewModelScope.launch { preferences.setShowVisualizer(next) }
    }

    fun toggleFavoriteCurrent() {
        val current = _uiState.value.currentMedia ?: return
        viewModelScope.launch {
            repository.toggleFavorite(current)
        }
    }

    fun updateCurrentTrackLyrics(lyricsText: String?) {
        val current = _uiState.value.currentMedia ?: return
        val normalized = lyricsText?.takeIf { it.isNotBlank() }
        _uiState.update { state ->
            val updatedQueue = state.queue.map {
                if (it.uri == current.uri) it.copy(lyricsText = normalized) else it
            }
            state.copy(
                currentMedia = state.currentMedia?.copy(lyricsText = normalized),
                queue = updatedQueue
            )
        }
        viewModelScope.launch {
            repository.updateLyrics(current.uri, normalized)
        }
    }

    fun updateCurrentTrackMetadata(uri: String, thumbnailPath: String?, lyricsText: String?) {
        val newThumb = thumbnailPath?.takeIf { it.isNotBlank() }
        val newLyrics = lyricsText?.takeIf { it.isNotBlank() }
        if (newThumb == null && newLyrics == null) return
        _uiState.update { state ->
            val updatedQueue = state.queue.map { item ->
                if (item.uri == uri) {
                    item.copy(
                        thumbnailPath = newThumb ?: item.thumbnailPath,
                        lyricsText = newLyrics ?: item.lyricsText
                    )
                } else {
                    item
                }
            }
            val updatedCurrent = state.currentMedia?.let { cur ->
                if (cur.uri == uri) {
                    cur.copy(
                        thumbnailPath = newThumb ?: cur.thumbnailPath,
                        lyricsText = newLyrics ?: cur.lyricsText
                    )
                } else {
                    cur
                }
            }
            state.copy(
                currentMedia = updatedCurrent,
                queue = updatedQueue
            )
        }
    }

    // Equalizer pass-through
    fun setEqEnabled(enabled: Boolean) = audioEffectController.setEnabled(enabled)
    fun selectEqPreset(preset: EqualizerPreset) = audioEffectController.selectPreset(preset)
    fun setEqBandLevel(index: Int, levelMb: Int) = audioEffectController.setBandLevel(index, levelMb)
    fun setBassBoost(strength: Int) = audioEffectController.setBassBoost(strength)
    fun resetEqualizer() = audioEffectController.reset()

    // Sleep timer pass-through
    fun startSleepTimer(minutes: Int) {
        sleepTimerController.startCountdown(minutes)
        _playerToast.tryEmit("睡眠定时器：$minutes 分钟后自动暂停")
    }

    fun startSleepTimerEndOfTrack() {
        sleepTimerController.startEndOfTrack()
        _playerToast.tryEmit("将在当前曲目播完后停止")
    }

    fun cancelSleepTimer() {
        sleepTimerController.cancel()
        _playerToast.tryEmit("已关闭睡眠定时器")
    }

    private fun persistCurrentPositionNow() {
        val uri = _uiState.value.currentMedia?.uri ?: return
        val pos = _player.value?.currentPosition?.coerceAtLeast(0L) ?: _uiState.value.positionMs
        viewModelScope.launch {
            repository.updatePlaybackProgress(uri, pos)
        }
    }

    override fun onCleared() {
        persistCurrentPositionNow()
        _player.value?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
