package com.example.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

@Keep
@IgnoreExtraProperties
data class CloudFavorite(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val mediaType: String = "AUDIO",
    val sourceLabel: String = "",
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudAudioSource(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sourceType: String = "JSON_API",
    val endpointUrl: String = "",
    val playUrlTemplate: String = "",
    val lyricUrlTemplate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiMusicNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackTitle: String = "",
    val promptType: String = "INSIGHT",
    val promptText: String = "",
    val responseText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class CloudMediaRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("请先使用 Google 账号登录后再访问云端数据")
        }
        return uid
    }

    private fun stableDocId(prefix: String, rawKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rawKey.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
        return "${prefix}_$digest"
    }

    fun observeCloudFavorites(): Flow<List<CloudFavorite>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/cloudFavorites"
        emitAll(
            db.collection("users").document(uid).collection("cloudFavorites")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudFavorite::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudSources(): Flow<List<CloudAudioSource>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/cloudSources"
        emitAll(
            db.collection("users").document(uid).collection("cloudSources")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudAudioSource::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAiNotes(): Flow<List<AiMusicNote>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/aiNotes"
        emitAll(
            db.collection("users").document(uid).collection("aiNotes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiMusicNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertCloudFavorite(
        uniqueKey: String,
        title: String,
        artist: String,
        album: String,
        mediaType: String,
        sourceLabel: String,
        durationMs: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudFavorites"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().ifBlank { "未命名曲目" }.take(200)
            val safeArtist = artist.trim().take(160)
            val safeAlbum = album.trim().take(160)
            val safeMediaType = if (mediaType == "VIDEO") "VIDEO" else "AUDIO"
            val safeSource = sourceLabel.trim().take(120)
            val safeDuration = durationMs.coerceIn(0L, 86_400_000L)
            val docId = stableDocId("fav", uniqueKey)
            val docRef = db.collection("users").document(uid)
                .collection("cloudFavorites").document(docId)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "artist" to safeArtist,
                        "album" to safeAlbum,
                        "mediaType" to safeMediaType,
                        "sourceLabel" to safeSource,
                        "durationMs" to safeDuration,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to safeTitle,
                        "artist" to safeArtist,
                        "album" to safeAlbum,
                        "mediaType" to safeMediaType,
                        "sourceLabel" to safeSource,
                        "durationMs" to safeDuration,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudFavorite(favoriteId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudFavorites/$favoriteId"
        return try {
            val uid = requireUserId()
            require(favoriteId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "无效的收藏 ID" }
            val docRef = db.collection("users").document(uid)
                .collection("cloudFavorites").document(favoriteId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertCloudSource(
        name: String,
        sourceType: String,
        endpointUrl: String,
        playUrlTemplate: String = "",
        lyricUrlTemplate: String = ""
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudSources"
        return try {
            val uid = requireUserId()
            val safeName = name.trim().ifBlank { "自定义音源" }.take(120)
            val allowedTypes = setOf("JSON_API", "M3U_PLAYLIST", "DIRECT_STREAM", "LX_MANIFEST", "MUSICFREE_PLUGIN", "MOEKOE_PLUGIN")
            val safeType = if (sourceType in allowedTypes) sourceType else "JSON_API"
            val safeUrl = endpointUrl.trim().take(1024)
            require(safeUrl.length >= 8) { "音源链接长度无效" }
            val safePlayTpl = playUrlTemplate.trim().take(1024).ifBlank { null }
            val safeLyricTpl = lyricUrlTemplate.trim().take(1024).ifBlank { null }
            val docId = stableDocId("src", "$safeType|$safeUrl")
            val docRef = db.collection("users").document(uid)
                .collection("cloudSources").document(docId)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updatePayload = mutableMapOf<String, Any?>(
                    "name" to safeName,
                    "sourceType" to safeType,
                    "endpointUrl" to safeUrl,
                    "playUrlTemplate" to safePlayTpl,
                    "lyricUrlTemplate" to safeLyricTpl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "name" to safeName,
                    "sourceType" to safeType,
                    "endpointUrl" to safeUrl,
                    "playUrlTemplate" to safePlayTpl,
                    "lyricUrlTemplate" to safeLyricTpl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudSource(sourceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloudSources/$sourceId"
        return try {
            val uid = requireUserId()
            require(sourceId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "无效的音源 ID" }
            val docRef = db.collection("users").document(uid)
                .collection("cloudSources").document(sourceId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAiNote(
        trackTitle: String,
        promptType: String,
        promptText: String,
        responseText: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/aiNotes"
        return try {
            val uid = requireUserId()
            val safeTrack = trackTitle.trim().ifBlank { "AuraPlay 音乐笔记" }.take(200)
            val allowedTypes = setOf("INSIGHT", "LYRICS", "EQ_ADVICE", "CUSTOM")
            val safePromptType = if (promptType in allowedTypes) promptType else "CUSTOM"
            val safePrompt = promptText.trim().ifBlank { "音乐赏析" }.take(1500)
            val safeResponse = responseText.trim().take(12000)
            require(safeResponse.isNotEmpty()) { "AI 回复内容为空" }

            val docRef = db.collection("users").document(uid)
                .collection("aiNotes").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "trackTitle" to safeTrack,
                    "promptType" to safePromptType,
                    "promptText" to safePrompt,
                    "responseText" to safeResponse,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAiNote(noteId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/aiNotes/$noteId"
        return try {
            val uid = requireUserId()
            require(noteId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) { "无效的笔记 ID" }
            val docRef = db.collection("users").document(uid)
                .collection("aiNotes").document(noteId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
