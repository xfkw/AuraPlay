package com.example.audio

data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val translation: String? = null
)

object LyricsParser {
    private val timeRegex = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    fun parse(raw: String?): List<LyricLine> {
        if (raw.isNullOrBlank()) return emptyList()
        val timedEntries = mutableListOf<Pair<Long, String>>()
        val plainLines = mutableListOf<String>()

        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val matches = timeRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Skip metadata tags like [ar:...] or [ti:...]
                if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                    plainLines.add(trimmed)
                }
            } else {
                val content = trimmed.replace(timeRegex, "").trim()
                if (content.isNotEmpty()) {
                    matches.forEach { m ->
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracRaw = m.groupValues[3]
                        val ms = when (fracRaw.length) {
                            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                            3 -> fracRaw.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        timedEntries.add(((min * 60L + sec) * 1000L + ms) to content)
                    }
                }
            }
        }

        if (timedEntries.isNotEmpty()) {
            val grouped = timedEntries.sortedBy { it.first }
            val merged = mutableListOf<LyricLine>()
            for ((ts, text) in grouped) {
                val prev = merged.lastOrNull()
                if (prev != null && kotlin.math.abs(prev.timestampMs - ts) <= 60L && prev.translation == null) {
                    merged[merged.lastIndex] = prev.copy(translation = text)
                } else {
                    merged.add(LyricLine(timestampMs = ts, text = text))
                }
            }
            return merged
        }

        return plainLines.mapIndexed { idx, line ->
            LyricLine(timestampMs = idx * 4_000L, text = line)
        }
    }

    fun findActiveIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = 0
        for (i in lines.indices) {
            if (lines[i].timestampMs <= positionMs + 150L) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}
