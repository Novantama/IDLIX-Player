package com.idlix.tv.ui.screens.watchlist

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.idlix.data.local.WatchlistStore
import com.idlix.data.model.WatchlistItem
import com.idlix.data.repository.WatchlistSyncRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TvWatchlistUiState(
    val items: List<WatchlistItem> = emptyList(),
    val isLoading: Boolean = false
)

class WatchlistViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val store = WatchlistStore.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow(TvWatchlistUiState(items = store.getAll()))
    val uiState: StateFlow<TvWatchlistUiState> = _uiState.asStateFlow()

    init {
        WatchlistSyncRepository.default.syncFromServerAsync(getApplication(), force = true)
        viewModelScope.launch {
            store.watchlistFlow.collect { items ->
                _uiState.value = TvWatchlistUiState(items = items, isLoading = false)
            }
        }
    }

    fun removeItem(item: WatchlistItem) {
        WatchlistSyncRepository.default.removeFromWatchlist(
            store = store,
            contentId = item.contentId,
            contentType = item.contentType,
            slug = item.slug
        )
    }
}
