package com.idlix.tv.ui.screens.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.idlix.data.local.AuthSessionStore
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.model.AuthState
import com.idlix.data.model.CuratedRow
import com.idlix.data.model.MovieItem
import com.idlix.data.model.SeriesItem
import com.idlix.data.model.WatchHistoryItem
import com.idlix.data.repository.IdlixRepository
import com.idlix.data.repository.WatchProgressSyncRepository
import com.idlix.tv.channel.TvChannelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val heroMovie: MovieItem? = null,
    val continueWatching: List<WatchHistoryItem> = emptyList(),
    val recommendations: List<MovieItem> = emptyList(),
    val curatedRows: List<CuratedRow> = emptyList(),
    val trendingRanks: Map<String, Int> = emptyMap(),
    val trending: List<MovieItem> = emptyList(),
    val popularMovies: List<MovieItem> = emptyList(),
    val popularSeries: List<SeriesItem> = emptyList(),
    val actionMovies: List<MovieItem> = emptyList(),
    val error: String? = null
)

class HomeViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository = IdlixRepository()
    private val historyStore = WatchHistoryStore.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // Collect unfinished watch history items reactively
        viewModelScope.launch {
            historyStore.historyFlow.collect { allItems ->
                val unfinished = allItems.filter { it.isUnfinished }
                _uiState.value = _uiState.value.copy(continueWatching = unfinished)
            }
        }
        viewModelScope.launch {
            AuthSessionStore.authState.collect { state ->
                if (state is AuthState.Authenticated) {
                    val recs = WatchProgressSyncRepository.default.fetchRecommendations().map { it.toMovieItem() }
                    _uiState.value = _uiState.value.copy(recommendations = recs)
                } else {
                    _uiState.value = _uiState.value.copy(recommendations = emptyList())
                }
            }
        }
        loadHomeData()
    }

    fun loadHomeData() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            WatchProgressSyncRepository.default.syncFromServerAsync(getApplication(), force = false)
            try {
                coroutineScope {
                    val trendingDeferred = async { repository.getTrendingMovies() }
                    val popularDeferred = async { repository.getPopularMovies() }
                    val seriesDeferred = async { repository.getPopularSeries() }
                    val actionDeferred = async { repository.getMoviesByGenre("action") }
                    val recsDeferred = async { WatchProgressSyncRepository.default.fetchRecommendations().map { it.toMovieItem() } }
                    val curatedDeferred = async { repository.getHomepageCurated() }
                    val ranksDeferred = async { repository.getTrendingRankMap() }

                    val trending = trendingDeferred.await()
                    val popular = popularDeferred.await()
                    val series = seriesDeferred.await()
                    val action = actionDeferred.await()
                    val recs = recsDeferred.await()
                    val (featuredHero, curatedRows) = curatedDeferred.await()
                    val rankMap = ranksDeferred.await()
                    val unfinished = historyStore.getUnfinishedItems()

                    val hero = featuredHero.firstOrNull() ?: trending.firstOrNull() ?: popular.firstOrNull()

                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        heroMovie = hero,
                        continueWatching = unfinished,
                        recommendations = recs,
                        curatedRows = curatedRows,
                        trendingRanks = rankMap,
                        trending = trending,
                        popularMovies = popular,
                        popularSeries = series,
                        actionMovies = action
                    )

                    launch(Dispatchers.IO) {
                        TvChannelManager.publishCatalogChannels(
                            context = getApplication(),
                            trending = trending,
                            popularMovies = popular,
                            popularSeries = series
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.localizedMessage ?: "Terjadi kesalahan saat memuat data"
                )
            }
        }
    }

    fun refreshContinueWatching() {
        val unfinished = historyStore.getUnfinishedItems()
        _uiState.value = _uiState.value.copy(continueWatching = unfinished)
        WatchProgressSyncRepository.default.syncFromServerAsync(getApplication(), force = false)
    }

    fun removeFromHistory(contentId: String) {
        val itemType = historyStore.getAllHistory().firstOrNull { it.contentId == contentId }?.contentType
        WatchProgressSyncRepository.default.dismissItem(historyStore, contentId, itemType)
        refreshContinueWatching()
    }

    fun setHeroMovie(movie: MovieItem) {
        _uiState.value = _uiState.value.copy(heroMovie = movie)
    }
}
