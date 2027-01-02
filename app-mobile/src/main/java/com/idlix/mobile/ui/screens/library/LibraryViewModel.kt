package com.idlix.mobile.ui.screens.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.local.WatchlistStore
import com.idlix.data.model.WatchHistoryItem
import com.idlix.data.model.WatchlistItem
import com.idlix.data.repository.WatchProgressSyncRepository
import com.idlix.data.repository.WatchlistSyncRepository
import com.idlix.mobile.download.OfflineDownloadItem
import com.idlix.mobile.download.OfflineDownloadManager
import com.idlix.mobile.download.OfflineDownloadStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class LibraryTab {
    HISTORY,
    WATCHLIST,
    DOWNLOADS
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.HISTORY,
    val historyItems: List<WatchHistoryItem> = emptyList(),
    val watchlistItems: List<WatchlistItem> = emptyList(),
    val downloadItems: List<OfflineDownloadItem> = emptyList(),
    val totalStorageBytes: Long = 0L,
    val isLoading: Boolean = false
)

class LibraryViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val historyStore = WatchHistoryStore.getInstance(application.applicationContext)
    private val watchlistStore = WatchlistStore.getInstance(application.applicationContext)
    private val downloadStore = OfflineDownloadStore.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        WatchProgressSyncRepository.default.syncFromServerAsync(getApplication(), force = true)
        WatchlistSyncRepository.default.syncFromServerAsync(getApplication(), force = true)
        viewModelScope.launch {
            historyStore.historyFlow.collect { items ->
                _uiState.value = _uiState.value.copy(historyItems = items)
            }
        }
        viewModelScope.launch {
            watchlistStore.watchlistFlow.collect { items ->
                _uiState.value = _uiState.value.copy(watchlistItems = items)
            }
        }
        viewModelScope.launch {
            downloadStore.downloadsFlow.collect { items ->
                val totalBytes = items.sumOf { it.downloadedBytes }
                _uiState.value = _uiState.value.copy(
                    downloadItems = items,
                    totalStorageBytes = totalBytes
                )
            }
        }
    }

    fun selectTab(tab: LibraryTab) {
        _uiState.value = _uiState.value.copy(selectedTab = tab)
    }

    fun removeItem(contentId: String) {
        val itemType = historyStore.getAllHistory().firstOrNull { it.contentId == contentId }?.contentType
        WatchProgressSyncRepository.default.dismissItem(historyStore, contentId, itemType)
    }

    fun removeWatchlistItem(item: WatchlistItem) {
        WatchlistSyncRepository.default.removeFromWatchlist(
            store = watchlistStore,
            contentId = item.contentId,
            contentType = item.contentType,
            slug = item.slug
        )
    }

    fun clearAll() {
        WatchProgressSyncRepository.default.clearAllHistory(historyStore)
    }

    fun pauseDownload(contentId: String) {
        OfflineDownloadManager.pauseDownload(getApplication(), contentId)
    }

    fun resumeDownload(contentId: String) {
        OfflineDownloadManager.resumeDownload(getApplication(), contentId)
    }

    fun removeDownload(contentId: String) {
        OfflineDownloadManager.cancelAndRemoveDownload(getApplication(), contentId)
    }

    fun clearAllDownloads() {
        OfflineDownloadManager.clearAllDownloads(getApplication())
    }

    fun pauseAllDownloads() {
        OfflineDownloadManager.pauseAllDownloads(getApplication())
    }

    fun resumeAllDownloads() {
        OfflineDownloadManager.resumeAllDownloads(getApplication())
    }
}
