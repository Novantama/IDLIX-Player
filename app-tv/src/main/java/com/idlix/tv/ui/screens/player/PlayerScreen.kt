package com.idlix.tv.ui.screens.player

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.idlix.data.local.PlayerAppearanceStore
import com.idlix.data.model.PlaybackSpeed
import com.idlix.player.ui.AudioTrackOption
import com.idlix.player.ui.PlayerTrackUtils
import com.idlix.player.ui.PlayerVideoInfo
import com.idlix.player.ui.SubtitleOverlay
import com.idlix.player.ui.VideoQualityOption
import com.idlix.player.ui.rememberPlayerCues
import com.idlix.tv.R
import com.idlix.tv.ui.components.TvLoadingSpinner
import com.idlix.tv.ui.theme.NetflixBlack
import com.idlix.tv.ui.theme.NetflixLightGray
import com.idlix.tv.ui.theme.NetflixRed
import com.idlix.tv.ui.theme.NetflixWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.ArrayList

@OptIn(UnstableApi::class)
private class QueryPreservingDataSource(
    private val upstream: androidx.media3.datasource.DataSource,
    private val tokenQuery: String
) : androidx.media3.datasource.DataSource {

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        val uri = dataSpec.uri
        val uriStr = uri.toString()
        val hasTokenParam = try {
            uri.getQueryParameter("t") != null
        } catch (_: Exception) {
            false
        }
        val finalUri = if (tokenQuery.isNotBlank() && !hasTokenParam) {
            val delimiter = if (uriStr.contains("?")) "&" else "?"
            Uri.parse("$uriStr$delimiter$tokenQuery")
        } else {
            uri
        }
        val finalSpec = if (finalUri != uri) {
            dataSpec.buildUpon().setUri(finalUri).build()
        } else {
            dataSpec
        }
        return upstream.open(finalSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        upstream.close()
    }
}

@OptIn(UnstableApi::class)
private class QueryPreservingDataSourceFactory(
    private val upstreamFactory: androidx.media3.datasource.DataSource.Factory,
    private val tokenQuery: String
) : androidx.media3.datasource.DataSource.Factory {
    override fun createDataSource(): androidx.media3.datasource.DataSource {
        return QueryPreservingDataSource(upstreamFactory.createDataSource(), tokenQuery)
    }
}

@OptIn(UnstableApi::class, ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerScreen(
    contentType: String,
    contentId: String,
    title: String,
    posterUrl: String? = null,
    backdropUrl: String? = null,
    slug: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()
    val appearance by PlayerAppearanceStore.appearance.collectAsState()
    val scope = rememberCoroutineScope()

    var showControls by remember { mutableStateOf(true) }
    var currentPos by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var userInteractionCount by remember { mutableIntStateOf(0) }
    var wasPlayingBeforeBackground by remember { mutableStateOf(false) }
    var isEditingPositionOnVideo by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableStateOf(PlaybackSpeed.NORMAL) }
    var isSpeedPickerVisible by remember { mutableStateOf(false) }
    var isOptionsModalVisible by remember { mutableStateOf(false) }
    var availableQualities by remember { mutableStateOf<List<VideoQualityOption>>(emptyList()) }
    var isQualityAuto by remember { mutableStateOf(true) }
    var availableAudioTracks by remember { mutableStateOf<List<AudioTrackOption>>(emptyList()) }
    var isAudioAuto by remember { mutableStateOf(true) }
    var videoInfo by remember { mutableStateOf<PlayerVideoInfo?>(null) }

    fun refreshTrackOptions(player: ExoPlayer?) {
        if (player == null) return
        availableQualities = PlayerTrackUtils.extractVideoQualityOptions(player.currentTracks)
        isQualityAuto = PlayerTrackUtils.isVideoQualityAuto(player)
        availableAudioTracks = PlayerTrackUtils.extractAudioTrackOptions(player.currentTracks)
        isAudioAuto = PlayerTrackUtils.isAudioTrackAuto(player)
        videoInfo = PlayerTrackUtils.extractPlayerVideoInfo(
            player = player,
            speedLabel = playbackSpeed.shortLabel,
            viewerTier = uiState.resolvedStream?.viewerTier ?: "guest"
        )
    }

    val remainingMs = if (duration > 0L) (duration - currentPos).coerceAtLeast(0L) else Long.MAX_VALUE
    val isNearEnd = duration > 60_000L && remainingMs in 0L..90_000L
    val isNextPromptVisible = isNearEnd && uiState.nextEpisode != null && !uiState.isNextEpisodeDismissed

    val rootFocusRequester = remember { FocusRequester() }
    val playButtonFocusRequester = remember { FocusRequester() }

    var activePlayer: ExoPlayer? by remember { mutableStateOf(null) }

    val turnstileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val token = if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(com.idlix.player.ui.TurnstileVerificationActivity.EXTRA_TOKEN)
        } else {
            null
        }
        viewModel.submitVerificationToken(token)
    }

    val pendingChallenge = uiState.pendingVerificationChallenge
    LaunchedEffect(pendingChallenge) {
        if (pendingChallenge != null) {
            val intent = com.idlix.player.ui.TurnstileVerificationActivity.createIntent(
                context = context,
                siteKey = pendingChallenge.siteKey,
                action = pendingChallenge.action,
                originUrl = pendingChallenge.originUrl,
                title = context.getString(R.string.turnstile_title),
                desc = context.getString(R.string.turnstile_desc),
                cancelLabel = context.getString(R.string.cancel),
                retryLabel = context.getString(R.string.try_again),
                failedFormat = context.getString(R.string.turnstile_failed_format)
            )
            try {
                turnstileLauncher.launch(intent)
            } catch (_: Throwable) {
                viewModel.submitVerificationToken(null)
            }
        }
    }

    LaunchedEffect(contentType, contentId) {
        viewModel.loadStream(
            contentType = contentType,
            contentId = contentId,
            title = title,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            slug = slug,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber
        )
    }

    LaunchedEffect(Unit) {
        rootFocusRequester.requestFocus()
    }

    // Auto-hide controls after 6 seconds of inactivity, paused during modal, scrubbing, editor or next episode prompt
    LaunchedEffect(showControls, uiState.isSubtitlePickerVisible, isSpeedPickerVisible, isOptionsModalVisible, isScrubbing, userInteractionCount, isNextPromptVisible, isEditingPositionOnVideo) {
        if (uiState.isSubtitlePickerVisible || isSpeedPickerVisible || isOptionsModalVisible || isScrubbing || isNextPromptVisible || isEditingPositionOnVideo) {
            // Keep controls open or don't steal focus from prompt / modals
            return@LaunchedEffect
        }
        if (showControls) {
            delay(6000)
            showControls = false
        } else {
            try {
                if (!isNextPromptVisible && !uiState.isSubtitlePickerVisible && !isSpeedPickerVisible && !isOptionsModalVisible) {
                    rootFocusRequester.requestFocus()
                }
            } catch (e: Exception) {}
        }
    }

    LaunchedEffect(showControls, isSpeedPickerVisible, isOptionsModalVisible, uiState.isSubtitlePickerVisible, isEditingPositionOnVideo) {
        if (showControls && !isSpeedPickerVisible && !isOptionsModalVisible && !uiState.isSubtitlePickerVisible && !isEditingPositionOnVideo) {
            delay(50)
            try {
                playButtonFocusRequester.requestFocus()
            } catch (e: Exception) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(appearance.backgroundColor))
            .focusRequester(rootFocusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_BACK -> {
                            if (isEditingPositionOnVideo) {
                                isEditingPositionOnVideo = false
                                activePlayer?.play()
                                true
                            } else if (uiState.isManualSearchOpen) {
                                viewModel.closeManualSearch()
                                true
                            } else if (uiState.isAppearancePanelOpen) {
                                viewModel.closeAppearancePanel()
                                true
                            } else if (uiState.isSubtitlePickerVisible) {
                                viewModel.closeSubtitlePicker()
                                true
                            } else if (isSpeedPickerVisible) {
                                isSpeedPickerVisible = false
                                userInteractionCount++
                                true
                            } else if (isOptionsModalVisible) {
                                isOptionsModalVisible = false
                                userInteractionCount++
                                true
                            } else if (isNextPromptVisible) {
                                viewModel.dismissNextEpisode()
                                true
                            } else if (isScrubbing) {
                                isScrubbing = false
                                playButtonFocusRequester.requestFocus()
                                true
                            } else if (showControls) {
                                showControls = false
                                true
                            } else {
                                onBack()
                                true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            if (isNextPromptVisible) {
                                false
                            } else if (!showControls) {
                                showControls = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_PLAY,
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            activePlayer?.let { p ->
                                if (p.isPlaying) p.pause() else p.play()
                            }
                            showControls = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (isNextPromptVisible) {
                                false
                            } else if (!showControls) {
                                activePlayer?.let { p ->
                                    p.seekTo((p.currentPosition - 10000L).coerceAtLeast(0L))
                                }
                                showControls = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (isNextPromptVisible) {
                                false
                            } else if (!showControls) {
                                activePlayer?.let { p ->
                                    val target = p.currentPosition + 10_000L
                                    p.seekTo(if (p.duration > 0L) target.coerceAtMost(p.duration) else target)
                                }
                                showControls = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (isNextPromptVisible) {
                                false
                            } else if (!showControls) {
                                showControls = true
                                true
                            } else false
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        if (uiState.isLoading) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                TvLoadingSpinner()
                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.countdownSeconds > 0) {
                    Text(
                        text = stringResource(R.string.loading_secure_stream),
                        color = NetflixWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.starting_in_seconds, uiState.countdownSeconds),
                        color = NetflixLightGray,
                        fontSize = 13.sp
                    )
                } else {
                    Text(
                        text = stringResource(R.string.connecting_to_media),
                        color = NetflixLightGray,
                        fontSize = 14.sp
                    )
                }
            }
        } else if (uiState.error != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = uiState.error ?: stringResource(R.string.failed_to_play),
                    color = NetflixWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Button(
                        onClick = { viewModel.retryLoadStream() },
                        colors = ButtonDefaults.colors(
                            containerColor = NetflixRed,
                            contentColor = NetflixWhite
                        )
                    ) {
                        Text(text = stringResource(R.string.try_again))
                    }

                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.colors(
                            containerColor = NetflixLightGray.copy(alpha = 0.3f),
                            contentColor = NetflixWhite
                        )
                    ) {
                        Text(text = stringResource(R.string.back))
                    }
                }
            }
        } else if (uiState.resolvedStream != null) {
            val resolved = uiState.resolvedStream!!

            val tokenQuery = remember(resolved.hlsMasterUrl) {
                try {
                    Uri.parse(resolved.hlsMasterUrl).query.orEmpty()
                } catch (_: Exception) {
                    ""
                }
            }

            val httpDataSourceFactory = remember(tokenQuery) {
                val upstreamOrigin = com.idlix.data.api.ApiClient.getUpstreamOrigin()
                val baseHttp = DefaultHttpDataSource.Factory()
                    .setUserAgent("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36")
                    .setDefaultRequestProperties(
                        mapOf(
                            "Referer" to "$upstreamOrigin/",
                            "Origin" to upstreamOrigin
                        )
                    )
                QueryPreservingDataSourceFactory(baseHttp, tokenQuery)
            }

            fun buildMediaSource(
                masterUrl: String,
                sub: com.idlix.data.model.SubtitleTrack?
            ): androidx.media3.exoplayer.source.MediaSource {
                val mediaItem = MediaItem.Builder()
                    .setUri(masterUrl)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .build()

                val hlsSource = HlsMediaSource.Factory(httpDataSourceFactory)
                    .createMediaSource(mediaItem)
                if (sub == null) return hlsSource

                val mimeType = if (sub.path.endsWith(".srt", ignoreCase = true)) {
                    MimeTypes.APPLICATION_SUBRIP
                } else {
                    MimeTypes.TEXT_VTT
                }

                val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.path))
                    .setMimeType(mimeType)
                    .setLanguage(sub.lang)
                    .setLabel(sub.label)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
                    .build()

                val subUri = Uri.parse(sub.path)
                val masterHost = try { Uri.parse(masterUrl).host } catch (_: Exception) { null }
                val subDataSourceFactory = if (subUri.scheme == "file" || subUri.scheme == null) {
                    DefaultDataSource.Factory(context)
                } else if (subUri.host != null && masterHost != null && !subUri.host.equals(masterHost, ignoreCase = true)) {
                    DefaultHttpDataSource.Factory()
                        .setUserAgent("Mozilla/5.0 (Android TV; Idlix)")
                } else {
                    httpDataSourceFactory
                }

                val subtitleSource = SingleSampleMediaSource.Factory(subDataSourceFactory)
                    .createMediaSource(subtitleConfig, C.TIME_UNSET)

                return MergingMediaSource(hlsSource, subtitleSource)
            }

            val playbackContentId = remember(resolved.hlsMasterUrl) { uiState.activeContentId }

            val exoPlayer = remember(context, resolved.hlsMasterUrl) {
                val renderersFactory = object : DefaultRenderersFactory(context) {
                    override fun buildTextRenderers(
                        context: Context,
                        output: TextOutput,
                        outputLooper: Looper,
                        extensionRendererMode: Int,
                        out: ArrayList<Renderer>
                    ) {
                        val renderer = TextRenderer(output, outputLooper)
                        renderer.experimentalSetLegacyDecodingEnabled(true)
                        out.add(renderer)
                    }
                }

                val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        15000,
                        50000,
                        2500,
                        5000
                    )
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()

                ExoPlayer.Builder(context, renderersFactory)
                    .setLoadControl(loadControl)
                    .build().apply {
                    val prefLang = com.idlix.data.util.LocaleHelper.getPreferredLanguage()
                    val fallbackLang = if (prefLang == "id" || prefLang == "in") "en" else "id"
                    val activeSub = uiState.selectedSubtitle
                        ?: resolved.subtitles.firstOrNull {
                            if (prefLang == "id" || prefLang == "in") {
                                it.lang.equals("id", ignoreCase = true) || it.lang.equals("in", ignoreCase = true)
                            } else {
                                it.lang.equals(prefLang, ignoreCase = true)
                            }
                        }
                        ?: resolved.subtitles.firstOrNull { it.lang.equals(fallbackLang, ignoreCase = true) }
                        ?: resolved.subtitles.firstOrNull()

                    val finalMediaSource = buildMediaSource(resolved.hlsMasterUrl, activeSub)
                    setMediaSource(finalMediaSource)

                    val initLang = activeSub?.lang?.lowercase() ?: prefLang.lowercase()
                    val initLangs = if (initLang == "id" || initLang == "in" || initLang == "ind") {
                        arrayOf("id", "in", "ind", "indonesian")
                    } else {
                        arrayOf(initLang)
                    }
                    trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setPreferredTextLanguages(*initLangs)
                        .setSelectUndeterminedTextLanguage(true)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !uiState.isSubtitleEnabled)
                        .build()

                    prepare()
                    if (uiState.initialPositionMs > 0) {
                        seekTo(uiState.initialPositionMs)
                    }
                    val isForeground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    playWhenReady = isForeground
                    if (!isForeground) {
                        wasPlayingBeforeBackground = true
                    }
                }
            }

            fun applySubtitleTrack(track: com.idlix.data.model.SubtitleTrack?) {
                if (activePlayer !== exoPlayer) return
                try {
                    val currentPos = exoPlayer.currentPosition
                    val wasPlaying = exoPlayer.isPlaying
                    val newSource = buildMediaSource(resolved.hlsMasterUrl, track)
                    exoPlayer.setMediaSource(newSource, currentPos)
                    val selector = exoPlayer.trackSelectionParameters.buildUpon()
                    if (track != null) {
                        val lang = track.lang.lowercase()
                        val langs = if (lang == "id" || lang == "in" || lang == "ind") {
                            arrayOf("id", "in", "ind", "indonesian")
                        } else {
                            arrayOf(lang)
                        }
                        selector
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setPreferredTextLanguages(*langs)
                            .setSelectUndeterminedTextLanguage(true)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    } else {
                        selector
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    }
                    exoPlayer.trackSelectionParameters = selector.build()
                    exoPlayer.prepare()
                    if (wasPlaying) {
                        exoPlayer.play()
                    }
                } catch (_: Exception) {}
            }

            LaunchedEffect(exoPlayer) {
                activePlayer = exoPlayer
            }

            LaunchedEffect(exoPlayer, playbackSpeed) {
                try {
                    exoPlayer.setPlaybackSpeed(playbackSpeed.speed)
                } catch (_: Exception) {}
            }

            // Sync playback position & throttle save progress to avoid disk I/O lag
            LaunchedEffect(exoPlayer) {
                var lastSavedPos = 0L
                while (true) {
                    currentPos = exoPlayer.currentPosition
                    duration = exoPlayer.duration.coerceAtLeast(0L)
                    isPlaying = exoPlayer.isPlaying
                    if (Math.abs(currentPos - lastSavedPos) >= 5000L && duration > 0) {
                        viewModel.saveProgress(playbackContentId, currentPos, duration)
                        lastSavedPos = currentPos
                    }
                    delay(500)
                }
            }

            DisposableEffect(lifecycleOwner, exoPlayer) {
                val playerListener = object : Player.Listener {
                    override fun onTracksChanged(tracks: Tracks) {
                        refreshTrackOptions(exoPlayer)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        var cause: Throwable? = error
                        while (cause != null) {
                            if (cause is HttpDataSource.InvalidResponseCodeException &&
                                cause.responseCode in setOf(401, 403, 410)
                            ) {
                                viewModel.refreshExpiredStream(exoPlayer.currentPosition.coerceAtLeast(0L))
                                break
                            }
                            cause = cause.cause
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) {
                            try {
                                val finalDur = exoPlayer.duration
                                if (finalDur > 0L) {
                                    viewModel.saveProgress(playbackContentId, finalDur, finalDur, forceFlush = true)
                                }
                            } catch (_: Exception) {}
                            val latestState = viewModel.uiState.value
                            if (latestState.nextEpisode != null && !latestState.isNextEpisodeDismissed) {
                                viewModel.playNextEpisode()
                            }
                        }
                    }
                }
                exoPlayer.addListener(playerListener)

                val lifecycleObserver = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE -> {
                            val shouldResume = exoPlayer.playWhenReady && exoPlayer.playbackState != Player.STATE_ENDED
                            wasPlayingBeforeBackground = shouldResume
                            if (shouldResume) {
                                exoPlayer.pause()
                            }
                            try {
                                val currentPosition = exoPlayer.currentPosition
                                val totalDuration = exoPlayer.duration
                                if (totalDuration > 0) {
                                    viewModel.saveProgress(playbackContentId, currentPosition, totalDuration, forceFlush = true)
                                }
                            } catch (_: Exception) {}
                        }
                        Lifecycle.Event.ON_STOP -> {
                            if (exoPlayer.playWhenReady) {
                                wasPlayingBeforeBackground = true
                                exoPlayer.pause()
                            }
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            if (wasPlayingBeforeBackground) {
                                exoPlayer.play()
                                wasPlayingBeforeBackground = false
                            }
                        }
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                    try {
                        exoPlayer.removeListener(playerListener)
                        val finalPos = exoPlayer.currentPosition
                        val finalDur = exoPlayer.duration
                        if (finalDur > 0) {
                            viewModel.saveProgress(playbackContentId, finalPos, finalDur, forceFlush = true)
                        }
                    } catch (_: Exception) {}
                    activePlayer = null
                    exoPlayer.release()
                }
            }

            val cues by rememberPlayerCues(exoPlayer)

            // Video Surface with user-configured player background color
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        setBackgroundColor(appearance.backgroundColor)
                        setShutterBackgroundColor(appearance.backgroundColor)
                        subtitleView?.visibility = android.view.View.GONE
                    }
                },
                update = { view ->
                    if (view.player != exoPlayer) {
                        view.player = exoPlayer
                    }
                    view.setBackgroundColor(appearance.backgroundColor)
                    view.setShutterBackgroundColor(appearance.backgroundColor)
                },
                modifier = Modifier.fillMaxSize()
            )

            // Custom Subtitle Overlay with user appearance & position
            if (uiState.isSubtitleEnabled && !isEditingPositionOnVideo) {
                SubtitleOverlay(
                    cues = cues,
                    appearance = appearance,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // D-Pad Player Controls
            TvPlayerControls(
                title = resolved.title,
                isVisible = showControls && !uiState.isSubtitlePickerVisible && !isSpeedPickerVisible && !isOptionsModalVisible && !isEditingPositionOnVideo,
                isPlaying = isPlaying,
                currentPosMs = currentPos,
                durationMs = duration,
                isSubtitleEnabled = uiState.isSubtitleEnabled,
                selectedSubtitleLabel = uiState.selectedSubtitle?.label,
                playbackSpeed = playbackSpeed,
                playButtonModifier = Modifier.focusRequester(playButtonFocusRequester),
                onPlayPauseClick = {
                    if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                    } else {
                        exoPlayer.play()
                    }
                    showControls = true
                    userInteractionCount++
                },
                onSeekBackward = {
                    exoPlayer.seekTo((exoPlayer.currentPosition - 10000L).coerceAtLeast(0L))
                    showControls = true
                    userInteractionCount++
                },
                onSeekForward = {
                    val target = exoPlayer.currentPosition + 10_000L
                    exoPlayer.seekTo(if (exoPlayer.duration > 0L) target.coerceAtMost(exoPlayer.duration) else target)
                    showControls = true
                    userInteractionCount++
                },
                onSeekTo = { targetMs ->
                    exoPlayer.seekTo(targetMs)
                    showControls = true
                    userInteractionCount++
                },
                onScrubbingChanged = { scrubbing ->
                    isScrubbing = scrubbing
                },
                onUserInteraction = {
                    userInteractionCount++
                },
                onToggleSubtitle = {
                    val willBeEnabled = !uiState.isSubtitleEnabled
                    viewModel.toggleSubtitle()
                    val trackSelector = exoPlayer.trackSelectionParameters.buildUpon()
                    if (willBeEnabled) {
                        val prefLang = com.idlix.data.util.LocaleHelper.getPreferredLanguage()
                        trackSelector
                            .setPreferredTextLanguage(uiState.selectedSubtitle?.lang ?: prefLang)
                            .setSelectUndeterminedTextLanguage(true)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    } else {
                        trackSelector.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    }
                    exoPlayer.trackSelectionParameters = trackSelector.build()
                    showControls = true
                    userInteractionCount++
                },
                onOpenSubtitlePicker = {
                    viewModel.openSubtitlePicker()
                    userInteractionCount++
                },
                onOpenSpeedPicker = {
                    isSpeedPickerVisible = true
                    userInteractionCount++
                },
                onOpenPlayerOptions = {
                    refreshTrackOptions(exoPlayer)
                    isOptionsModalVisible = true
                    userInteractionCount++
                }
            )

            // Subtitle Picker Modal (IDLIX & SubDL.com third party)
            TvSubtitlePickerModal(
                isVisible = uiState.isSubtitlePickerVisible,
                availableSubtitles = resolved.subtitles,
                selectedSubtitle = uiState.selectedSubtitle,
                isSubtitleEnabled = uiState.isSubtitleEnabled,
                subdlSubtitles = uiState.subdlSubtitles,
                isSearchingSubdl = uiState.isSearchingSubdl,
                subdlCandidates = uiState.subdlCandidates,
                subdlError = uiState.subdlError,
                subdlActiveQuery = uiState.subdlActiveQuery,
                isManualSearchOpen = uiState.isManualSearchOpen,
                manualTitle = uiState.manualTitle,
                manualYear = uiState.manualYear,
                manualSeason = uiState.manualSeason,
                manualEpisode = uiState.manualEpisode,
                isUsingSessionOverride = uiState.isUsingSessionOverride,
                isAppearancePanelOpen = uiState.isAppearancePanelOpen,
                isSeries = contentType.equals("episode", ignoreCase = true) ||
                    contentType.equals("tv_series", ignoreCase = true) ||
                    contentType.equals("tv", ignoreCase = true) ||
                    contentType.equals("series", ignoreCase = true),
                onSelectTrack = { track ->
                    viewModel.selectSubtitleTrack(track)
                    applySubtitleTrack(track)
                },
                onSelectSubdl = { subdl ->
                    viewModel.selectSubdlSubtitle(subdl) { newTrack ->
                        applySubtitleTrack(newTrack)
                    }
                },
                onSearchSubdlClick = {
                    viewModel.searchSubdlSubtitles()
                },
                onOpenManualSearch = {
                    viewModel.openManualSearch()
                },
                onCloseManualSearch = {
                    viewModel.closeManualSearch()
                },
                onManualTitleChange = {
                    viewModel.updateManualTitle(it)
                },
                onManualYearChange = {
                    viewModel.updateManualYear(it)
                },
                onManualSeasonChange = {
                    viewModel.updateManualSeason(it)
                },
                onManualEpisodeChange = {
                    viewModel.updateManualEpisode(it)
                },
                onSubmitManualSearch = {
                    viewModel.submitManualSearch()
                },
                onSelectCandidate = { candidate ->
                    viewModel.selectSubdlCandidate(candidate)
                },
                onRestoreOriginalTitle = {
                    viewModel.restoreOriginalTitle()
                },
                onOpenAppearancePanel = {
                    viewModel.openAppearancePanel()
                },
                onCloseAppearancePanel = {
                    viewModel.closeAppearancePanel()
                },
                onOpenPositionEditor = {
                    viewModel.closeSubtitlePicker()
                    exoPlayer.pause()
                    isEditingPositionOnVideo = true
                },
                onDismiss = {
                    viewModel.closeSubtitlePicker()
                }
            )

            // Playback Speed Picker Modal
            TvPlaybackSpeedModal(
                isVisible = isSpeedPickerVisible,
                currentSpeed = playbackSpeed,
                onSelectSpeed = { speed ->
                    playbackSpeed = speed
                    isSpeedPickerVisible = false
                    userInteractionCount++
                },
                onDismiss = {
                    isSpeedPickerVisible = false
                    userInteractionCount++
                }
            )

            // Player Options Modal (Quality, Audio, Seek to Time, Info)
            TvPlayerOptionsModal(
                isVisible = isOptionsModalVisible,
                qualityOptions = availableQualities,
                isQualityAuto = isQualityAuto,
                audioOptions = availableAudioTracks,
                isAudioAuto = isAudioAuto,
                videoInfo = videoInfo,
                currentPositionMs = currentPos,
                durationMs = duration,
                onSelectQuality = { option ->
                    PlayerTrackUtils.selectVideoQuality(exoPlayer, option)
                    refreshTrackOptions(exoPlayer)
                    isOptionsModalVisible = false
                    userInteractionCount++
                },
                onSelectAudio = { option ->
                    PlayerTrackUtils.selectAudioTrack(exoPlayer, option)
                    refreshTrackOptions(exoPlayer)
                    isOptionsModalVisible = false
                    userInteractionCount++
                },
                onSeekTo = { targetMs ->
                    exoPlayer.seekTo(targetMs)
                    isOptionsModalVisible = false
                    userInteractionCount++
                },
                onDismiss = {
                    isOptionsModalVisible = false
                    userInteractionCount++
                }
            )

            // Direct in-player subtitle position editor overlay
            if (isEditingPositionOnVideo) {
                SubtitlePositionEditorContent(
                    cues = cues,
                    onSaved = {
                        isEditingPositionOnVideo = false
                        exoPlayer.play()
                    },
                    onDismiss = {
                        isEditingPositionOnVideo = false
                        exoPlayer.play()
                    }
                )
            }

            // Next Episode Prompt for TV Series (When <= 90s remaining)
            if (uiState.nextEpisode != null) {
                val remainingSec = (remainingMs / 1000).toInt().coerceAtLeast(0)
                TvNextEpisodePrompt(
                    nextEpisode = uiState.nextEpisode!!,
                    remainingSeconds = remainingSec,
                    isVisible = isNextPromptVisible && !uiState.isSubtitlePickerVisible && !isSpeedPickerVisible && !isOptionsModalVisible && !isEditingPositionOnVideo,
                    onPlayNext = {
                        viewModel.playNextEpisode()
                    },
                    onDismiss = {
                        viewModel.dismissNextEpisode()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 36.dp,
                            bottom = if (showControls) 115.dp else 40.dp
                        )
                )
            }
        }
    }
}
