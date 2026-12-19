package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CustomAudioSourceEntity
import com.example.data.local.MediaItemEntity
import com.example.firebase.AiMusicNote
import com.example.firebase.CloudAudioSource
import com.example.firebase.CloudFavorite
import com.example.firebase.CloudMediaRepository
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val AI_TAG = "GeminiAiViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

sealed interface GeminiAiUiState {
    data object Idle : GeminiAiUiState
    data object Loading : GeminiAiUiState
    data class Streaming(
        val text: String,
        val trackTitle: String,
        val promptType: String,
        val promptText: String
    ) : GeminiAiUiState

    data class Success(
        val text: String,
        val trackTitle: String,
        val promptType: String,
        val promptText: String
    ) : GeminiAiUiState

    data class Error(val message: String) : GeminiAiUiState
}

class CloudSyncViewModel(
    private val repository: CloudMediaRepository,
    val currentUserId: String
) : ViewModel() {

    val favoritesState: StateFlow<CloudUiState<List<CloudFavorite>>> =
        repository.observeCloudFavorites()
            .map<List<CloudFavorite>, CloudUiState<List<CloudFavorite>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "无法读取云端收藏"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudUiState.Loading
            )

    val sourcesState: StateFlow<CloudUiState<List<CloudAudioSource>>> =
        repository.observeCloudSources()
            .map<List<CloudAudioSource>, CloudUiState<List<CloudAudioSource>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "无法读取云端音源"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudUiState.Loading
            )

    val aiNotesState: StateFlow<CloudUiState<List<AiMusicNote>>> =
        repository.observeAiNotes()
            .map<List<AiMusicNote>, CloudUiState<List<AiMusicNote>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "无法读取云端 AI 笔记"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = CloudUiState.Loading
            )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun syncFavoritesToCloud(items: List<MediaItemEntity>) {
        if (_isSyncing.value) return
        if (items.isEmpty()) {
            _events.tryEmit("本地暂无收藏项可备份")
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            var successCount = 0
            var lastError: String? = null
            for (item in items) {
                val res = repository.upsertCloudFavorite(
                    uniqueKey = "${item.title}|${item.artist}|${item.mediaType.name}",
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    mediaType = item.mediaType.name,
                    sourceLabel = item.folderName.ifBlank { "本地媒体" },
                    durationMs = item.durationMs
                )
                if (res.isSuccess) {
                    successCount++
                } else {
                    lastError = res.exceptionOrNull()?.localizedMessage
                }
            }
            _isSyncing.value = false
            if (successCount > 0) {
                _events.tryEmit("已同步 $successCount 项收藏到云端 Firestore")
            } else {
                _events.tryEmit("云端收藏同步失败：${lastError ?: "请检查网络或权限"}")
            }
        }
    }

    fun deleteCloudFavorite(favoriteId: String) {
        viewModelScope.launch {
            repository.deleteCloudFavorite(favoriteId)
                .onSuccess { _events.tryEmit("已删除云端收藏记录") }
                .onFailure { err -> _events.tryEmit("删除失败：${err.localizedMessage ?: "未知错误"}") }
        }
    }

    fun syncSourcesToCloud(sources: List<CustomAudioSourceEntity>) {
        if (_isSyncing.value) return
        val userSources = sources.filter { !it.isBuiltIn }.ifEmpty { sources }
        if (userSources.isEmpty()) {
            _events.tryEmit("暂无音源可备份")
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            var successCount = 0
            var lastError: String? = null
            for (src in userSources) {
                val res = repository.upsertCloudSource(
                    name = src.name,
                    sourceType = src.sourceType.name,
                    endpointUrl = src.endpointUrl,
                    playUrlTemplate = src.playUrlTemplate,
                    lyricUrlTemplate = src.lyricUrlTemplate
                )
                if (res.isSuccess) {
                    successCount++
                } else {
                    lastError = res.exceptionOrNull()?.localizedMessage
                }
            }
            _isSyncing.value = false
            if (successCount > 0) {
                _events.tryEmit("已同步 $successCount 个音源配置到云端")
            } else {
                _events.tryEmit("音源同步失败：${lastError ?: "请检查网络或权限"}")
            }
        }
    }

    fun deleteCloudSource(sourceId: String) {
        viewModelScope.launch {
            repository.deleteCloudSource(sourceId)
                .onSuccess { _events.tryEmit("已移除云端音源记录") }
                .onFailure { err -> _events.tryEmit("移除失败：${err.localizedMessage ?: "未知错误"}") }
        }
    }

    fun saveAiNote(
        trackTitle: String,
        promptType: String,
        promptText: String,
        responseText: String
    ) {
        viewModelScope.launch {
            repository.saveAiNote(trackTitle, promptType, promptText, responseText)
                .onSuccess { _events.tryEmit("已保存 AI 音乐笔记到云端") }
                .onFailure { err -> _events.tryEmit("保存失败：${err.localizedMessage ?: "请检查网络"}") }
        }
    }

    fun deleteAiNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteAiNote(noteId)
                .onSuccess { _events.tryEmit("已删除云端 AI 笔记") }
                .onFailure { err -> _events.tryEmit("删除失败：${err.localizedMessage ?: "未知错误"}") }
        }
    }
}

class GeminiAiViewModel : ViewModel() {

    private val musicCuratorInstruction = content {
        text(
            "你是 AuraPlay 声影内置的资深音乐与声学助手。请使用清晰、优雅、精炼的简体中文回复，" +
                "擅长歌曲风格赏析、歌词意境翻译与解读、以及面向 5 段均衡器（60Hz/230Hz/910Hz/3.6kHz/14kHz）与低音增强的实用调音建议。" +
                "输出结构清晰、段落简洁，适合在移动端播放器底部卡片中阅读。"
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = musicCuratorInstruction
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<GeminiAiUiState>(GeminiAiUiState.Idle)
    val uiState: StateFlow<GeminiAiUiState> = _uiState.asStateFlow()

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(AI_TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun analyzeTrack(track: MediaItemEntity?) {
        val title = track?.title ?: "当前歌单氛围"
        val artist = track?.artist?.ifBlank { "未知歌手" } ?: "综合曲库"
        val album = track?.album?.ifBlank { "未分类" } ?: "AuraPlay"
        val prompt = if (track != null) {
            "请为歌曲《$title》（歌手：$artist，专辑/来源：$album）写一段沉浸式赏析：包含音乐风格、氛围关键词、适合的聆听场景（如夜间独处、高速驾驶或影院放松），字数控制在 220 字以内。"
        } else {
            "请为深夜驾驶和居家 Hi-Fi 聆听推荐 3 种不同风格的听歌氛围方案，并给出每种氛围适合的曲风标签。"
        }
        runStreamingPrompt(
            prompt = prompt,
            trackTitle = title,
            promptType = "INSIGHT"
        )
    }

    fun analyzeLyrics(track: MediaItemEntity?) {
        val title = track?.title ?: "歌词意境解读"
        val lyrics = track?.lyricsText?.trim().orEmpty()
        val prompt = if (lyrics.isNotBlank()) {
            "以下是《$title》的歌词片段，请提炼核心情感主题、意象亮点，并在包含外语时提供流畅的中文意译：\n\n${lyrics.take(1200)}"
        } else if (track != null) {
            "歌曲《$title》（歌手：${track.artist}）当前未加载本地 LRC 歌词。请基于这首歌的标题与风格，给出一段聆听时的意境导读与情绪提示。"
        } else {
            "请介绍如何整理和同步本地 LRC 时间轴歌词，让车机和手机端都能获得最佳沉浸体验。"
        }
        runStreamingPrompt(
            prompt = prompt,
            trackTitle = title,
            promptType = "LYRICS"
        )
    }

    fun recommendEq(track: MediaItemEntity?) {
        val title = track?.title ?: "通用影院调音"
        val artist = track?.artist?.ifBlank { "未知歌手" } ?: "综合曲风"
        val prompt = "请为《$title》（$artist）推荐一套 5 段均衡器调节建议（60Hz / 230Hz / 910Hz / 3.6kHz / 14kHz 的增益 dB 方向）以及低音增强比例，并分别说明手机耳机与车载音响的微调要点。"
        runStreamingPrompt(
            prompt = prompt,
            trackTitle = title,
            promptType = "EQ_ADVICE"
        )
    }

    fun askCustomPrompt(userPrompt: String, currentTrack: MediaItemEntity?) {
        val clean = userPrompt.trim()
        if (clean.isEmpty()) return
        val contextPrefix = currentTrack?.let {
            "当前正在播放：《${it.title}》- ${it.artist}。\n"
        }.orEmpty()
        runStreamingPrompt(
            prompt = "$contextPrefix$clean",
            trackTitle = currentTrack?.title ?: "AI 音乐对话",
            promptType = "CUSTOM"
        )
    }

    fun resetState() {
        _uiState.value = GeminiAiUiState.Idle
    }

    private fun runStreamingPrompt(
        prompt: String,
        trackTitle: String,
        promptType: String
    ) {
        viewModelScope.launch {
            try {
                val fullText = runWithFallback { model ->
                    _uiState.value = GeminiAiUiState.Loading
                    val accumulated = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            _uiState.value = GeminiAiUiState.Streaming(
                                text = accumulated.toString(),
                                trackTitle = trackTitle,
                                promptType = promptType,
                                promptText = prompt
                            )
                        }
                    }
                    accumulated.toString()
                }
                if (fullText.isNotBlank()) {
                    _uiState.value = GeminiAiUiState.Success(
                        text = fullText,
                        trackTitle = trackTitle,
                        promptType = promptType,
                        promptText = prompt
                    )
                } else {
                    _uiState.value = GeminiAiUiState.Error("模型返回了空内容，请重试。")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(AI_TAG, "Gemini streaming timed out after fallback attempt", e)
                _uiState.value = GeminiAiUiState.Error("AI 响应超时，请检查网络连接后重试。")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AI_TAG, "Gemini streaming generation failed", e)
                _uiState.value = GeminiAiUiState.Error(
                    e.localizedMessage ?: "Gemini 生成失败，请稍后重试。"
                )
            }
        }
    }
}
