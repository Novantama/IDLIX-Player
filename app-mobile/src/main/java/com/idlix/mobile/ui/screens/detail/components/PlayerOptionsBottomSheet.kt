package com.idlix.mobile.ui.screens.detail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.idlix.mobile.ui.theme.BackgroundElevated
import com.idlix.mobile.ui.theme.IdlixRed
import com.idlix.mobile.ui.theme.TextMuted
import com.idlix.mobile.ui.theme.TextWhite
import com.idlix.player.ui.AudioTrackOption
import com.idlix.player.ui.PlayerTrackUtils
import com.idlix.player.ui.PlayerVideoInfo
import com.idlix.player.ui.VideoQualityOption

enum class PlayerOptionsTab(val label: String) {
    QUALITY("Kualitas"),
    AUDIO("Audio"),
    SEEK("Lompat Waktu"),
    INFO("Info Video")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOptionsBottomSheet(
    isVisible: Boolean,
    qualityOptions: List<VideoQualityOption>,
    isQualityAuto: Boolean,
    audioOptions: List<AudioTrackOption>,
    isAudioAuto: Boolean,
    videoInfo: PlayerVideoInfo?,
    currentPositionMs: Long,
    durationMs: Long,
    onSelectQuality: (VideoQualityOption?) -> Unit,
    onSelectAudio: (AudioTrackOption?) -> Unit,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf(PlayerOptionsTab.QUALITY) }

    var seekHours by remember { mutableIntStateOf(0) }
    var seekMinutes by remember { mutableIntStateOf(0) }
    var seekSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            val totalSec = (currentPositionMs.coerceAtLeast(0L) / 1000L).toInt()
            seekHours = totalSec / 3600
            seekMinutes = (totalSec % 3600) / 60
            seekSeconds = totalSec % 60
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BackgroundElevated,
        contentColor = TextWhite,
        dragHandle = {
            Surface(
                modifier = Modifier.padding(vertical = 10.dp),
                color = Color.White.copy(alpha = 0.2f),
                shape = RoundedCornerShape(2.dp)
            ) {
                Box(modifier = Modifier.size(width = 36.dp, height = 4.dp))
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = IdlixRed,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Opsi Pemutar",
                    color = TextWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayerOptionsTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val icon = when (tab) {
                        PlayerOptionsTab.QUALITY -> Icons.Default.HighQuality
                        PlayerOptionsTab.AUDIO -> Icons.Default.GraphicEq
                        PlayerOptionsTab.SEEK -> Icons.Default.Schedule
                        PlayerOptionsTab.INFO -> Icons.Default.Info
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { activeTab = tab },
                        leadingIcon = {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IdlixRed,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White,
                            containerColor = Color.White.copy(alpha = 0.08f),
                            labelColor = TextMuted,
                            iconColor = TextMuted
                        ),
                        border = null
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (activeTab) {
                    PlayerOptionsTab.QUALITY -> {
                        OptionRow(
                            label = "Auto (Rekomendasi)",
                            selected = isQualityAuto,
                            onClick = { onSelectQuality(null) }
                        )
                        if (qualityOptions.isEmpty()) {
                            Text(
                                text = "Pilihan resolusi sedang dimuat atau hanya tersedia satu kualitas.",
                                color = TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            qualityOptions.forEach { opt ->
                                OptionRow(
                                    label = opt.label,
                                    selected = !isQualityAuto && opt.isSelected,
                                    onClick = { onSelectQuality(opt) }
                                )
                            }
                        }
                    }

                    PlayerOptionsTab.AUDIO -> {
                        OptionRow(
                            label = "Auto (Default)",
                            selected = isAudioAuto,
                            onClick = { onSelectAudio(null) }
                        )
                        if (audioOptions.size <= 1) {
                            Text(
                                text = if (audioOptions.isEmpty()) {
                                    "Tidak ada informasi trek audio tambahan."
                                } else {
                                    "Hanya tersedia 1 trek audio (${audioOptions.first().label})."
                                },
                                color = TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            audioOptions.forEach { opt ->
                                OptionRow(
                                    label = opt.label,
                                    selected = !isAudioAuto && opt.isSelected,
                                    onClick = { onSelectAudio(opt) }
                                )
                            }
                        }
                    }

                    PlayerOptionsTab.SEEK -> {
                        val maxHours = ((durationMs / 1000L) / 3600L).toInt().coerceAtLeast(5)
                        val previewMs = PlayerTrackUtils.parseSeekTimeToMs(seekHours, seekMinutes, seekSeconds, durationMs)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TimeStepperColumn(
                                label = "Jam",
                                value = seekHours,
                                onDecrement = { seekHours = (seekHours - 1).coerceAtLeast(0) },
                                onIncrement = { seekHours = (seekHours + 1).coerceAtMost(maxHours) },
                                modifier = Modifier.weight(1f)
                            )
                            TimeStepperColumn(
                                label = "Menit",
                                value = seekMinutes,
                                onDecrement = { seekMinutes = if (seekMinutes <= 0) 59 else seekMinutes - 1 },
                                onIncrement = { seekMinutes = (seekMinutes + 1) % 60 },
                                modifier = Modifier.weight(1f)
                            )
                            TimeStepperColumn(
                                label = "Detik",
                                value = seekSeconds,
                                onDecrement = { seekSeconds = if (seekSeconds <= 0) 59 else seekSeconds - 1 },
                                onIncrement = { seekSeconds = (seekSeconds + 1) % 60 },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("-5m" to -300_000L, "+5m" to 300_000L, "+15m" to 900_000L).forEach { (label, delta) ->
                                OutlinedButton(
                                    onClick = {
                                        val base = PlayerTrackUtils.parseSeekTimeToMs(seekHours, seekMinutes, seekSeconds, durationMs)
                                        val updated = (base + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
                                        val sec = (updated / 1000L).toInt()
                                        seekHours = sec / 3600
                                        seekMinutes = (sec % 3600) / 60
                                        seekSeconds = sec % 60
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Text(label, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            onClick = { onSeekTo(previewMs) },
                            colors = ButtonDefaults.buttonColors(containerColor = IdlixRed),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                        ) {
                            Text(
                                text = "Lompat ke ${PlayerTrackUtils.formatSeekTime(previewMs)}",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    PlayerOptionsTab.INFO -> {
                        if (videoInfo == null) {
                            Text("Informasi video belum tersedia.", color = TextMuted, fontSize = 13.sp)
                        } else {
                            InfoRow("Resolusi", videoInfo.resolution)
                            InfoRow("Frame Rate", videoInfo.frameRate)
                            InfoRow("Bitrate", videoInfo.bitrate)
                            InfoRow("Video Codec", videoInfo.videoCodec)
                            InfoRow("Audio Codec", videoInfo.audioCodec)
                            InfoRow("Kecepatan", videoInfo.playbackSpeedLabel)
                            InfoRow("Durasi", PlayerTrackUtils.formatSeekTime(videoInfo.durationMs))
                            InfoRow("Tier Akun", videoInfo.viewerTier)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) IdlixRed.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (selected) IdlixRed else TextWhite,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = IdlixRed,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun TimeStepperColumn(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = TextMuted, fontSize = 11.sp, maxLines = 1, softWrap = false)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value.toString().padStart(2, '0'),
            color = TextWhite,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "-", tint = TextWhite, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onIncrement, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, contentDescription = "+", tint = TextWhite, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextMuted, fontSize = 13.sp, maxLines = 1, softWrap = false)
        Text(
            text = value,
            color = TextWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
