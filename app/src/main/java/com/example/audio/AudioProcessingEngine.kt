package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import de.sciss.jump3r.Main as Jump3rMain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

enum class RingtoneTarget(
    val label: String,
    val ringtoneManagerType: Int?,
    val relativeDir: String
) {
    RINGTONE("手机来电铃声", RingtoneManager.TYPE_RINGTONE, Environment.DIRECTORY_RINGTONES + "/AuraPlay"),
    NOTIFICATION("通知提示音", RingtoneManager.TYPE_NOTIFICATION, Environment.DIRECTORY_NOTIFICATIONS + "/AuraPlay"),
    ALARM("闹钟铃声", RingtoneManager.TYPE_ALARM, Environment.DIRECTORY_ALARMS + "/AuraPlay"),
    MUSIC_ONLY("仅保存为 MP3", null, Environment.DIRECTORY_MUSIC + "/AuraPlay")
}

data class ProcessedAudioResult(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val appliedAsRingtone: Boolean
)

class AudioProcessingEngine(private val context: Context) {

    fun canWriteSystemSettings(): Boolean {
        return Settings.System.canWrite(context)
    }

    fun buildWriteSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun convertVideoToMp3(
        sourceUri: Uri,
        outputBaseName: String,
        bitrateKbps: Int = 192,
        onProgress: (Float, String) -> Unit
    ): ProcessedAudioResult = withContext(Dispatchers.IO) {
        processToMp3(
            sourceUri = sourceUri,
            outputBaseName = outputBaseName,
            startMs = 0L,
            endMs = null,
            bitrateKbps = bitrateKbps,
            target = RingtoneTarget.MUSIC_ONLY,
            onProgress = onProgress
        )
    }

    suspend fun trimAudioToMp3(
        sourceUri: Uri,
        outputBaseName: String,
        startMs: Long,
        endMs: Long,
        bitrateKbps: Int = 192,
        target: RingtoneTarget,
        onProgress: (Float, String) -> Unit
    ): ProcessedAudioResult = withContext(Dispatchers.IO) {
        require(endMs > startMs + 500L) { "截取片段长度至少需要 0.5 秒" }
        processToMp3(
            sourceUri = sourceUri,
            outputBaseName = outputBaseName,
            startMs = startMs.coerceAtLeast(0L),
            endMs = endMs,
            bitrateKbps = bitrateKbps,
            target = target,
            onProgress = onProgress
        )
    }

    private suspend fun processToMp3(
        sourceUri: Uri,
        outputBaseName: String,
        startMs: Long,
        endMs: Long?,
        bitrateKbps: Int,
        target: RingtoneTarget,
        onProgress: (Float, String) -> Unit
    ): ProcessedAudioResult {
        val safeName = sanitizeFileName(outputBaseName).ifBlank { "auraplay_${System.currentTimeMillis()}" }
        val workDir = File(context.cacheDir, "audio_work").apply { mkdirs() }
        val tempWav = File(workDir, "pcm_${System.nanoTime()}.wav")
        val tempMp3 = File(workDir, "out_${System.nanoTime()}.mp3")

        try {
            onProgress(0.05f, "正在解析音轨并解码音频…")
            val decodedDurationMs = decodeAudioToWav(
                sourceUri = sourceUri,
                outWav = tempWav,
                startMs = startMs,
                endMs = endMs,
                onDecodeProgress = { frac ->
                    onProgress(0.05f + frac * 0.55f, "正在解码音频 ${(frac * 100).toInt()}%")
                }
            )

            currentCoroutineContext().ensureActive()
            onProgress(0.65f, "正在编码为 ${bitrateKbps}kbps MP3…")

            val args = arrayOf(
                "-b", bitrateKbps.coerceIn(96, 320).toString(),
                "-q", "5",
                tempWav.absolutePath,
                tempMp3.absolutePath
            )
            Jump3rMain().run(args)

            if (!tempMp3.exists() || tempMp3.length() == 0L) {
                throw IllegalStateException("MP3 编码未生成有效文件")
            }

            currentCoroutineContext().ensureActive()
            onProgress(0.90f, "正在写入系统媒体库…")

            val savedUri = saveMp3ToMediaStore(
                mp3File = tempMp3,
                baseName = safeName,
                target = target
            )

            var appliedRingtone = false
            val ringtoneType = target.ringtoneManagerType
            if (ringtoneType != null && canWriteSystemSettings()) {
                onProgress(0.96f, "正在应用为${target.label}…")
                RingtoneManager.setActualDefaultRingtoneUri(context, ringtoneType, savedUri)
                appliedRingtone = true
            }

            onProgress(1.0f, "处理完成")
            return ProcessedAudioResult(
                uri = savedUri,
                displayName = "$safeName.mp3",
                durationMs = decodedDurationMs,
                appliedAsRingtone = appliedRingtone
            )
        } finally {
            runCatching { tempWav.delete() }
            runCatching { tempMp3.delete() }
        }
    }

    private suspend fun decodeAudioToWav(
        sourceUri: Uri,
        outWav: File,
        startMs: Long,
        endMs: Long?,
        onDecodeProgress: (Float) -> Unit
    ): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, sourceUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                throw IllegalStateException("该媒体文件不包含可提取的音频轨")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            val totalDurationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            var sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channelCount = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            val startUs = startMs * 1000L
            val endUs = endMs?.times(1000L)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalPcmBytes = 0L

            FileOutputStream(outWav).use { fos ->
                // Reserve 44-byte WAV header
                fos.write(ByteArray(44))

                val expectedSpanUs = when {
                    endUs != null -> (endUs - startUs).coerceAtLeast(1L)
                    totalDurationUs > startUs -> (totalDurationUs - startUs).coerceAtLeast(1L)
                    else -> 1L
                }
                var lastReportedFrac = -1f

                while (!outputDone) {
                    currentCoroutineContext().ensureActive()

                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(10_000L)
                        if (inIndex >= 0) {
                            val inBuf = codec.getInputBuffer(inIndex)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                val sampleTime = extractor.sampleTime
                                if (sampleSize < 0 || (endUs != null && sampleTime > endUs + 250_000L)) {
                                    codec.queueInputBuffer(
                                        inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIndex, 0, sampleSize, sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIndex >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIndex)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val ptsUs = bufferInfo.presentationTimeUs
                                val withinStart = ptsUs >= startUs - 50_000L
                                val withinEnd = endUs == null || ptsUs <= endUs
                                if (withinStart && withinEnd) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    val chunk = ByteArray(bufferInfo.size)
                                    outBuf.get(chunk)
                                    fos.write(chunk)
                                    totalPcmBytes += chunk.size
                                }

                                val frac = ((ptsUs - startUs).toFloat() / expectedSpanUs.toFloat()).coerceIn(0f, 1f)
                                if (frac - lastReportedFrac >= 0.03f) {
                                    lastReportedFrac = frac
                                    onDecodeProgress(frac)
                                }
                                if (endUs != null && ptsUs > endUs) {
                                    outputDone = true
                                }
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }

            if (totalPcmBytes == 0L) {
                throw IllegalStateException("未能从该时间段解码出有效音频数据")
            }

            // Patch real WAV header
            writeWavHeader(outWav, totalPcmBytes, sampleRate, channelCount, 16)
            val bytesPerSecond = sampleRate * channelCount * 2L
            return if (bytesPerSecond > 0L) (totalPcmBytes * 1000L) / bytesPerSecond else 0L
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun writeWavHeader(
        wavFile: File,
        totalAudioLen: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val totalDataLen = totalAudioLen + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen.toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // PCM format
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign)
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(totalAudioLen.toInt())

        RandomAccessFile(wavFile, "rw").use { raf ->
            raf.seek(0)
            raf.write(header.array())
        }
    }

    private fun saveMp3ToMediaStore(
        mp3File: File,
        baseName: String,
        target: RingtoneTarget
    ): Uri {
        val displayName = "$baseName.mp3"
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.TITLE, baseName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.RELATIVE_PATH, target.relativeDir)
                put(MediaStore.Audio.Media.IS_MUSIC, if (target == RingtoneTarget.MUSIC_ONLY) 1 else 0)
                put(MediaStore.Audio.Media.IS_RINGTONE, if (target == RingtoneTarget.RINGTONE) 1 else 0)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, if (target == RingtoneTarget.NOTIFICATION) 1 else 0)
                put(MediaStore.Audio.Media.IS_ALARM, if (target == RingtoneTarget.ALARM) 1 else 0)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("无法在系统媒体库创建 MP3 文件")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    mp3File.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("无法写入 MP3 文件流")
                val doneValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                return uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            val dest = File(dir, displayName)
            mp3File.copyTo(dest, overwrite = true)
            return Uri.fromFile(dest)
        }
    }

    /**
     * Extracts normalized waveform peaks across an audio track for the ringtone trimmer timeline.
     */
    suspend fun extractWaveformPeaks(sourceUri: Uri, barCount: Int = 56): List<Float> =
        withContext(Dispatchers.IO) {
            val peaks = MutableList(barCount) { 0.25f }
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, sourceUri, null)
                var trackIdx = -1
                var durationUs = 0L
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                        trackIdx = i
                        if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                            durationUs = fmt.getLong(MediaFormat.KEY_DURATION)
                        }
                        break
                    }
                }
                if (trackIdx < 0 || durationUs <= 0L) return@withContext peaks
                extractor.selectTrack(trackIdx)
                val buf = ByteBuffer.allocate(8192)
                var maxEnergy = 1f
                val raw = FloatArray(barCount)
                for (i in 0 until barCount) {
                    currentCoroutineContext().ensureActive()
                    val targetUs = (durationUs * i) / barCount
                    extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    buf.clear()
                    val size = extractor.readSampleData(buf, 0)
                    if (size > 0) {
                        var sum = 0L
                        val step = maxOf(1, size / 256)
                        var p = 0
                        while (p < size) {
                            sum += abs(buf.get(p).toInt())
                            p += step
                        }
                        val avg = sum.toFloat() / maxOf(1, size / step)
                        raw[i] = avg
                        if (avg > maxEnergy) maxEnergy = avg
                    }
                }
                for (i in 0 until barCount) {
                    peaks[i] = (raw[i] / maxEnergy).coerceIn(0.12f, 1.0f)
                }
                peaks
            } catch (_: Throwable) {
                peaks
            } finally {
                runCatching { extractor.release() }
            }
        }

    private fun sanitizeFileName(raw: String): String {
        return raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace("..", "_")
            .take(64)
    }
}
