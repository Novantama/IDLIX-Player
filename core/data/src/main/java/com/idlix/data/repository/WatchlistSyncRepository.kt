package com.idlix.data.repository

import android.content.Context
import com.idlix.data.api.ApiClient
import com.idlix.data.api.IdlixApiService
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.local.WatchlistStore
import com.idlix.data.model.WatchlistItem
import com.idlix.data.model.WatchlistMutationRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class WatchlistSyncRepository(
    private val idlixApiProvider: () -> IdlixApiService = { ApiClient.idlixApi },
    private val isAuthenticatedProvider: () -> Boolean = { AuthSessionStore.isAuthenticated() },
    private val usernameProvider: () -> String? = { AuthSessionStore.currentUser()?.username },
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val idlixApi: IdlixApiService get() = idlixApiProvider()
    private val syncMutex = Mutex()

    @Volatile
    private var lastSyncAtMs: Long = 0L
    private val recentlyMutatedAtMs = ConcurrentHashMap<String, Long>()

    private fun pruneRecentlyMutated(nowMs: Long): Set<String> {
        val active = HashSet<String>()
        val it = recentlyMutatedAtMs.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (nowMs - entry.value <= RECENT_MUTATION_GRACE_MS) {
                active.add(entry.key)
            } else {
                it.remove()
            }
        }
        return active
    }

    suspend fun syncFromServer(
        store: WatchlistStore,
        force: Boolean = false
    ): Result<List<WatchlistItem>> = withContext(Dispatchers.IO) {
        if (!isAuthenticatedProvider()) return@withContext Result.success(emptyList())
        val username = usernameProvider()?.trim()?.lowercase().orEmpty()
        if (username.isBlank()) return@withContext Result.success(emptyList())

        syncMutex.withLock {
            val now = clockMs()
            if (!force && lastSyncAtMs > 0L && (now - lastSyncAtMs) < SYNC_COOLDOWN_MS) {
                return@withContext Result.success(emptyList())
            }

            try {
                val resp = idlixApi.getUserWatchlist(username = username, page = 1, limit = 40)
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${resp.code()}"))
                }
                val baseMs = clockMs()
                val mapped = resp.body()?.data
                    ?.mapIndexedNotNull { idx, entry ->
                        entry.toWatchlistItem(orderIndex = idx, baseTimestampMs = baseMs)
                    }
                    ?: emptyList()
                val recentIds = pruneRecentlyMutated(baseMs)
                store.mergeRemoteItems(mapped, recentlyMutatedIds = recentIds)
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
        val store = WatchlistStore.getInstance(context.applicationContext)
        syncScope.launch {
            syncFromServer(store, force = force)
        }
    }

    /**
     * Toggles watchlist membership optimistically in [store] and syncs with the IDLIX account.
     * Returns true if the item is now in the watchlist, false if removed.
     */
    fun toggleWatchlist(
        store: WatchlistStore,
        item: WatchlistItem
    ): Boolean {
        val currentlyInList = store.contains(item.contentId, item.slug)
        val now = clockMs()
        recentlyMutatedAtMs[item.contentId] = now

        return if (currentlyInList) {
            store.remove(item.contentId, item.slug)
            pushRemove(item.contentType, item.contentId)
            false
        } else {
            store.addOrUpdate(item.copy(addedAt = now, syncedToAccount = false))
            pushAdd(store, item.contentType, item.contentId)
            true
        }
    }

    fun removeFromWatchlist(
        store: WatchlistStore,
        contentId: String,
        contentType: String,
        slug: String? = null
    ) {
        recentlyMutatedAtMs[contentId] = clockMs()
        store.remove(contentId, slug)
        pushRemove(contentType, contentId)
    }

    private fun pushAdd(store: WatchlistStore, contentType: String, contentId: String) {
        if (!isAuthenticatedProvider() || !WatchProgressSyncRepository.isUuid(contentId)) return
        syncScope.launch {
            try {
                val req = WatchlistMutationRequest.forItem(contentType, contentId)
                val resp = idlixApi.addToWatchlist(req)
                if (resp.isSuccessful) {
                    recentlyMutatedAtMs[contentId] = clockMs()
                    store.markSynced(contentId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun pushRemove(contentType: String, contentId: String) {
        if (!isAuthenticatedProvider() || !WatchProgressSyncRepository.isUuid(contentId)) return
        syncScope.launch {
            try {
                val req = WatchlistMutationRequest.forItem(contentType, contentId)
                val resp = idlixApi.removeFromWatchlist(req)
                if (resp.isSuccessful) {
                    recentlyMutatedAtMs[contentId] = clockMs()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun resetCache() {
        lastSyncAtMs = 0L
        recentlyMutatedAtMs.clear()
    }

    companion object {
        private const val SYNC_COOLDOWN_MS = 15_000L
        private const val RECENT_MUTATION_GRACE_MS = 10_000L

        val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val default = WatchlistSyncRepository()
    }
}
