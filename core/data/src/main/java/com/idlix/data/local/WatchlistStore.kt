package com.idlix.data.local

import android.content.Context
import android.content.SharedPreferences
import com.idlix.data.model.WatchlistItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WatchlistStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("idlix_watchlist_store", Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Volatile
    private var memoryItems: List<WatchlistItem>? = null

    private val _watchlistFlow = MutableStateFlow<List<WatchlistItem>>(loadFromPrefs())
    val watchlistFlow: StateFlow<List<WatchlistItem>> = _watchlistFlow.asStateFlow()

    private fun loadFromPrefs(): List<WatchlistItem> = synchronized(this) {
        memoryItems?.let { return it }
        val raw = prefs.getString(KEY_ITEMS_JSON, null) ?: return emptyList()
        return try {
            val list = json.decodeFromString<List<WatchlistItem>>(raw).toList()
            memoryItems = list
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveToPrefs(items: List<WatchlistItem>) = synchronized(this) {
        val snapshot = items.toList()
        memoryItems = snapshot
        val raw = try {
            json.encodeToString(snapshot)
        } catch (_: Exception) {
            null
        }
        if (raw != null) {
            prefs.edit().putString(KEY_ITEMS_JSON, raw).apply()
        }
        _watchlistFlow.value = snapshot
    }

    fun getAll(): List<WatchlistItem> = loadFromPrefs()

    fun contains(contentId: String, slug: String? = null): Boolean {
        val items = loadFromPrefs()
        return items.any {
            (contentId.isNotBlank() && it.contentId == contentId) ||
                (!slug.isNullOrBlank() && it.slug.equals(slug, ignoreCase = true))
        }
    }

    fun addOrUpdate(item: WatchlistItem) = synchronized(this) {
        val list = loadFromPrefs().toMutableList()
        list.removeAll {
            it.contentId == item.contentId ||
                (item.slug.isNotBlank() && it.slug.equals(item.slug, ignoreCase = true))
        }
        list.add(0, item.copy(addedAt = System.currentTimeMillis()))
        saveToPrefs(list.take(MAX_ITEMS))
    }

    fun remove(contentId: String, slug: String? = null) = synchronized(this) {
        val list = loadFromPrefs().toMutableList()
        val removed = list.removeAll {
            (contentId.isNotBlank() && it.contentId == contentId) ||
                (!slug.isNullOrBlank() && it.slug.equals(slug, ignoreCase = true))
        }
        if (removed) {
            saveToPrefs(list)
        }
    }

    fun markSynced(contentId: String) = synchronized(this) {
        val list = loadFromPrefs().toMutableList()
        val idx = list.indexOfFirst { it.contentId == contentId }
        if (idx >= 0 && !list[idx].syncedToAccount) {
            list[idx] = list[idx].copy(syncedToAccount = true)
            saveToPrefs(list)
        }
    }

    fun mergeRemoteItems(
        remoteItems: List<WatchlistItem>,
        recentlyMutatedIds: Set<String> = emptySet()
    ) = synchronized(this) {
        val current = loadFromPrefs()
        val localById = current.associateBy { it.contentId }
        val remoteIds = HashSet<String>(remoteItems.size)
        val merged = mutableListOf<WatchlistItem>()

        for (remote in remoteItems) {
            if (remote.contentId.isBlank()) continue
            remoteIds.add(remote.contentId)
            if (remote.contentId in recentlyMutatedIds) {
                localById[remote.contentId]?.let { merged.add(it) }
                continue
            }
            val local = localById[remote.contentId]
            merged.add(
                remote.copy(
                    posterUrl = remote.posterUrl?.takeIf { it.isNotBlank() } ?: local?.posterUrl,
                    backdropUrl = remote.backdropUrl?.takeIf { it.isNotBlank() } ?: local?.backdropUrl,
                    voteAverage = remote.voteAverage?.takeIf { it.isNotBlank() } ?: local?.voteAverage,
                    year = remote.year?.takeIf { it.isNotBlank() } ?: local?.year,
                    syncedToAccount = true
                )
            )
        }

        for (local in current) {
            if (local.contentId in remoteIds) continue
            if (!local.syncedToAccount || local.contentId in recentlyMutatedIds) {
                merged.add(local)
            }
        }

        val sorted = merged.sortedByDescending { it.addedAt }.take(MAX_ITEMS)
        saveToPrefs(sorted)
    }

    fun clearSyncedItems() = synchronized(this) {
        val localOnly = loadFromPrefs().filter { !it.syncedToAccount }
        saveToPrefs(localOnly)
    }

    fun clearAll() = synchronized(this) {
        prefs.edit().clear().apply()
        memoryItems = emptyList()
        _watchlistFlow.value = emptyList()
    }

    companion object {
        private const val KEY_ITEMS_JSON = "watchlist_items_json"
        private const val MAX_ITEMS = 120

        @Volatile
        private var INSTANCE: WatchlistStore? = null

        fun getInstance(context: Context): WatchlistStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WatchlistStore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
