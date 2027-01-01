package com.idlix.data.local

import android.content.Context
import android.content.SharedPreferences
import com.idlix.data.model.WatchHistoryItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WatchHistoryStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("idlix_tv_watch_history", Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Volatile
    private var memoryHistory: List<WatchHistoryItem>? = null

    private val _historyFlow = MutableStateFlow<List<WatchHistoryItem>>(loadHistoryFromPrefs())
    val historyFlow: StateFlow<List<WatchHistoryItem>> = _historyFlow.asStateFlow()

    private fun loadHistoryFromPrefs(): List<WatchHistoryItem> = synchronized(this) {
        memoryHistory?.let { return it }
        val raw = prefs.getString("history_items_json", null) ?: return emptyList()
        return try {
            val list = json.decodeFromString<List<WatchHistoryItem>>(raw).toList()
            memoryHistory = list
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveHistoryToPrefs(items: List<WatchHistoryItem>) = synchronized(this) {
        val snapshot = items.toList()
        memoryHistory = snapshot
        val raw = try {
            json.encodeToString(snapshot)
        } catch (e: Exception) {
            null
        }
        if (raw != null) {
            prefs.edit().putString("history_items_json", raw).apply()
        }
        _historyFlow.value = snapshot
    }

    /**
     * Called when a title starts playback so it is registered in history with its poster and title metadata.
     */
    fun recordStartPlayback(
        contentId: String,
        contentType: String,
        title: String,
        posterUrl: String? = null,
        backdropUrl: String? = null,
        slug: String? = null,
        episodeTitle: String? = null,
        seasonNumber: Int? = null,
        episodeNumber: Int? = null
    ) = synchronized(this) {
        val currentList = loadHistoryFromPrefs().toMutableList()
        val existingIndex = currentList.indexOfFirst { it.contentId == contentId }
        val savedPos = getSavedPosition(contentId)
        val savedDur = prefs.getLong("${contentId}_dur", 0L)
        val cleanPoster = posterUrl?.takeIf { it.isNotBlank() }
        val cleanBackdrop = backdropUrl?.takeIf { it.isNotBlank() }
        val cleanSlug = slug?.takeIf { it.isNotBlank() }
        val cleanEpisodeTitle = episodeTitle?.takeIf { it.isNotBlank() }

        val updatedItem = if (existingIndex >= 0) {
            val old = currentList[existingIndex]
            old.copy(
                contentType = contentType,
                title = title,
                posterUrl = cleanPoster ?: old.posterUrl?.takeIf { it.isNotBlank() },
                backdropUrl = cleanBackdrop ?: old.backdropUrl?.takeIf { it.isNotBlank() },
                slug = cleanSlug ?: old.slug?.takeIf { it.isNotBlank() },
                episodeTitle = cleanEpisodeTitle ?: old.episodeTitle?.takeIf { it.isNotBlank() },
                seasonNumber = seasonNumber ?: old.seasonNumber,
                episodeNumber = episodeNumber ?: old.episodeNumber,
                positionMs = if (old.positionMs > 0L) old.positionMs else savedPos,
                durationMs = if (old.durationMs > 0L) old.durationMs else savedDur,
                lastWatchedTime = System.currentTimeMillis()
            )
        } else {
            WatchHistoryItem(
                contentId = contentId,
                contentType = contentType,
                title = title,
                posterUrl = cleanPoster,
                backdropUrl = cleanBackdrop,
                slug = cleanSlug,
                episodeTitle = cleanEpisodeTitle,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                positionMs = savedPos,
                durationMs = savedDur,
                lastWatchedTime = System.currentTimeMillis()
            )
        }

        if (existingIndex >= 0) {
            currentList.removeAt(existingIndex)
        }
        currentList.add(0, updatedItem)
        saveHistoryToPrefs(currentList.take(60))
    }

    /**
     * Called periodically during playback to save current progress.
     */
    fun updateProgress(contentId: String, positionMs: Long, durationMs: Long) = synchronized(this) {
        prefs.edit()
            .putLong("${contentId}_pos", positionMs)
            .putLong("${contentId}_dur", durationMs)
            .putLong("${contentId}_time", System.currentTimeMillis())
            .apply()

        val currentList = loadHistoryFromPrefs().toMutableList()
        val index = currentList.indexOfFirst { it.contentId == contentId }
        if (index >= 0) {
            val old = currentList[index]
            currentList[index] = old.copy(
                positionMs = positionMs,
                durationMs = durationMs,
                lastWatchedTime = System.currentTimeMillis()
            )
            saveHistoryToPrefs(currentList)
        }
    }

    /**
     * Legacy backward-compatible signature.
     */
    fun savePosition(contentId: String, positionMs: Long, durationMs: Long) {
        updateProgress(contentId, positionMs, durationMs)
    }

    fun getUnfinishedItems(): List<WatchHistoryItem> {
        return loadHistoryFromPrefs().filter { it.isUnfinished }
    }

    fun getAllHistory(): List<WatchHistoryItem> {
        return loadHistoryFromPrefs()
    }

    fun removeItem(contentId: String) = synchronized(this) {
        prefs.edit()
            .remove("${contentId}_pos")
            .remove("${contentId}_dur")
            .remove("${contentId}_time")
            .apply()

        val currentList = loadHistoryFromPrefs().toMutableList()
        currentList.removeAll { it.contentId == contentId }
        saveHistoryToPrefs(currentList)
    }

    fun clearAll() = synchronized(this) {
        prefs.edit().clear().apply()
        memoryHistory = emptyList()
        _historyFlow.value = emptyList()
    }

    fun getSavedPosition(contentId: String): Long {
        val pos = prefs.getLong("${contentId}_pos", 0L)
        val dur = prefs.getLong("${contentId}_dur", 0L)
        // If near end (e.g. >95% watched), start over from beginning
        if (dur > 0 && pos > (dur * 0.95)) {
            return 0L
        }
        return pos
    }

    fun clearPosition(contentId: String) {
        removeItem(contentId)
    }

    /**
     * Merges remote account-synced watch-progress entries with local history.
     * - Remote items are authoritative for synced entries (positions & order).
     * - Items in [recentlyPushedIds] keep their fresher local position if already present.
     * - Local-only items (!syncedToAccount) are preserved.
     * - Previously synced items absent from [remoteItems] (and not in [recentlyPushedIds]) are removed
     *   so dismissals made on another device propagate cleanly.
     */
    fun mergeRemoteItems(
        remoteItems: List<WatchHistoryItem>,
        recentlyPushedIds: Set<String> = emptySet()
    ) = synchronized(this) {
        val currentList = loadHistoryFromPrefs()
        val localById = currentList.associateBy { it.contentId }
        val remoteIds = HashSet<String>(remoteItems.size)
        val editor = prefs.edit()
        val merged = mutableListOf<WatchHistoryItem>()

        for (remote in remoteItems) {
            if (remote.contentId.isBlank()) continue
            remoteIds.add(remote.contentId)
            val local = localById[remote.contentId]
            val keepLocalPos = local != null && remote.contentId in recentlyPushedIds
            val effectivePos = if (keepLocalPos) local!!.positionMs else remote.positionMs
            val effectiveDur = if (keepLocalPos && local!!.durationMs > 0L) local.durationMs else remote.durationMs
            val effectiveTime = if (keepLocalPos) {
                maxOf(local!!.lastWatchedTime, remote.lastWatchedTime)
            } else {
                remote.lastWatchedTime
            }

            val mergedItem = remote.copy(
                title = remote.title.ifBlank { local?.title.orEmpty() },
                posterUrl = remote.posterUrl?.takeIf { it.isNotBlank() } ?: local?.posterUrl?.takeIf { it.isNotBlank() },
                backdropUrl = remote.backdropUrl?.takeIf { it.isNotBlank() } ?: local?.backdropUrl?.takeIf { it.isNotBlank() },
                slug = remote.slug?.takeIf { it.isNotBlank() } ?: local?.slug?.takeIf { it.isNotBlank() },
                episodeTitle = remote.episodeTitle?.takeIf { it.isNotBlank() } ?: local?.episodeTitle?.takeIf { it.isNotBlank() },
                seasonNumber = remote.seasonNumber ?: local?.seasonNumber,
                episodeNumber = remote.episodeNumber ?: local?.episodeNumber,
                positionMs = effectivePos,
                durationMs = effectiveDur,
                lastWatchedTime = effectiveTime,
                syncedToAccount = true
            )
            merged.add(mergedItem)

            editor.putLong("${mergedItem.contentId}_pos", mergedItem.positionMs)
            editor.putLong("${mergedItem.contentId}_dur", mergedItem.durationMs)
            editor.putLong("${mergedItem.contentId}_time", mergedItem.lastWatchedTime)
        }

        for (local in currentList) {
            if (local.contentId in remoteIds) continue
            if (!local.syncedToAccount || local.contentId in recentlyPushedIds) {
                merged.add(local)
            } else {
                editor.remove("${local.contentId}_pos")
                    .remove("${local.contentId}_dur")
                    .remove("${local.contentId}_time")
            }
        }

        editor.apply()
        val sorted = merged.sortedByDescending { it.lastWatchedTime }.take(60)
        saveHistoryToPrefs(sorted)
    }

    /**
     * Updates cached resume position from single-item remote lookup without overwriting metadata.
     */
    fun applyRemoteResumePosition(contentId: String, positionMs: Long, durationMs: Long) = synchronized(this) {
        if (contentId.isBlank()) return@synchronized
        val now = System.currentTimeMillis()
        prefs.edit()
            .putLong("${contentId}_pos", positionMs)
            .putLong("${contentId}_dur", durationMs)
            .putLong("${contentId}_time", now)
            .apply()

        val currentList = loadHistoryFromPrefs().toMutableList()
        val index = currentList.indexOfFirst { it.contentId == contentId }
        if (index >= 0) {
            val old = currentList[index]
            currentList[index] = old.copy(
                positionMs = positionMs,
                durationMs = if (durationMs > 0L) durationMs else old.durationMs,
                lastWatchedTime = now,
                syncedToAccount = true
            )
            saveHistoryToPrefs(currentList)
        }
    }

    /**
     * Marks a local history entry as successfully synced to the user's IDLIX account.
     */
    fun markSynced(contentId: String) = synchronized(this) {
        val currentList = loadHistoryFromPrefs().toMutableList()
        val index = currentList.indexOfFirst { it.contentId == contentId }
        if (index >= 0 && !currentList[index].syncedToAccount) {
            currentList[index] = currentList[index].copy(syncedToAccount = true)
            saveHistoryToPrefs(currentList)
        }
    }

    /**
     * Removes account-synced items on logout while keeping guest/local-only entries.
     */
    fun clearSyncedItems() = synchronized(this) {
        val currentList = loadHistoryFromPrefs()
        val (synced, localOnly) = currentList.partition { it.syncedToAccount }
        if (synced.isEmpty()) return@synchronized
        val editor = prefs.edit()
        for (item in synced) {
            editor.remove("${item.contentId}_pos")
                .remove("${item.contentId}_dur")
                .remove("${item.contentId}_time")
        }
        editor.apply()
        saveHistoryToPrefs(localOnly)
    }

    companion object {
        @Volatile
        private var INSTANCE: WatchHistoryStore? = null

        fun getInstance(context: Context): WatchHistoryStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WatchHistoryStore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
