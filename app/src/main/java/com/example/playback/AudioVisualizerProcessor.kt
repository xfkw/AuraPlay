package com.example.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object VisualizerBridge {
    const val BAND_COUNT = 32
    private val _bands = MutableStateFlow(FloatArray(BAND_COUNT))
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    fun publish(levels: FloatArray) {
        _bands.value = levels.copyOf()
    }

    fun clear() {
        _bands.value = FloatArray(BAND_COUNT)
    }
}

/**
 * Pass-through ExoPlayer AudioProcessor that taps decoded PCM-16 audio samples directly inside
 * the playback pipeline to drive real-time waveform & spectrum visualization with zero permissions.
 */
@OptIn(UnstableApi::class)
class AudioVisualizerProcessor : BaseAudioProcessor() {

    private var channelCount = 2
    private var sampleRate = 44100
    private val smoothed = FloatArray(VisualizerBridge.BAND_COUNT)
    private var lastPublishNs = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioFormat.NOT_SET
        }
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val now = System.nanoTime()
        if (now - lastPublishNs >= 28_000_000L) { // ~35fps lightweight update
            lastPublishNs = now
            analyzePcm16(inputBuffer.duplicate())
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private fun analyzePcm16(buffer: ByteBuffer) {
        val totalShorts = buffer.remaining() / 2
        val frameCount = totalShorts / channelCount
        if (frameCount < VisualizerBridge.BAND_COUNT) return

        val sampleWindow = min(frameCount, 256)
        val mono = FloatArray(sampleWindow)
        val stride = (frameCount / sampleWindow).coerceAtLeast(1)

        var idx = 0
        var frameIdx = 0
        while (idx < sampleWindow && frameIdx < frameCount) {
            val bytePos = frameIdx * channelCount * 2
            if (bytePos + 1 >= buffer.limit()) break
            val lo = buffer.get(bytePos).toInt() and 0xFF
            val hi = buffer.get(bytePos + 1).toInt()
            val sample = ((hi shl 8) or lo).toShort()
            mono[idx] = sample / 32768f
            idx++
            frameIdx += stride
        }

        val bands = VisualizerBridge.BAND_COUNT
        val next = FloatArray(bands)
        val twoPiOverN = (2.0 * Math.PI) / sampleWindow

        // Compute perceptually weighted multi-band magnitudes using fast sub-sampled DFT
        for (b in 0 until bands) {
            val freqBin = 1 + (b * b * 0.14).toInt() + b
            val k = freqBin.coerceIn(1, (sampleWindow / 2).coerceAtLeast(1))
            var re = 0.0
            var im = 0.0
            var energy = 0.0
            val step = if (sampleWindow > 128) 2 else 1
            var n = 0
            while (n < sampleWindow) {
                val v = mono[n].toDouble()
                val angle = twoPiOverN * k * n
                re += v * cos(angle)
                im -= v * sin(angle)
                energy += abs(v)
                n += step
            }
            val norm = (sampleWindow / step).coerceAtLeast(1).toDouble()
            val mag = sqrt(re * re + im * im) / norm
            val avgAmp = energy / norm
            val boosted = ((mag * 4.2 + avgAmp * 0.65) * (1.0 + b * 0.035)).toFloat().coerceIn(0f, 1f)
            val prev = smoothed[b]
            val smooth = if (boosted > prev) {
                prev * 0.35f + boosted * 0.65f
            } else {
                prev * 0.78f + boosted * 0.22f
            }
            smoothed[b] = smooth
            next[b] = smooth
        }
        VisualizerBridge.publish(next)
    }

    override fun onFlush() {
        super.onFlush()
        smoothed.fill(0f)
    }

    override fun onReset() {
        super.onReset()
        smoothed.fill(0f)
        VisualizerBridge.clear()
    }
}
