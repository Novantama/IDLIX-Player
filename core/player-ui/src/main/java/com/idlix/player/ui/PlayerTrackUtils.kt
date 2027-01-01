package com.idlix.player.ui

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import java.util.Locale

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val bitrate: Int,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class AudioTrackOption(
    val id: String,
    val label: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class PlayerVideoInfo(
    val resolution: String,
    val frameRate: String,
    val videoCodec: String,
    val audioCodec: String,
    val bitrate: String,
    val durationMs: Long,
    val playbackSpeedLabel: String,
    val viewerTier: String
)

object PlayerTrackUtils {

    fun extractVideoQualityOptions(tracks: Tracks): List<VideoQualityOption> {
        val byHeight = LinkedHashMap<Int, VideoQualityOption>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue
                val format = group.getTrackFormat(trackIndex)
                val height = format.height
                if (height <= 0) continue
                val bitrate = format.bitrate.coerceAtLeast(0)
                val selected = group.isTrackSelected(trackIndex)
                val label = buildQualityLabel(height)
                val candidate = VideoQualityOption(
                    id = "${groupIndex}_$trackIndex",
                    label = label,
                    height = height,
                    bitrate = bitrate,
                    groupIndex = groupIndex,
                    trackIndex = trackIndex,
                    isSelected = selected
                )
                val existing = byHeight[height]
                if (existing == null ||
                    (candidate.isSelected && !existing.isSelected) ||
                    (candidate.isSelected == existing.isSelected && candidate.bitrate > existing.bitrate)
                ) {
                    byHeight[height] = candidate
                }
            }
        }
        return byHeight.values.sortedByDescending { it.height }
    }

    private fun buildQualityLabel(height: Int): String = when {
        height >= 2160 -> "${height}p (4K)"
        height >= 1440 -> "${height}p (2K)"
        height >= 1080 -> "${height}p (FHD)"
        height >= 720 -> "${height}p (HD)"
        else -> "${height}p"
    }

    fun isVideoQualityAuto(player: Player): Boolean {
        return player.trackSelectionParameters.overrides.values.none { it.type == C.TRACK_TYPE_VIDEO }
    }

    fun selectVideoQuality(player: Player, option: VideoQualityOption?) {
        val builder = player.trackSelectionParameters.buildUpon()
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (option != null) {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex)
            if (group != null && group.type == C.TRACK_TYPE_VIDEO && option.trackIndex in 0 until group.length) {
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
        }
        player.trackSelectionParameters = builder.build()
    }

    fun extractAudioTrackOptions(tracks: Tracks): List<AudioTrackOption> {
        val result = mutableListOf<AudioTrackOption>()
        var counter = 1
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue
                val format = group.getTrackFormat(trackIndex)
                val label = buildAudioLabel(format, counter++)
                result.add(
                    AudioTrackOption(
                        id = "${groupIndex}_$trackIndex",
                        label = label,
                        language = format.language,
                        groupIndex = groupIndex,
                        trackIndex = trackIndex,
                        isSelected = group.isTrackSelected(trackIndex)
                    )
                )
            }
        }
        return result
    }

    private fun buildAudioLabel(format: Format, fallbackIndex: Int): String {
        val rawLabel = format.label?.trim().orEmpty()
        val langName = format.language?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }?.let { code ->
            try {
                Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault())
                    .replaceFirstChar { it.uppercase() }
                    .takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                code.uppercase()
            }
        }
        val base = when {
            rawLabel.isNotBlank() -> rawLabel
            langName != null -> langName
            else -> "Track $fallbackIndex"
        }
        val ch = format.channelCount
        return if (ch > 0) "$base (${ch}ch)" else base
    }

    fun isAudioTrackAuto(player: Player): Boolean {
        return player.trackSelectionParameters.overrides.values.none { it.type == C.TRACK_TYPE_AUDIO }
    }

    fun selectAudioTrack(player: Player, option: AudioTrackOption?) {
        val builder = player.trackSelectionParameters.buildUpon()
        builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        if (option != null) {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex)
            if (group != null && group.type == C.TRACK_TYPE_AUDIO && option.trackIndex in 0 until group.length) {
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
        }
        player.trackSelectionParameters = builder.build()
    }

    fun extractPlayerVideoInfo(
        player: Player,
        speedLabel: String,
        viewerTier: String
    ): PlayerVideoInfo {
        var selectedVideo: Format? = null
        var selectedAudio: Format? = null

        for (group in player.currentTracks.groups) {
            if (group.type == C.TRACK_TYPE_VIDEO && selectedVideo == null) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        selectedVideo = group.getTrackFormat(i)
                        break
                    }
                }
            } else if (group.type == C.TRACK_TYPE_AUDIO && selectedAudio == null) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        selectedAudio = group.getTrackFormat(i)
                        break
                    }
                }
            }
        }

        val width = selectedVideo?.width ?: -1
        val height = selectedVideo?.height ?: -1
        val resolution = if (width > 0 && height > 0) "${width}x${height}" else "-"

        val fps = selectedVideo?.frameRate ?: -1f
        val frameRate = if (fps > 0f) String.format(Locale.US, "%.2f fps", fps) else "-"

        val videoBitrate = selectedVideo?.bitrate ?: -1
        val audioBitrate = selectedAudio?.bitrate ?: -1
        val totalBitrate = (if (videoBitrate > 0) videoBitrate else 0) + (if (audioBitrate > 0) audioBitrate else 0)
        val bitrate = when {
            totalBitrate >= 1_000_000 -> String.format(Locale.US, "%.2f Mbps", totalBitrate / 1_000_000.0)
            totalBitrate > 0 -> "${totalBitrate / 1000} kbps"
            else -> "-"
        }

        val videoCodec = selectedVideo?.codecs?.takeIf { it.isNotBlank() }
            ?: selectedVideo?.sampleMimeType?.substringAfter('/')?.uppercase()
            ?: "-"
        val audioCodec = selectedAudio?.codecs?.takeIf { it.isNotBlank() }
            ?: selectedAudio?.sampleMimeType?.substringAfter('/')?.uppercase()
            ?: "-"

        return PlayerVideoInfo(
            resolution = resolution,
            frameRate = frameRate,
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            bitrate = bitrate,
            durationMs = player.duration.coerceAtLeast(0L),
            playbackSpeedLabel = speedLabel,
            viewerTier = viewerTier.ifBlank { "guest" }
        )
    }

    fun parseSeekTimeToMs(hours: Int, minutes: Int, seconds: Int, durationMs: Long): Long {
        val safeHours = hours.coerceAtLeast(0).toLong()
        val safeMinutes = minutes.coerceAtLeast(0).toLong()
        val safeSeconds = seconds.coerceAtLeast(0).toLong()
        val totalMs = ((safeHours * 3600L) + (safeMinutes * 60L) + safeSeconds) * 1000L
        return if (durationMs > 0L) {
            totalMs.coerceIn(0L, durationMs)
        } else {
            totalMs.coerceAtLeast(0L)
        }
    }

    fun formatSeekTime(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
