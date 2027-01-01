package com.idlix.mobile.ui.screens.offline

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.idlix.data.local.WatchHistoryStore
import com.idlix.data.model.SubtitleTrack
import com.idlix.mobile.download.OfflineDownloadStore
import com.idlix.mobile.ui.screens.detail.components.MobilePlayerView

/**
 * Fullscreen player for a completed offline download. Uses only local files, so it works
 * without any network or backend connection.
 */
@Composable
fun OfflinePlayerScreen(
    contentId: String,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val item = remember(contentId) {
        OfflineDownloadStore.getInstance(context).getById(contentId)?.takeIf { it.isPlayableOffline }
    }
    val historyStore = remember { WatchHistoryStore.getInstance(context.applicationContext) }
    val initialPos = remember(contentId) { historyStore.getSavedPosition(contentId) }
    val subtitles = item?.localSubtitles.orEmpty()
    var selectedSubtitle by remember {
        mutableStateOf<SubtitleTrack?>(
            subtitles.firstOrNull { it.lang.equals("id", true) || it.lang.equals("in", true) }
                ?: subtitles.firstOrNull()
        )
    }

    DisposableEffect(Unit) {
        activity?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val lp = act.window.attributes
                if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    act.window.attributes = lp
                }
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler { onBackClick() }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        MobilePlayerView(
            title = item?.seriesTitle ?: item?.title.orEmpty(),
            subtitle = item?.episodeTitle,
            resolvedStream = item?.toResolvedPlayback(),
            isStreamLoading = false,
            countdownSeconds = 0,
            streamError = if (item == null) "File unduhan tidak ditemukan" else null,
            selectedSubtitle = selectedSubtitle,
            isSubtitleEnabled = selectedSubtitle != null,
            initialPositionMs = initialPos,
            isFullscreen = true,
            nextEpisode = null,
            isNextEpisodeDismissed = true,
            onToggleFullscreen = onBackClick,
            onOpenSubtitlePicker = {
                // Cycle through local subtitles, then off.
                if (subtitles.isNotEmpty()) {
                    val idx = subtitles.indexOf(selectedSubtitle)
                    selectedSubtitle = subtitles.getOrNull(idx + 1)
                }
            },
            onBackClick = onBackClick,
            onPlayNextEpisode = {},
            onDismissNextEpisode = {},
            onRetryPlayback = {},
            onSaveProgress = { pos, dur, _ ->
                if (dur > 0) historyStore.updateProgress(contentId, pos, dur)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
