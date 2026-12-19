package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.playerDataStore: DataStore<Preferences> by preferencesDataStore(name = "auraplay_prefs")

enum class AppThemeStyle(
    val displayName: String,
    val subtitle: String,
    val isLight: Boolean
) {
    APPLE_DARK("Apple 暗夜液态", "经典深色毛玻璃与苹果红微光", false),
    APPLE_LIGHT("Apple 极简纯白", "通透明亮浅色质感与高对比排印", true),
    COCKPIT_OLED("车机曜黑夜驾", "纯黑 OLED 防眩光驾驶舱配色", false),
    VINYL_AMBER("黑胶琥珀暖调", "复古模拟温润黑胶与琥珀金光", false),
    AURORA_VIOLET("极光星云渐变", "深空靛紫氛围与霓虹星云点缀", false)
}

enum class RepeatModePref {
    LIST,
    ONE,
    OFF
}

enum class VideoAspectMode {
    FIT,
    FILL,
    ZOOM
}

enum class EqualizerPreset(val label: String, val bandRatios: List<Float>, val bassStrength: Int) {
    FLAT("原声", listOf(0f, 0f, 0f, 0f, 0f), 0),
    CINEMA_BASS("影院低音", listOf(0.65f, 0.40f, 0.05f, 0.20f, 0.35f), 650),
    VOCAL_CLEAR("人声清晰", listOf(-0.20f, 0.15f, 0.55f, 0.45f, 0.15f), 150),
    ROCK_LIVE("摇滚现场", listOf(0.45f, 0.25f, -0.10f, 0.35f, 0.55f), 450),
    CLASSICAL("古典厅堂", listOf(0.35f, 0.15f, -0.05f, 0.25f, 0.40f), 200),
    NIGHT_SOFT("深夜轻柔", listOf(-0.30f, 0.10f, 0.20f, -0.15f, -0.35f), 100),
    CUSTOM("自定义", listOf(0f, 0f, 0f, 0f, 0f), 0)
}

data class PlayerSettings(
    val themeStyle: AppThemeStyle = AppThemeStyle.APPLE_DARK,
    val eqEnabled: Boolean = false,
    val eqPreset: EqualizerPreset = EqualizerPreset.FLAT,
    val customBandLevels: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: RepeatModePref = RepeatModePref.LIST,
    val shuffleEnabled: Boolean = false,
    val videoAspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val showVisualizerDefault: Boolean = true
)

class PlayerPreferences(private val context: Context) {
    private object Keys {
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val SHUFFLE = booleanPreferencesKey("shuffle")
        val VIDEO_ASPECT = stringPreferencesKey("video_aspect")
        val SHOW_VISUALIZER = booleanPreferencesKey("show_visualizer")
        val HAS_COMPLETED_INITIAL_SCAN = booleanPreferencesKey("has_completed_initial_scan")
        val HAS_SEEDED_BUILTIN_SOURCES = booleanPreferencesKey("has_seeded_builtin_sources")
        val USE_LOCAL_MODE = booleanPreferencesKey("use_local_mode")
        val GITHUB_REPO_URL = stringPreferencesKey("github_repo_url")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val USE_GITHUB_MIRROR = booleanPreferencesKey("use_github_mirror")
        val ENCRYPTED_GITHUB_TOKEN = stringPreferencesKey("encrypted_github_token")
    }

    val settingsFlow: Flow<PlayerSettings> = context.playerDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_STYLE] ?: AppThemeStyle.APPLE_DARK.name
        val theme = runCatching { AppThemeStyle.valueOf(themeName) }.getOrDefault(AppThemeStyle.APPLE_DARK)
        val presetName = prefs[Keys.EQ_PRESET] ?: EqualizerPreset.FLAT.name
        val preset = runCatching { EqualizerPreset.valueOf(presetName) }.getOrDefault(EqualizerPreset.FLAT)
        val rawBands = prefs[Keys.EQ_BANDS].orEmpty()
        val bands = if (rawBands.isBlank()) {
            emptyList()
        } else {
            rawBands.split(",").mapNotNull { it.toIntOrNull() }
        }
        val repeatName = prefs[Keys.REPEAT_MODE] ?: RepeatModePref.LIST.name
        val repeat = runCatching { RepeatModePref.valueOf(repeatName) }.getOrDefault(RepeatModePref.LIST)
        val aspectName = prefs[Keys.VIDEO_ASPECT] ?: VideoAspectMode.FIT.name
        val aspect = runCatching { VideoAspectMode.valueOf(aspectName) }.getOrDefault(VideoAspectMode.FIT)

        PlayerSettings(
            themeStyle = theme,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPreset = preset,
            customBandLevels = bands,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 0,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            repeatMode = repeat,
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false,
            videoAspectMode = aspect,
            showVisualizerDefault = prefs[Keys.SHOW_VISUALIZER] ?: true
        )
    }

    suspend fun setThemeStyle(style: AppThemeStyle) {
        context.playerDataStore.edit { it[Keys.THEME_STYLE] = style.name }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    suspend fun setEqPreset(preset: EqualizerPreset, bandLevels: List<Int>, bassStrength: Int) {
        context.playerDataStore.edit {
            it[Keys.EQ_PRESET] = preset.name
            it[Keys.EQ_BANDS] = bandLevels.joinToString(",")
            it[Keys.BASS_BOOST] = bassStrength
        }
    }

    suspend fun setCustomBandLevels(bandLevels: List<Int>) {
        context.playerDataStore.edit {
            it[Keys.EQ_PRESET] = EqualizerPreset.CUSTOM.name
            it[Keys.EQ_BANDS] = bandLevels.joinToString(",")
        }
    }

    suspend fun setBassBoost(strength: Int) {
        context.playerDataStore.edit { it[Keys.BASS_BOOST] = strength.coerceIn(0, 1000) }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.playerDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.5f) }
    }

    suspend fun setRepeatMode(mode: RepeatModePref) {
        context.playerDataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.SHUFFLE] = enabled }
    }

    suspend fun setVideoAspectMode(mode: VideoAspectMode) {
        context.playerDataStore.edit { it[Keys.VIDEO_ASPECT] = mode.name }
    }

    suspend fun setShowVisualizer(show: Boolean) {
        context.playerDataStore.edit { it[Keys.SHOW_VISUALIZER] = show }
    }

    suspend fun hasCompletedInitialScan(): Boolean =
        context.playerDataStore.data.first()[Keys.HAS_COMPLETED_INITIAL_SCAN] ?: false

    suspend fun setInitialScanCompleted(completed: Boolean) {
        context.playerDataStore.edit { it[Keys.HAS_COMPLETED_INITIAL_SCAN] = completed }
    }

    suspend fun hasSeededBuiltinSources(): Boolean =
        context.playerDataStore.data.first()[Keys.HAS_SEEDED_BUILTIN_SOURCES] ?: false

    suspend fun setBuiltinSourcesSeeded(seeded: Boolean) {
        context.playerDataStore.edit { it[Keys.HAS_SEEDED_BUILTIN_SOURCES] = seeded }
    }

    val useLocalModeFlow: Flow<Boolean> = context.playerDataStore.data.map { prefs ->
        prefs[Keys.USE_LOCAL_MODE] ?: false
    }

    suspend fun setUseLocalMode(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.USE_LOCAL_MODE] = enabled }
    }

    val githubRepoUrlFlow: Flow<String> = context.playerDataStore.data.map { prefs ->
        val saved = prefs[Keys.GITHUB_REPO_URL]?.trim().orEmpty()
        saved.ifBlank { BuildConfig.DEFAULT_GITHUB_REPO }
    }

    suspend fun setGithubRepoUrl(url: String) {
        context.playerDataStore.edit { it[Keys.GITHUB_REPO_URL] = url.trim() }
    }

    val autoCheckUpdatesFlow: Flow<Boolean> = context.playerDataStore.data.map { prefs ->
        prefs[Keys.AUTO_CHECK_UPDATES] ?: true
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    val useGithubMirrorFlow: Flow<Boolean> = context.playerDataStore.data.map { prefs ->
        prefs[Keys.USE_GITHUB_MIRROR] ?: true
    }

    suspend fun setUseGithubMirror(enabled: Boolean) {
        context.playerDataStore.edit { it[Keys.USE_GITHUB_MIRROR] = enabled }
    }

    val encryptedGithubTokenFlow: Flow<String> = context.playerDataStore.data.map { prefs ->
        prefs[Keys.ENCRYPTED_GITHUB_TOKEN] ?: ""
    }

    suspend fun setEncryptedGithubToken(encryptedToken: String) {
        context.playerDataStore.edit { it[Keys.ENCRYPTED_GITHUB_TOKEN] = encryptedToken }
    }
}
