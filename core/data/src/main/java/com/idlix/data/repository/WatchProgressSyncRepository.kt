package com.idlix.data.repository

import android.content.Context
import com.idlix.data.api.ApiClient
import com.idlix.data.api.IdlixApiService
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.model.RecommendationItem
import com.idlix.data.model.WatchHistoryItem
import com.idlix.data.model.WatchProgressUpdateRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

class WatchProgressSyncRepository(
    private val idlixApiProvider: () -> IdlixApiService = { ApiClient.idlixApi },
    private val isAuthenticatedProvider: () -> Boolean = { AuthSessionStore.isAuthenticated() },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val idlixApi: IdlixApiService get() = idlixApiProvider()

    private val syncMutex = Mutex()

    @Volatile
    private var lastSyncAtMs: Long = 0L

    private data class SessionTracker(
        var sequence: Int = 0,
        var watchedSecondsAccum: Int = 0,
        var lastTickWallMs: Long = 0L,
        var lastPushWallMs: Long = 0L,
        var lastPushedProgressSec: Int = -1
    )

    private val sessionTrackers = ConcurrentHashMap<String, SessionTracker>()
    private val recentlyPushedAtMs = ConcurrentHashMap<String, Long>()

    private fun pruneRecentlyPushed(nowMs: Long): Set<String> {
        val active = HashSet<String>()
        val it = recentlyPushedAtMs.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (nowMs - entry.value <= RECENTLY_PUSHED_GRACE_MS) {
                active.add(entry.key)
            } else {
                it.remove()
            }
        }
        return active
    }

    suspend fun syncFromServer(
        historyStore: WatchHistoryStore,
        force: Boolean = false
    ): Result<List<WatchHistoryItem>> = withContext(Dispatchers.IO) {
        if (!isAuthenticatedProvider()) {
            return@withContext Result.success(emptyList())
        }

        syncMutex.withLock {
            val now = clockMs()
            if (!force && lastSyncAtMs > 0L && (now - lastSyncAtMs) < SYNC_COOLDOWN_MS) {
                return@withContext Result.success(emptyList())
            }

            try {
                val resp = idlixApi.getWatchProgress()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${resp.code()}"))
                }
                val baseMs = clockMs()
                val mapped = resp.body()?.items
                    ?.filter { it.id.isNotBlank() }
                    ?.mapIndexed { index, item ->
                        item.toWatchHistoryItem(orderIndex = index, baseTimestampMs = baseMs)
                    }
                    ?: emptyList()

                val recentIds = pruneRecentlyPushed(baseMs)
                historyStore.mergeRemoteItems(mapped, recentlyPushedIds = recentIds)
                lastSyncAtMs = baseMs
                Result.success(mapped)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    fun syncFromServerAsync(context: Context, force: Boolean = false) {
        if (!isAuthenticatedProvider()) return
        val store = WatchHistoryStore.getInstance(context.applicationContext)
        syncScope.launch {
            syncFromServer(store, force = force)
        }
    }

    suspend fun fetchResumePositionMs(
        contentType: String,
        contentId: String,
        localFallbackMs: Long
    ): Long = withContext(Dispatchers.IO) {
        if (!isAuthenticatedProvider() || !isValidContentType(contentType) || !isUuid(contentId)) {
            return@withContext localFallbackMs
        }

        val remote = withTimeoutOrNull(RESUME_LOOKUP_TIMEOUT_MS) {
            try {
                val resp = idlixApi.getItemWatchProgress(contentType, contentId)
                if (resp.isSuccessful) resp.body() else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } ?: return@withContext localFallbackMs

        when {
            remote.completed || remote.nearEnd -> 0L
            remote.progress > 0L -> remote.progress * 1000L
            else -> localFallbackMs
        }
    }

    /**
     * Validates, throttles, and sends a PATCH /api/watch-progress update on [syncScope]
     * so closing the player screen does not cancel the final flush.
     *
     * Returns true if a network request was dispatched (useful for tests).
     */
    fun reportPlaybackProgress(
        historyStore: WatchHistoryStore,
        contentType: String,
        contentId: String,
        positionMs: Long,
        durationMs: Long,
        progressToken: String,
        playbackSessionId: String,
        forceFlush: Boolean = false
    ): Boolean {
        if (!isAuthenticatedProvider()) return false
        if (!isValidContentType(contentType)) return false
        if (!isUuid(contentId) || !isUuid(playbackSessionId)) return false
        if (progressToken.length !in MIN_PROGRESS_TOKEN_LEN..MAX_PROGRESS_TOKEN_LEN) return false

        val durationSec = (durationMs / 1000L).toInt()
        if (durationSec !in 1..MAX_SECONDS) return false
        val progressSec = (positionMs / 1000L).toInt().coerceIn(0, durationSec)

        val now = clockMs()
        val tracker = sessionTrackers.getOrPut(playbackSessionId) {
            SessionTracker(lastTickWallMs = now)
        }

        val requestPayload = synchronized(tracker) {
            if (tracker.lastTickWallMs > 0L && now > tracker.lastTickWallMs) {
                val deltaSec = ((now - tracker.lastTickWallMs) / 1000L).toInt().coerceIn(0, MAX_TICK_WATCHED_DELTA_SEC)
                tracker.watchedSecondsAccum = (tracker.watchedSecondsAccum + deltaSec).coerceIn(0, MAX_SECONDS)
            }
            tracker.lastTickWallMs = now

            val elapsedSincePush = now - tracker.lastPushWallMs
            val isDuplicate = tracker.sequence > 0 && progressSec == tracker.lastPushedProgressSec
            if (!forceFlush && tracker.sequence > 0 && elapsedSincePush < PUSH_THROTTLE_MS) {
                return false
            }
            if (isDuplicate && !forceFlush) {
                return false
            }
            if (isDuplicate && forceFlush) {
                return false
            }

            tracker.sequence += 1
            tracker.lastPushWallMs = now
            tracker.lastPushedProgressSec = progressSec

            WatchProgressUpdateRequest(
                contentType = contentType,
                contentId = contentId,
                progress = progressSec,
                duration = durationSec,
                progressToken = progressToken,
                playbackSessionId = playbackSessionId,
                sequence = tracker.sequence,
                watchedSeconds = tracker.watchedSecondsAccum
            )
        }

        syncScope.launch {
            sendProgressPatch(historyStore, contentId, requestPayload)
        }
        return true
    }

    internal suspend fun sendProgressPatch(
        historyStore: WatchHistoryStore,
        contentId: String,
        request: WatchProgressUpdateRequest
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val resp = idlixApi.updateWatchProgress(request)
            if (resp.isSuccessful) {
                recentlyPushedAtMs[contentId] = clockMs()
                historyStore.markSynced(contentId)
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun dismissItem(
        historyStore: WatchHistoryStore,
        contentId: String,
        contentType: String?
    ) {
        historyStore.removeItem(contentId)
        recentlyPushedAtMs.remove(contentId)
        val normalizedType = contentType?.lowercase()?.takeIf { isValidContentType(it) } ?: return
        if (!isAuthenticatedProvider() || !isUuid(contentId)) return

        syncScope.launch {
            try {
                idlixApi.dismissWatchProgress(normalizedType, contentId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun clearAllHistory(historyStore: WatchHistoryStore) {
        historyStore.clearAll()
        recentlyPushedAtMs.clear()
        sessionTrackers.clear()
        if (!isAuthenticatedProvider()) return

        syncScope.launch {
            try {
                idlixApi.clearWatchHistory()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    suspend fun fetchRecommendations(): List<RecommendationItem> = withContext(Dispatchers.IO) {
        if (!isAuthenticatedProvider()) return@withContext emptyList()
        try {
            val resp = idlixApi.getWatchRecommendations()
            if (resp.isSuccessful) {
                resp.body()?.items?.filter { it.id.isNotBlank() && it.slug.isNotBlank() } ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun resetCache() {
        lastSyncAtMs = 0L
        sessionTrackers.clear()
        recentlyPushedAtMs.clear()
    }

    companion object {
        private const val SYNC_COOLDOWN_MS = 15_000L
        private const val PUSH_THROTTLE_MS = 15_000L
        private const val RECENTLY_PUSHED_GRACE_MS = 10_000L
        private const val RESUME_LOOKUP_TIMEOUT_MS = 2_500L
        private const val MIN_PROGRESS_TOKEN_LEN = 80
        private const val MAX_PROGRESS_TOKEN_LEN = 2048
        private const val MAX_SECONDS = 86_400
        private const val MAX_TICK_WATCHED_DELTA_SEC = 10

        private val UUID_REGEX =
            Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$")

        val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        val default = WatchProgressSyncRepository()

        fun isValidContentType(contentType: String): Boolean {
            return contentType == "movie" || contentType == "episode"
        }

        fun isUuid(value: String): Boolean {
            return UUID_REGEX.matches(value)
        }
    }
}
