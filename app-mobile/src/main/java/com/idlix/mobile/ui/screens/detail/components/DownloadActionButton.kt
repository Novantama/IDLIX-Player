package com.idlix.mobile.ui.screens.detail.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.idlix.mobile.R
import com.idlix.mobile.download.DownloadStatus
import com.idlix.mobile.download.OfflineDownloadItem
import com.idlix.mobile.ui.theme.IdlixRed

/** Download CTA on the detail page; reflects live status of [item] (null = not downloaded). */
@Composable
fun DownloadActionButton(
    item: OfflineDownloadItem?,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onPlayOffline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Notification permission only affects the progress notification; download proceeds either way.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onDownload() }
    val startDownload: () -> Unit = {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onDownload()
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val (icon, label, action) = when {
                item == null -> Triple(Icons.Default.Download, stringResource(R.string.download_action), startDownload)
                item.isPlayableOffline -> Triple(Icons.Default.PlayArrow, stringResource(R.string.download_play_offline), onPlayOffline)
                item.isActive -> Triple(Icons.Default.Pause, stringResource(R.string.download_pause), onPause)
                item.status == DownloadStatus.FAILED -> Triple(Icons.Default.Refresh, stringResource(R.string.download_failed_retry), onResume)
                else -> Triple(Icons.Default.Download, stringResource(R.string.download_resume), onResume)
            }
            OutlinedButton(
                onClick = action,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (item != null) {
                Surface(
                    color = Color.White.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDelete)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.download_delete),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        if (item != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = downloadStatusText(item),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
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
    }
}

@Composable
fun downloadStatusText(item: OfflineDownloadItem): String = when (item.status) {
    DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
    DownloadStatus.RESOLVING -> stringResource(R.string.download_status_resolving)
    DownloadStatus.DOWNLOADING -> stringResource(R.string.download_status_downloading, item.progressPercent, item.formattedSize)
    DownloadStatus.PAUSED -> stringResource(R.string.download_status_paused, item.progressPercent, item.formattedSize)
    DownloadStatus.COMPLETED -> stringResource(R.string.download_status_completed, "${item.qualityLabel} • ${item.formattedSize}")
    DownloadStatus.FAILED -> stringResource(R.string.download_status_failed, item.errorMessage.orEmpty())
}
