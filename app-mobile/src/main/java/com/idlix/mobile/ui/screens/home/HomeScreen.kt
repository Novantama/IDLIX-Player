package com.idlix.mobile.ui.screens.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.idlix.data.model.WatchHistoryItem
import com.idlix.mobile.R
import com.idlix.mobile.ui.components.ContinueWatchingSection
import com.idlix.mobile.ui.components.HeroBannerPager
import com.idlix.mobile.ui.components.MovieSwimlane
import com.idlix.mobile.ui.components.SeriesSwimlane
import com.idlix.mobile.ui.theme.BackgroundDark
import com.idlix.mobile.ui.theme.IdlixRed
import com.idlix.mobile.ui.theme.SurfaceDark
import com.idlix.mobile.ui.theme.TextMuted
import com.idlix.mobile.ui.theme.TextWhite

@Composable
fun HomeScreen(
    onNavigateToDetail: (contentType: String, slug: String) -> Unit,
    onContinueWatchingClick: (WatchHistoryItem) -> Unit = { item ->
        val slug = item.slug?.takeIf { it.isNotBlank() } ?: item.contentId
        onNavigateToDetail(item.contentType, slug)
    },
    onNavigateToSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showNotificationsSheet by remember { mutableStateOf(false) }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Always keep Header Bar (Logo & Settings Button) reachable even on error/loading
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.idlix_logo),
                    contentDescription = "IDLIX Logo",
                    modifier = Modifier.height(28.dp)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.isAuthenticated) {
                        IconButton(onClick = {
                            showNotificationsSheet = true
                            viewModel.loadNotifications()
                        }) {
                            Box {
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = "Notifikasi",
                                    tint = TextWhite
                                )
                                if (uiState.unreadNotifications > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .background(IdlixRed, androidx.compose.foundation.shape.CircleShape)
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.settings),
                            tint = TextWhite
                        )
                    }
                }
            }

            if (uiState.isLoading && !uiState.isRefreshing) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = IdlixRed)
                }
            } else if (uiState.error != null && uiState.bannerMovies.isEmpty() && uiState.continueWatching.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.unable_to_connect),
                            color = TextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.error ?: "",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.loadData() },
                            colors = ButtonDefaults.buttonColors(containerColor = IdlixRed),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.retry),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {

                if (uiState.bannerMovies.isNotEmpty()) {
                    HeroBannerPager(
                        movies = uiState.bannerMovies,
                        onItemClick = { slug -> onNavigateToDetail("movie", slug) }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (uiState.continueWatching.isNotEmpty()) {
                    ContinueWatchingSection(
                        items = uiState.continueWatching,
                        onItemClick = { item -> onContinueWatchingClick(item) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (uiState.recommendations.isNotEmpty()) {
                    MovieSwimlane(
                        title = "Rekomendasi Untukmu",
                        movies = uiState.recommendations,
                        onMovieClick = { slug ->
                            val itemType = uiState.recommendations.firstOrNull { it.slug == slug }?.contentType ?: "movie"
                            onNavigateToDetail(itemType, slug)
                        }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (uiState.bannerMovies.isEmpty() && uiState.popularMovies.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = uiState.error ?: stringResource(R.string.failed_load_recommendations),
                                color = TextWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { viewModel.loadData() },
                                colors = ButtonDefaults.buttonColors(containerColor = IdlixRed),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.retry),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (uiState.trending.isNotEmpty()) {
                    MovieSwimlane(
                        title = stringResource(R.string.trending_now),
                        movies = uiState.trending,
                        rankMap = uiState.trendingRanks,
                        onMovieClick = { slug -> onNavigateToDetail("movie", slug) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (uiState.popularSeries.isNotEmpty()) {
                    SeriesSwimlane(
                        title = stringResource(R.string.popular_series),
                        seriesList = uiState.popularSeries,
                        onSeriesClick = { slug -> onNavigateToDetail("series", slug) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (uiState.popularMovies.isNotEmpty()) {
                    MovieSwimlane(
                        title = stringResource(R.string.popular_movies),
                        movies = uiState.popularMovies,
                        onMovieClick = { slug -> onNavigateToDetail("movie", slug) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (uiState.actionMovies.isNotEmpty()) {
                    MovieSwimlane(
                        title = stringResource(R.string.movies_action),
                        movies = uiState.actionMovies,
                        onMovieClick = { slug -> onNavigateToDetail("movie", slug) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (uiState.comedyMovies.isNotEmpty()) {
                    MovieSwimlane(
                        title = stringResource(R.string.movies_comedy),
                        movies = uiState.comedyMovies,
                        onMovieClick = { slug -> onNavigateToDetail("movie", slug) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                uiState.curatedRows.forEach { row ->
                    if (row.items.isNotEmpty()) {
                        MovieSwimlane(
                            title = row.title,
                            movies = row.items,
                            rankMap = uiState.trendingRanks,
                            onMovieClick = { slug ->
                                val itemType = row.items.firstOrNull { it.slug == slug }?.contentType ?: "movie"
                                onNavigateToDetail(itemType, slug)
                            }
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                Spacer(modifier = Modifier.height(40.dp))
            }
            }
        }
    }

    if (showNotificationsSheet) {
        @OptIn(ExperimentalMaterial3Api::class)
        ModalBottomSheet(
            onDismissRequest = { showNotificationsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceDark,
            contentColor = TextWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notifikasi & Rilis Baru", color = TextWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (uiState.unreadNotifications > 0) {
                        TextButton(onClick = { viewModel.markAllNotificationsRead() }) {
                            Text("Tandai Dibaca", color = IdlixRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (uiState.isLoadingNotifications) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = IdlixRed, modifier = Modifier.size(24.dp))
                    }
                } else if (uiState.notifications.isEmpty()) {
                    Text(
                        text = "Belum ada notifikasi baru untuk akun Anda.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.notifications.take(20).forEach { notif ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (notif.effectiveRead) BackgroundDark else IdlixRed.copy(alpha = 0.14f)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                onClick = {
                                    if (!notif.effectiveRead) viewModel.markNotificationRead(notif.id)
                                    notif.extractTargetNav()?.let { (type, slug) ->
                                        showNotificationsSheet = false
                                        onNavigateToDetail(type, slug)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = notif.displayTitle,
                                        color = TextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = if (notif.effectiveRead) FontWeight.Medium else FontWeight.Bold
                                    )
                                    if (notif.displayBody.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = notif.displayBody,
                                            color = TextMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
