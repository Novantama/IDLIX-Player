package com.idlix.mobile.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import coil.compose.AsyncImage
import com.idlix.mobile.R
import com.idlix.mobile.download.DownloadStatus
import com.idlix.mobile.download.OfflineDownloadItem
import com.idlix.mobile.ui.screens.detail.components.downloadStatusText
import com.idlix.mobile.ui.theme.IdlixRed
import com.idlix.mobile.ui.theme.SurfaceDark
import com.idlix.mobile.ui.theme.TextMuted
import com.idlix.mobile.ui.theme.TextWhite

private enum class DownloadFilterTab(val label: String) {
    ALL("Semua"),
    ACTIVE("Aktif"),
    COMPLETED("Selesai")
}

@Composable
fun OfflineDownloadsList(
    items: List<OfflineDownloadItem>,
    totalStorageBytes: Long,
    onPlay: (OfflineDownloadItem) -> Unit,
    onPause: (OfflineDownloadItem) -> Unit,
    onResume: (OfflineDownloadItem) -> Unit,
    onDelete: (OfflineDownloadItem) -> Unit,
    onPauseAll: () -> Unit = {},
    onResumeAll: () -> Unit = {}
) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.download_empty_title), color = TextWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(stringResource(R.string.download_empty_desc), color = TextMuted, fontSize = 13.sp)
            }
        }
        return
    }

    var selectedFilter by remember { mutableStateOf(DownloadFilterTab.ALL) }
    val activeItems = items.filter { !it.isPlayableOffline }
    val completedItems = items.filter { it.isPlayableOffline }
    val hasRunning = items.any { it.isActive || it.status == DownloadStatus.QUEUED }
    val hasPausedOrFailed = items.any { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED }

    val visibleItems = when (selectedFilter) {
        DownloadFilterTab.ALL -> items
        DownloadFilterTab.ACTIVE -> activeItems
        DownloadFilterTab.COMPLETED -> completedItems
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        R.string.download_storage_summary,
                        items.size,
                        OfflineDownloadItem.formatBytes(totalStorageBytes)
                    ),
                    color = TextMuted,
                    fontSize = 12.sp
                )

                // Filter chips + Pause/Resume All controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DownloadFilterTab.entries.forEach { tab ->
                        val count = when (tab) {
                            DownloadFilterTab.ALL -> items.size
                            DownloadFilterTab.ACTIVE -> activeItems.size
                            DownloadFilterTab.COMPLETED -> completedItems.size
                        }
                        val selected = selectedFilter == tab
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = tab },
                            label = {
                                Text(
                                    text = "${tab.label} ($count)",
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = IdlixRed,
                                selectedLabelColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.08f),
                                labelColor = TextMuted
                            ),
                            border = null
                        )
                    }
                }

                if (hasRunning || hasPausedOrFailed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasRunning) {
                            OutlinedButton(
                                onClick = onPauseAll,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(40.dp)
                            ) {
                                Icon(Icons.Default.Pause, contentDescription = null, tint = TextWhite, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Jeda Semua", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                        if (hasPausedOrFailed) {
                            OutlinedButton(
                                onClick = onResumeAll,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(40.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = IdlixRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Lanjutkan Semua", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        if (visibleItems.isEmpty()) {
            item {
                Text(
                    text = if (selectedFilter == DownloadFilterTab.ACTIVE) "Tidak ada unduhan aktif." else "Belum ada unduhan yang selesai.",
                    color = TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        } else {
            items(visibleItems, key = { it.contentId }) { item ->
                DownloadRow(item, onPlay, onPause, onResume, onDelete)
            }
        }
    }
}

@Composable
private fun DownloadRow(
    item: OfflineDownloadItem,
    onPlay: (OfflineDownloadItem) -> Unit,
    onPause: (OfflineDownloadItem) -> Unit,
    onResume: (OfflineDownloadItem) -> Unit,
    onDelete: (OfflineDownloadItem) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceDark)
            .clickable(enabled = item.isPlayableOffline) { onPlay(item) }
            .padding(8.dp)
    ) {
        AsyncImage(
            model = item.effectivePosterModel,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.width(64.dp).height(92.dp).clip(RoundedCornerShape(6.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(downloadStatusText(item), color = TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.isActive || item.status == DownloadStatus.PAUSED) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { item.progressPercent / 100f },
                    color = IdlixRed,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
        val (icon, contentDescRes, action) = when {
            item.isPlayableOffline -> Triple(Icons.Default.PlayArrow, R.string.download_play_offline, onPlay)
            item.isActive -> Triple(Icons.Default.Pause, R.string.download_pause, onPause)
            item.status == DownloadStatus.FAILED -> Triple(Icons.Default.Refresh, R.string.download_failed_retry, onResume)
            else -> Triple(Icons.Default.Download, R.string.download_resume, onResume)
        }
        IconButton(onClick = { action(item) }) {
            Icon(icon, contentDescription = stringResource(contentDescRes), tint = TextWhite, modifier = Modifier.size(24.dp))
        }
        IconButton(onClick = { onDelete(item) }) {
            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.download_delete), tint = TextMuted)
        }
    }
}
