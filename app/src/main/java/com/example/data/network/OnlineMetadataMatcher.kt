package com.example.data.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class OnlineMetadataMatchResult(
    val thumbnailPath: String? = null,
    val lyricsText: String? = null,
    val matchedCover: Boolean = false,
    val matchedLyrics: Boolean = false
)

/**
 * Online cover artwork & synced LRC lyrics matcher backed by keyless public APIs:
 * - Synced / plain LRC lyrics: LRCLIB (https://lrclib.net/api)
 * - High-resolution album artwork: iTunes Search API (https://itunes.apple.com/search),
 *   cached locally under app filesDir/thumbnails/ so offline playback and dynamic cover
 *   palette extraction work seamlessly.
 */
class OnlineMetadataMatcher(private val context: Context) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val thumbnailDir: File
        get() = File(context.filesDir, "thumbnails").apply {
            if (!exists()) mkdirs()
        }

    suspend fun matchCoverAndLyrics(
        rawTitle: String,
        rawArtist: String,
        rawAlbum: String,
        durationMs: Long,
        cacheKey: String,
        needCover: Boolean,
        needLyrics: Boolean
    ): OnlineMetadataMatchResult = withContext(Dispatchers.IO) {
        if (!needCover && !needLyrics) {
            return@withContext OnlineMetadataMatchResult()
        }

        val (parsedTitle, parsedArtist) = normalizeTrackQuery(rawTitle, rawArtist)
        if (parsedTitle.isBlank()) {
            return@withContext OnlineMetadataMatchResult()
        }

        val cleanTitle = stripNoiseTags(parsedTitle).ifBlank { parsedTitle }
        val cleanAlbum = normalizeAlbum(rawAlbum)

        var matchedLyrics: String? = null
        if (needLyrics) {
            matchedLyrics = fetchLyricsFromLrclib(
                title = parsedTitle,
                cleanTitle = cleanTitle,
                artist = parsedArtist,
                album = cleanAlbum,
                durationMs = durationMs
            )
        }

        var matchedThumbPath: String? = null
        if (needCover) {
            val coverUrl = fetchCoverUrlFromItunes(
                title = parsedTitle,
                cleanTitle = cleanTitle,
                artist = parsedArtist
            )
            if (!coverUrl.isNullOrBlank()) {
                matchedThumbPath = downloadAndCacheArtwork(coverUrl, cacheKey)
            }
        }

        OnlineMetadataMatchResult(
            thumbnailPath = matchedThumbPath,
            lyricsText = matchedLyrics,
            matchedCover = !matchedThumbPath.isNullOrBlank(),
            matchedLyrics = !matchedLyrics.isNullOrBlank()
        )
    }

    private fun fetchLyricsFromLrclib(
        title: String,
        cleanTitle: String,
        artist: String,
        album: String,
        durationMs: Long
    ): String? {
        // 1) Exact lookup when artist is known
        if (artist.isNotBlank()) {
            val exactUrl = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", cleanTitle)
                .addQueryParameter("artist_name", artist)
                .apply {
                    if (album.isNotBlank()) addQueryParameter("album_name", album)
                    val durSec = (durationMs / 1000L).toInt()
                    if (durSec > 5) addQueryParameter("duration", durSec.toString())
                }
                .build()
            val body = httpGetString(exactUrl.toString())
            if (!body.isNullOrBlank()) {
                val obj = runCatching { JSONObject(body) }.getOrNull()
                val synced = obj?.optString("syncedLyrics").orEmpty().trim()
                val plain = obj?.optString("plainLyrics").orEmpty().trim()
                if (synced.isNotBlank() && synced != "null") return synced
                if (plain.isNotBlank() && plain != "null") return plain
            }
        }

        // 2) Flexible search fallback
        val queries = linkedSetOf<String>()
        if (artist.isNotBlank()) {
            queries.add("$cleanTitle $artist")
        }
        queries.add(cleanTitle)
        if (title != cleanTitle) {
            queries.add(title)
        }

        val targetDurationSec = (durationMs / 1000L).toDouble()
        for (q in queries) {
            val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .build()
            val body = httpGetString(searchUrl.toString()) ?: continue
            val arr = runCatching { JSONArray(body) }.getOrNull() ?: continue
            if (arr.length() == 0) continue

            var bestSynced: Pair<Double, String>? = null
            var bestPlain: Pair<Double, String>? = null

            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val synced = item.optString("syncedLyrics").orEmpty().trim().takeIf { it.isNotBlank() && it != "null" }
                val plain = item.optString("plainLyrics").orEmpty().trim().takeIf { it.isNotBlank() && it != "null" }
                if (synced == null && plain == null) continue

                val itemDur = item.optDouble("duration", -1.0)
                val durPenalty = if (targetDurationSec > 5.0 && itemDur > 5.0) {
                    abs(itemDur - targetDurationSec)
                } else {
                    0.0
                }
                val itemArtist = item.optString("artistName").orEmpty().lowercase()
                val artistBonus = if (artist.isNotBlank() && itemArtist.contains(artist.lowercase())) -15.0 else 0.0
                val score = durPenalty + artistBonus + i * 0.5

                if (synced != null && (bestSynced == null || score < bestSynced.first)) {
                    bestSynced = score to synced
                }
                if (plain != null && (bestPlain == null || score < bestPlain.first)) {
                    bestPlain = score to plain
                }
            }

            if (bestSynced != null) return bestSynced.second
            if (bestPlain != null) return bestPlain.second
        }
        return null
    }

    private fun fetchCoverUrlFromItunes(
        title: String,
        cleanTitle: String,
        artist: String
    ): String? {
        val searchPlans = mutableListOf<Pair<String, String?>>()
        if (artist.isNotBlank()) {
            searchPlans.add("$cleanTitle $artist" to "cn")
            searchPlans.add("$cleanTitle $artist" to null)
        }
        searchPlans.add(cleanTitle to "cn")
        searchPlans.add(cleanTitle to null)
        if (title != cleanTitle) {
            searchPlans.add(title to null)
        }

        for ((term, country) in searchPlans) {
            val urlBuilder = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", term)
                .addQueryParameter("media", "music")
                .addQueryParameter("entity", "song")
                .addQueryParameter("limit", "5")
            if (country != null) {
                urlBuilder.addQueryParameter("country", country)
            }
            val body = httpGetString(urlBuilder.build().toString()) ?: continue
            val root = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val results = root.optJSONArray("results") ?: continue
            if (results.length() == 0) continue

            // Prefer result matching artist if artist is known
            var chosenArt: String? = null
            for (i in 0 until results.length()) {
                val obj = results.optJSONObject(i) ?: continue
                val art100 = obj.optString("artworkUrl100").ifBlank { obj.optString("artworkUrl60") }
                if (art100.isBlank()) continue
                val resArtist = obj.optString("artistName").lowercase()
                if (chosenArt == null) {
                    chosenArt = art100
                }
                if (artist.isNotBlank() && resArtist.contains(artist.lowercase())) {
                    chosenArt = art100
                    break
                }
            }

            if (!chosenArt.isNullOrBlank()) {
                return chosenArt
                    .replace("100x100bb", "600x600bb")
                    .replace("60x60bb", "600x600bb")
                    .replace("100x100", "600x600")
            }
        }
        return null
    }

    private fun downloadAndCacheArtwork(url: String, cacheKey: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.isEmpty()) return@use null
                val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                val maxDim = 600
                val scaled = if (rawBitmap.width > maxDim || rawBitmap.height > maxDim) {
                    val ratio = minOf(maxDim.toFloat() / rawBitmap.width, maxDim.toFloat() / rawBitmap.height)
                    Bitmap.createScaledBitmap(
                        rawBitmap,
                        (rawBitmap.width * ratio).toInt().coerceAtLeast(1),
                        (rawBitmap.height * ratio).toInt().coerceAtLeast(1),
                        true
                    ).also { if (it !== rawBitmap) rawBitmap.recycle() }
                } else {
                    rawBitmap
                }

                val outFile = File(thumbnailDir, "${sha256Short(cacheKey)}_online.jpg")
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                }
                scaled.recycle()
                outFile.absolutePath
            }
        }.getOrNull()
    }

    private fun httpGetString(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    private fun normalizeTrackQuery(rawTitle: String, rawArtist: String): Pair<String, String> {
        var title = rawTitle.trim()
            .replace(FILE_EXT_REGEX, "")
            .replace("_", " ")
            .trim()
        var artist = rawArtist.trim()
        if (isPlaceholderArtist(artist)) {
            artist = ""
        }

        // Common filename pattern: "Artist - Title"
        if (artist.isBlank() && title.contains(" - ")) {
            val parts = title.split(" - ", limit = 2)
            if (parts.size == 2 && parts[0].trim().isNotBlank() && parts[1].trim().isNotBlank()) {
                artist = parts[0].trim()
                title = parts[1].trim()
            }
        }
        return title to artist
    }

    private fun stripNoiseTags(input: String): String {
        return input
            .replace(BRACKET_NOISE_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun normalizeAlbum(rawAlbum: String): String {
        val trimmed = rawAlbum.trim()
        val lower = trimmed.lowercase()
        if (trimmed.isBlank() ||
            lower == "<unknown>" ||
            lower == "unknown" ||
            trimmed == "未知专辑" ||
            trimmed == "本地音乐"
        ) {
            return ""
        }
        return trimmed
    }

    private fun isPlaceholderArtist(artist: String): Boolean {
        val lower = artist.lowercase()
        return artist.isBlank() ||
            lower == "<unknown>" ||
            lower == "unknown" ||
            lower == "unknown artist" ||
            artist == "未知歌手" ||
            artist == "未知艺术家" ||
            artist == "本地音频" ||
            artist == "在线电台 / 直链"
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val USER_AGENT = "AuraPlay/1.0 (Android; MusicPlayer)"
        private val FILE_EXT_REGEX = Regex("\\.(mp3|flac|m4a|wav|ogg|aac|ape|opus|wma|mp4|mkv)$", RegexOption.IGNORE_CASE)
        private val BRACKET_NOISE_REGEX = Regex("[\\(\\[（【][^\\)\\]）】]{1,32}[\\)\\]）】]")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
    }
}
