package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.example.data.preferences.EqualizerPreset
import com.example.data.preferences.PlayerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class EqBandInfo(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int
)

data class EqualizerUiState(
    val isAvailable: Boolean = false,
    val isEnabled: Boolean = false,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bands: List<EqBandInfo> = defaultFallbackBands(),
    val activePreset: EqualizerPreset = EqualizerPreset.FLAT,
    val bassBoostStrength: Int = 0
)

private fun defaultFallbackBands(): List<EqBandInfo> = listOf(
    EqBandInfo(0, 60, 0),
    EqBandInfo(1, 230, 0),
    EqBandInfo(2, 910, 0),
    EqBandInfo(3, 3600, 0),
    EqBandInfo(4, 14000, 0)
)

class AudioEffectController(
    private val preferences: PlayerPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    init {
        scope.launch {
            val saved = preferences.settingsFlow.first()
            val initBands = defaultFallbackBands().mapIndexed { idx, band ->
                band.copy(levelMb = saved.customBandLevels.getOrElse(idx) { 0 })
            }
            _state.value = _state.value.copy(
                isEnabled = saved.eqEnabled,
                activePreset = saved.eqPreset,
                bassBoostStrength = saved.bassBoostStrength,
                bands = initBands
            )
        }
    }

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        val eq = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        val bass = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        equalizer = eq
        bassBoost = bass

        if (eq == null) {
            _state.value = _state.value.copy(isAvailable = false)
            return
        }

        val bandCount = runCatching { eq.numberOfBands.toInt() }.getOrDefault(5).coerceAtLeast(1)
        val range = runCatching { eq.bandLevelRange }.getOrNull()
        val minMb = range?.getOrNull(0)?.toInt() ?: -1500
        val maxMb = range?.getOrNull(1)?.toInt() ?: 1500

        val currentState = _state.value
        val bands = (0 until bandCount).map { i ->
            val freqHz = runCatching { eq.getCenterFreq(i.toShort()) / 1000 }.getOrDefault(
                defaultFallbackBands().getOrElse(i) { EqBandInfo(i, 1000, 0) }.centerFreqHz
            )
            val savedLevel = currentState.bands.getOrNull(i)?.levelMb ?: 0
            EqBandInfo(i, freqHz, savedLevel.coerceIn(minMb, maxMb))
        }

        _state.value = currentState.copy(
            isAvailable = true,
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            bands = bands
        )
        applyHardwareState(_state.value)
    }

    fun setEnabled(enabled: Boolean) {
        val next = _state.value.copy(isEnabled = enabled)
        _state.value = next
        applyHardwareState(next)
        scope.launch { preferences.setEqEnabled(enabled) }
    }

    fun selectPreset(preset: EqualizerPreset) {
        val cur = _state.value
        val maxAbs = maxOf(kotlin.math.abs(cur.minLevelMb), kotlin.math.abs(cur.maxLevelMb))
        val updatedBands = cur.bands.mapIndexed { idx, band ->
            val ratio = preset.bandRatios.getOrElse(idx) { preset.bandRatios.lastOrNull() ?: 0f }
            val targetMb = (ratio * maxAbs).roundToInt().coerceIn(cur.minLevelMb, cur.maxLevelMb)
            band.copy(levelMb = targetMb)
        }
        val next = cur.copy(
            isEnabled = if (preset == EqualizerPreset.FLAT) cur.isEnabled else true,
            activePreset = preset,
            bands = updatedBands,
            bassBoostStrength = preset.bassStrength
        )
        _state.value = next
        applyHardwareState(next)
        scope.launch {
            preferences.setEqEnabled(next.isEnabled)
            preferences.setEqPreset(preset, updatedBands.map { it.levelMb }, preset.bassStrength)
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val cur = _state.value
        val clamped = levelMb.coerceIn(cur.minLevelMb, cur.maxLevelMb)
        val updatedBands = cur.bands.map { band ->
            if (band.index == bandIndex) band.copy(levelMb = clamped) else band
        }
        val next = cur.copy(
            isEnabled = true,
            activePreset = EqualizerPreset.CUSTOM,
            bands = updatedBands
        )
        _state.value = next
        applyHardwareState(next)
        scope.launch {
            preferences.setEqEnabled(true)
            preferences.setCustomBandLevels(updatedBands.map { it.levelMb })
        }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        val next = _state.value.copy(
            isEnabled = if (clamped > 0) true else _state.value.isEnabled,
            bassBoostStrength = clamped
        )
        _state.value = next
        applyHardwareState(next)
        scope.launch {
            preferences.setEqEnabled(next.isEnabled)
            preferences.setBassBoost(clamped)
        }
    }

    fun reset() {
        selectPreset(EqualizerPreset.FLAT)
    }

    private fun applyHardwareState(uiState: EqualizerUiState) {
        val eq = equalizer
        if (eq != null) {
            runCatching {
                eq.enabled = uiState.isEnabled
                uiState.bands.forEach { band ->
                    if (band.index < eq.numberOfBands) {
                        eq.setBandLevel(band.index.toShort(), band.levelMb.toShort())
                    }
                }
            }
        }
        val bass = bassBoost
        if (bass != null) {
            runCatching {
                bass.enabled = uiState.isEnabled && uiState.bassBoostStrength > 0
                if (bass.strengthSupported) {
                    bass.setStrength(uiState.bassBoostStrength.toShort())
                }
            }
        }
    }

    @Synchronized
    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
    }
}
