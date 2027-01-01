package com.idlix.tv.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.idlix.player.ui.AudioTrackOption
import com.idlix.player.ui.PlayerTrackUtils
import com.idlix.player.ui.PlayerVideoInfo
import com.idlix.player.ui.VideoQualityOption
import com.idlix.tv.ui.theme.NetflixDarkCard
import com.idlix.tv.ui.theme.NetflixLightGray
import com.idlix.tv.ui.theme.NetflixRed
import com.idlix.tv.ui.theme.NetflixWhite

enum class TvPlayerOptionsTab(val label: String) {
    QUALITY("Kualitas"),
    AUDIO("Audio"),
    SEEK("Lompat"),
    INFO("Info")
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvPlayerOptionsModal(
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
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isVisible) return

    val initialTabFocus = remember { FocusRequester() }
    var activeTab by remember { mutableStateOf(TvPlayerOptionsTab.QUALITY) }
    var seekHours by remember { mutableIntStateOf(0) }
    var seekMinutes by remember { mutableIntStateOf(0) }
    var seekSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            val totalSec = (currentPositionMs.coerceAtLeast(0L) / 1000L).toInt()
            seekHours = totalSec / 3600
            seekMinutes = (totalSec % 3600) / 60
            seekSeconds = totalSec % 60
            try {
                initialTabFocus.requestFocus()
            } catch (_: Exception) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.CenterEnd
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(420.dp)
                .background(Color(0xF2181818))
                .clickable(enabled = false) {}
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = NetflixRed,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Opsi Pemutar",
                    color = NetflixWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Tab buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TvPlayerOptionsTab.entries.forEachIndexed { idx, tab ->
                    val isSelected = activeTab == tab
                    Button(
                        onClick = { activeTab = tab },
                        colors = ButtonDefaults.colors(
                            containerColor = if (isSelected) NetflixRed else NetflixDarkCard,
                            contentColor = NetflixWhite,
                            focusedContainerColor = if (isSelected) Color(0xFFB81D24) else NetflixWhite,
                            focusedContentColor = if (isSelected) NetflixWhite else Color.Black
                        ),
                        shape = ButtonDefaults.shape(shape = RoundedCornerShape(8.dp)),
                        border = ButtonDefaults.border(
                            focusedBorder = Border(BorderStroke(2.dp, NetflixWhite))
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .then(if (idx == 0) Modifier.focusRequester(initialTabFocus) else Modifier)
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    TvPlayerOptionsTab.QUALITY -> {
                        TvOptionCard(
                            label = "Auto (Rekomendasi)",
                            isSelected = isQualityAuto,
                            onClick = { onSelectQuality(null) }
                        )
                        if (qualityOptions.isEmpty()) {
                            Text(
                                text = "Pilihan resolusi sedang dimuat atau hanya tersedia satu kualitas.",
                                color = NetflixLightGray,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        } else {
                            qualityOptions.forEach { opt ->
                                TvOptionCard(
                                    label = opt.label,
                                    isSelected = !isQualityAuto && opt.isSelected,
                                    onClick = { onSelectQuality(opt) }
                                )
                            }
                        }
                    }

                    TvPlayerOptionsTab.AUDIO -> {
                        TvOptionCard(
                            label = "Auto (Default)",
                            isSelected = isAudioAuto,
                            onClick = { onSelectAudio(null) }
                        )
                        if (audioOptions.size <= 1) {
                            Text(
                                text = if (audioOptions.isEmpty()) {
                                    "Tidak ada informasi trek audio tambahan."
                                } else {
                                    "Hanya tersedia 1 trek audio (${audioOptions.first().label})."
                                },
                                color = NetflixLightGray,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        } else {
                            audioOptions.forEach { opt ->
                                TvOptionCard(
                                    label = opt.label,
                                    isSelected = !isAudioAuto && opt.isSelected,
                                    onClick = { onSelectAudio(opt) }
                                )
                            }
                        }
                    }

                    TvPlayerOptionsTab.SEEK -> {
                        val maxHours = ((durationMs / 1000L) / 3600L).toInt().coerceAtLeast(5)
                        val previewMs = PlayerTrackUtils.parseSeekTimeToMs(seekHours, seekMinutes, seekSeconds, durationMs)

                        TvTimeStepperRow("Jam", seekHours,
                            onDec = { seekHours = (seekHours - 1).coerceAtLeast(0) },
                            onInc = { seekHours = (seekHours + 1).coerceAtMost(maxHours) }
                        )
                        TvTimeStepperRow("Menit", seekMinutes,
                            onDec = { seekMinutes = if (seekMinutes <= 0) 59 else seekMinutes - 1 },
                            onInc = { seekMinutes = (seekMinutes + 1) % 60 }
                        )
                        TvTimeStepperRow("Detik", seekSeconds,
                            onDec = { seekSeconds = if (seekSeconds <= 0) 59 else seekSeconds - 1 },
                            onInc = { seekSeconds = (seekSeconds + 1) % 60 }
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Button(
                            onClick = { onSeekTo(previewMs) },
                            colors = ButtonDefaults.colors(
                                containerColor = NetflixRed,
                                focusedContainerColor = Color(0xFFB81D24),
                                contentColor = NetflixWhite,
                                focusedContentColor = NetflixWhite
                            ),
                            shape = ButtonDefaults.shape(shape = RoundedCornerShape(8.dp)),
                            border = ButtonDefaults.border(
                                focusedBorder = Border(BorderStroke(2.dp, NetflixWhite))
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Text(
                                text = "Lompat ke ${PlayerTrackUtils.formatSeekTime(previewMs)}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    TvPlayerOptionsTab.INFO -> {
                        if (videoInfo == null) {
                            Text("Informasi video belum tersedia.", color = NetflixLightGray, fontSize = 13.sp)
                        } else {
                            TvInfoRow("Resolusi", videoInfo.resolution)
                            TvInfoRow("Frame Rate", videoInfo.frameRate)
                            TvInfoRow("Bitrate", videoInfo.bitrate)
                            TvInfoRow("Video Codec", videoInfo.videoCodec)
                            TvInfoRow("Audio Codec", videoInfo.audioCodec)
                            TvInfoRow("Kecepatan", videoInfo.playbackSpeedLabel)
                            TvInfoRow("Durasi", PlayerTrackUtils.formatSeekTime(videoInfo.durationMs))
                            TvInfoRow("Tier Akun", videoInfo.viewerTier)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvOptionCard(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = CardDefaults.shape(shape = RoundedCornerShape(8.dp)),
        colors = CardDefaults.colors(
            containerColor = if (isSelected) NetflixRed.copy(alpha = 0.25f) else NetflixDarkCard,
            focusedContainerColor = NetflixRed
        ),
        scale = CardDefaults.scale(focusedScale = 1.03f),
        border = CardDefaults.border(
            border = if (isSelected) Border(BorderStroke(1.dp, NetflixRed)) else Border.None,
            focusedBorder = Border(BorderStroke(2.dp, NetflixWhite))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = NetflixWhite,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(NetflixWhite.copy(alpha = 0.18f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = NetflixWhite, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvTimeStepperRow(
    label: String,
    value: Int,
    onDec: () -> Unit,
    onInc: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NetflixDarkCard, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = NetflixLightGray, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onDec,
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.colors(containerColor = Color(0xFF2B2B2B), focusedContainerColor = NetflixRed, contentColor = NetflixWhite),
                shape = ButtonDefaults.shape(shape = CircleShape),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "-", modifier = Modifier.size(18.dp))
            }
            Text(
                text = value.toString().padStart(2, '0'),
                color = NetflixWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = onInc,
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.colors(containerColor = Color(0xFF2B2B2B), focusedContainerColor = NetflixRed, contentColor = NetflixWhite),
                shape = ButtonDefaults.shape(shape = CircleShape),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "+", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun TvInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NetflixDarkCard, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = NetflixLightGray, fontSize = 13.sp)
        Text(value, color = NetflixWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
