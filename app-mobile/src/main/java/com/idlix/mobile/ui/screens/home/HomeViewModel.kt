package com.idlix.mobile.ui.screens.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.model.AccountNotificationItem
import com.idlix.data.model.AuthState
import com.idlix.data.model.CuratedRow
import com.idlix.data.model.MovieItem
import com.idlix.data.model.SeriesItem
import com.idlix.data.model.WatchHistoryItem
import com.idlix.data.repository.AuthRepository
import com.idlix.data.repository.IdlixRepository
import com.idlix.data.repository.WatchProgressSyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val bannerMovies: List<MovieItem> = emptyList(),
    val continueWatching: List<WatchHistoryItem> = emptyList(),
    val recommendations: List<MovieItem> = emptyList(),
    val curatedRows: List<CuratedRow> = emptyList(),
    val trendingRanks: Map<String, Int> = emptyMap(),
    val unreadNotifications: Int = 0,
    val notifications: List<AccountNotificationItem> = emptyList(),
    val isLoadingNotifications: Boolean = false,
    val isAuthenticated: Boolean = AuthSessionStore.isAuthenticated(),
    val popularMovies: List<MovieItem> = emptyList(),
    val popularSeries: List<SeriesItem> = emptyList(),
    val trending: List<MovieItem> = emptyList(),
    val actionMovies: List<MovieItem> = emptyList(),
    val comedyMovies: List<MovieItem> = emptyList(),
    val error: String? = null
)

class HomeViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository = IdlixRepository()
    private val authRepository = AuthRepository()
    private val historyStore = WatchHistoryStore.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        // Collect unfinished watch history
        viewModelScope.launch {
            historyStore.historyFlow.collect { items ->
                val unfinished = items.filter { it.isUnfinished }
                _uiState.value = _uiState.value.copy(continueWatching = unfinished)
            }
        }
        viewModelScope.launch {
            AuthSessionStore.authState.collect { state ->
                if (state is AuthState.Authenticated) {
                    val recs = WatchProgressSyncRepository.default.fetchRecommendations().map { it.toMovieItem() }
                    val unread = authRepository.getUnreadNotificationCount()
                    _uiState.value = _uiState.value.copy(
                        isAuthenticated = true,
                        recommendations = recs,
                        unreadNotifications = unread
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        isAuthenticated = false,
                        recommendations = emptyList(),
                        unreadNotifications = 0,
                        notifications = emptyList()
                    )
                }
            }
        }
        loadData()
    }

    fun refresh() {
        _uiState.value = _uiState.value.copy(isRefreshing = true)
        loadData()
    }

    fun loadData() {
        val isManualRefresh = _uiState.value.isRefreshing
        WatchProgressSyncRepository.default.syncFromServerAsync(getApplication(), force = isManualRefresh)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (_uiState.value.bannerMovies.isEmpty()) {
                _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            }
            try {
                var popular = repository.getPopularMovies()
                var series = repository.getPopularSeries()
                var trending = repository.getTrendingMovies()

                // If all returned empty, wait 1s and retry once (network socket warmup on startup)
                if (popular.isEmpty() && trending.isEmpty() && series.isEmpty()) {
                    kotlinx.coroutines.delay(1000)
                    popular = repository.getPopularMovies()
                    series = repository.getPopularSeries()
                    trending = repository.getTrendingMovies()
                }

                if (popular.isEmpty() && trending.isEmpty() && series.isEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = "Gagal memuat rekomendasi film & serial. Silakan periksa koneksi internet."
                    )
                    return@launch
                }

                val action = repository.getMoviesByGenre("action")
                val comedy = repository.getMoviesByGenre("comedy")
                val (featuredHero, curatedRows) = repository.getHomepageCurated()
                val rankMap = repository.getTrendingRankMap()
                val recs = if (AuthSessionStore.isAuthenticated()) {
                    WatchProgressSyncRepository.default.fetchRecommendations().map { it.toMovieItem() }
                } else {
                    emptyList()
                }
                val unread = if (AuthSessionStore.isAuthenticated()) {
                    authRepository.getUnreadNotificationCount()
                } else 0

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    bannerMovies = featuredHero.ifEmpty { trending.ifEmpty { popular } }.take(5),
                    recommendations = recs,
                    curatedRows = curatedRows,
                    trendingRanks = rankMap,
                    unreadNotifications = unread,
                    popularMovies = popular,
                    popularSeries = series,
                    trending = trending,
                    actionMovies = action,
                    comedyMovies = comedy,
                    error = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = e.localizedMessage ?: "Failed to load data"
                )
            }
        }
    }

    fun loadNotifications() {
        if (!AuthSessionStore.isAuthenticated()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingNotifications = true)
            val list = authRepository.getNotifications(limit = 25).getOrDefault(emptyList())
            val unread = list.count { !it.effectiveRead }
            _uiState.value = _uiState.value.copy(
                notifications = list,
                unreadNotifications = unread,
                isLoadingNotifications = false
            )
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            authRepository.markNotificationRead(id)
            val updated = _uiState.value.notifications.map {
                if (it.id == id) it.copy(isRead = true, read = true) else it
            }
            _uiState.value = _uiState.value.copy(
                notifications = updated,
                unreadNotifications = updated.count { !it.effectiveRead }
            )
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            authRepository.markAllNotificationsRead()
            val updated = _uiState.value.notifications.map { it.copy(isRead = true, read = true) }
            _uiState.value = _uiState.value.copy(notifications = updated, unreadNotifications = 0)
        }
    }
}
