package com.idlix.mobile.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.idlix.data.model.WatchHistoryItem
import com.idlix.mobile.R
import com.idlix.mobile.ui.components.ContinueWatchingCard
import com.idlix.mobile.ui.theme.BackgroundDark
import com.idlix.mobile.ui.theme.IdlixRed
import com.idlix.mobile.ui.theme.SurfaceDark
import com.idlix.mobile.ui.theme.TextMuted
import com.idlix.mobile.ui.theme.TextWhite

@Composable
fun LibraryScreen(
    onNavigateToDetail: (contentType: String, slug: String) -> Unit,
    onHistoryItemClick: (WatchHistoryItem) -> Unit = { item ->
        val slug = item.slug?.takeIf { it.isNotBlank() } ?: item.contentId
        onNavigateToDetail(item.contentType, slug)
    },
    onNavigateToSettings: () -> Unit,
    initialTab: String? = null,
    onPlayOffline: (contentId: String) -> Unit = {},
    viewModel: LibraryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(initialTab) {
        if (initialTab == "downloads") viewModel.selectTab(LibraryTab.DOWNLOADS)
    }
    val isDownloadsTab = uiState.selectedTab == LibraryTab.DOWNLOADS
    val isWatchlistTab = uiState.selectedTab == LibraryTab.WATCHLIST

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.library),
                color = TextWhite,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )

            Row {
                if (!isWatchlistTab && (if (isDownloadsTab) uiState.downloadItems.isNotEmpty() else uiState.historyItems.isNotEmpty())) {
                    IconButton(onClick = { showClearDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.clear_all),
                            tint = TextMuted
                        )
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

        androidx.compose.material3.TabRow(
            selectedTabIndex = uiState.selectedTab.ordinal,
            containerColor = BackgroundDark,
            contentColor = IdlixRed,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[uiState.selectedTab.ordinal]),
                    color = IdlixRed
                )
            }
        ) {
            androidx.compose.material3.Tab(
                selected = uiState.selectedTab == LibraryTab.HISTORY,
                onClick = { viewModel.selectTab(LibraryTab.HISTORY) },
                selectedContentColor = IdlixRed,
                unselectedContentColor = TextMuted,
                text = {
                    Text(
                        text = stringResource(R.string.tab_watch_history),
                        fontSize = 13.sp,
                        fontWeight = if (uiState.selectedTab == LibraryTab.HISTORY) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
            androidx.compose.material3.Tab(
                selected = isWatchlistTab,
                onClick = { viewModel.selectTab(LibraryTab.WATCHLIST) },
                selectedContentColor = IdlixRed,
                unselectedContentColor = TextMuted,
                text = {
                    Text(
                        text = stringResource(R.string.my_list),
                        fontSize = 13.sp,
                        fontWeight = if (isWatchlistTab) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
            androidx.compose.material3.Tab(
                selected = isDownloadsTab,
                onClick = { viewModel.selectTab(LibraryTab.DOWNLOADS) },
                selectedContentColor = IdlixRed,
                unselectedContentColor = TextMuted,
                text = {
                    Text(
                        text = stringResource(R.string.tab_offline_downloads),
                        fontSize = 13.sp,
                        fontWeight = if (isDownloadsTab) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }

        if (isWatchlistTab) {
            if (uiState.watchlistItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Daftar Saya Masih Kosong",
                            color = TextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Simpan film atau serial untuk ditonton nanti di HP atau TV.",
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.watchlistItems, key = { "${it.contentType}:${it.contentId}" }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onNavigateToDetail(item.contentType, item.slug) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceDark)
                            ) {
                                AsyncImage(
                                    model = item.posterUrl ?: item.backdropUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { viewModel.removeWatchlistItem(item) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(32.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Hapus dari Daftar Saya",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.title,
                                color = TextWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else if (isDownloadsTab) {
            OfflineDownloadsList(
                items = uiState.downloadItems,
                totalStorageBytes = uiState.totalStorageBytes,
                onPlay = { onPlayOffline(it.contentId) },
                onPause = { viewModel.pauseDownload(it.contentId) },
                onResume = { viewModel.resumeDownload(it.contentId) },
                onDelete = { viewModel.removeDownload(it.contentId) },
                onPauseAll = { viewModel.pauseAllDownloads() },
                onResumeAll = { viewModel.resumeAllDownloads() }
            )
        } else if (uiState.historyItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.no_history_title),
                        color = TextWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.no_history_desc),
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.historyItems, key = { it.contentId }) { item ->
                    ContinueWatchingCard(
                        item = item,
                        onClick = { onHistoryItemClick(item) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(if (isDownloadsTab) R.string.download_clear_all_title else R.string.clear_history_title)) },
            text = { Text(stringResource(if (isDownloadsTab) R.string.download_clear_all_message else R.string.clear_history_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        if (isDownloadsTab) viewModel.clearAllDownloads() else viewModel.clearAll()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IdlixRed),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.clear_all),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            containerColor = SurfaceDark,
            titleContentColor = TextWhite,
            textContentColor = TextMuted
        )
    }
}
