package com.makd.afinity.ui.player

import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.view.Gravity
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.makd.afinity.data.models.livetv.LiveTvPlaybackInfo
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.player.PlayerEvent
import com.makd.afinity.ui.components.rememberCastChooserLauncher
import com.makd.afinity.ui.player.cast.CastRemoteControllerScreen
import com.makd.afinity.ui.player.components.BufferingIndicator
import com.makd.afinity.ui.player.components.DoubleTapSeekOverlay
import com.makd.afinity.ui.player.components.ErrorIndicator
import com.makd.afinity.ui.player.components.ExoSubtitleRaise
import com.makd.afinity.ui.player.components.GestureHandler
import com.makd.afinity.ui.player.components.PlaybackStatsOverlay
import com.makd.afinity.ui.player.components.PlayerControls
import com.makd.afinity.ui.player.components.PlayerControlsClearance
import com.makd.afinity.ui.player.components.PlayerIndicators
import com.makd.afinity.ui.player.components.PlayerPanelVisibility
import com.makd.afinity.ui.player.components.SeekBarAnchor
import com.makd.afinity.ui.player.components.TrickplayPreview
import com.makd.afinity.ui.player.components.VersionPickerSheet
import com.makd.afinity.ui.player.components.panelBackdrop
import com.makd.afinity.ui.player.components.playerOverlayInsets
import com.makd.afinity.ui.player.components.rememberDoubleTapSeekFeedbackState
import com.makd.afinity.ui.player.utils.KeepScreenOn
import com.makd.afinity.ui.player.utils.PlayerSystemBarsController
import com.makd.afinity.ui.player.utils.ScreenBrightnessController
import com.makd.afinity.ui.tv.player.TvPlaybackStats
import com.makd.afinity.ui.tv.player.TvPlayerControls
import com.makd.afinity.ui.tv.player.TvPlayerControlsClearance
import com.makd.afinity.ui.utils.LocalIsTelevision
import java.util.UUID
import timber.log.Timber

@UnstableApi
@Composable
fun PlayerScreen(
    item: AfinityItem,
    mediaSourceId: String,
    onBackPressed: () -> Unit,
    modifier: Modifier = Modifier,
    audioStreamIndex: Int? = null,
    subtitleStreamIndex: Int? = null,
    startPositionMs: Long = 0L,
    seasonId: UUID? = null,
    shuffle: Boolean = false,
    playlistId: UUID? = null,
    collectionId: UUID? = null,
    isLiveChannel: Boolean = false,
    liveStreamUrl: String? = null,
    livePlaybackInfo: LiveTvPlaybackInfo? = null,
    attachToCast: Boolean = false,
    explicitStart: Boolean = false,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playlistState by
        viewModel.playlistState.collectAsStateWithLifecycle(initialValue = PlaylistState())
    val playbackProgress = viewModel.playbackProgress.collectAsStateWithLifecycle()
    var seekOriginTime by remember { mutableLongStateOf(0L) }
    var dragStartVolume by remember { mutableIntStateOf(-1) }
    val doubleTapSeekFeedback = rememberDoubleTapSeekFeedbackState()
    var dragStartBrightness by remember { mutableFloatStateOf(-1f) }
    var showVersionPicker by remember { mutableStateOf(false) }
    var isControlsPanelOpen by remember { mutableStateOf(false) }
    val seekBarAnchor = remember { SeekBarAnchor() }
    val isVersionPickerOpen = showVersionPicker && uiState.availableSources.size > 1
    val isExternalOverlayOpen =
        uiState.showPlaybackStats || uiState.showError || isVersionPickerOpen
    val isOverlayPanelOpen = isControlsPanelOpen || isExternalOverlayOpen
    var wasOverlayPanelOpen by remember { mutableStateOf(false) }
    LaunchedEffect(isOverlayPanelOpen) {
        if (wasOverlayPanelOpen && !isOverlayPanelOpen && uiState.showControls) {
            viewModel.keepControlsVisible()
        }
        wasOverlayPanelOpen = isOverlayPanelOpen
    }
    DisposableEffect(isOverlayPanelOpen) {
        viewModel.isOverlayPanelOpen = isOverlayPanelOpen
        onDispose { viewModel.isOverlayPanelOpen = false }
    }

    LaunchedEffect(Unit) { viewModel.closePlayerEvent.collect { onBackPressed() } }

    LaunchedEffect(item.id, mediaSourceId, isLiveChannel, liveStreamUrl, uiState.isPlayerReady) {
        if (!uiState.isPlayerReady) return@LaunchedEffect

        if (isLiveChannel && liveStreamUrl != null && livePlaybackInfo != null) {
            Timber.d("Loading live channel: ${item.name}")
            viewModel.handlePlayerEvent(
                PlayerEvent.LoadLiveChannel(
                    channelId = item.id,
                    channelName = item.name,
                    streamUrl = liveStreamUrl,
                    playbackInfo = livePlaybackInfo,
                ),
            )
        } else {
            Timber.d("Initializing playlist and playing media: ${item.name}")
            viewModel.initializePlaylistAndPlay(
                item = item,
                mediaSourceId = mediaSourceId,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                startPositionMs = startPositionMs,
                seasonId = seasonId,
                shuffle = shuffle,
                playlistId = playlistId,
                collectionId = collectionId,
                attachToCast = attachToCast,
                explicitStart = explicitStart,
            )
        }
    }

    var hasNavigatedBack by remember { mutableStateOf(false) }

    val exitPlayer: () -> Unit = {
        if (!hasNavigatedBack) {
            hasNavigatedBack = true
            viewModel.stopPlayback()
            onBackPressed()
        }
    }

    val isTelevision = LocalIsTelevision.current
    val inputModeManager = LocalInputModeManager.current

    BackHandler {
        if (
            uiState.showControls &&
                !isOverlayPanelOpen &&
                (isTelevision || inputModeManager.inputMode == InputMode.Keyboard)
        ) {
            viewModel.hideControls()
        } else {
            exitPlayer()
        }
    }
    BackHandler(
        enabled =
            (showVersionPicker && uiState.availableSources.size > 1) || uiState.showPlaybackStats,
    ) {
        if (showVersionPicker) {
            showVersionPicker = false
        } else {
            viewModel.handlePlayerEvent(PlayerEvent.TogglePlaybackStats)
        }
    }
    val castState by viewModel.castManager.castState.collectAsStateWithLifecycle()

    val launchCastChooser = rememberCastChooserLauncher(viewModel.castManager)
    LaunchedEffect(uiState.showCastChooser) {
        if (uiState.showCastChooser) {
            launchCastChooser?.invoke()
            viewModel.dismissCastChooser()
        }
    }

    val subtitleClearance = controlBarClearance(uiState)

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (!uiState.isPlayerReady) {
            BufferingIndicator(modifier = Modifier.align(Alignment.Center))
        } else if (castState.isConnected && castState.currentItem != null) {
            CastRemoteControllerScreen(
                castState = castState,
                castManager = viewModel.castManager,
                onMinimize = exitPlayer,
                onStopPlayback = {
                    if (!hasNavigatedBack) {
                        hasNavigatedBack = true
                        viewModel.stopCastPlayback()
                        onBackPressed()
                    }
                },
                onStopCasting = { viewModel.stopCasting() },
                viewModel = viewModel,
            )
        } else {
            GestureHandler(
                isSeekEnabled = !uiState.isPlayingIntro,
                isSwipeSeekEnabled = true,
                isBrightnessEnabled = true,
                isVolumeEnabled = true,
                onSingleTap = { viewModel.onSingleTap() },
                onDoubleTap = { isForward, xFraction, offset ->
                    val step =
                        if (uiState.isControlsLocked) null
                        else viewModel.onDoubleTapSeek(isForward, xFraction)
                    if (step != null) doubleTapSeekFeedback.onSeek(isForward, step.seconds, offset)
                    step != null
                },
                onLongPressStart = { xFraction ->
                    if (!uiState.isControlsLocked) viewModel.onLongPress(xFraction)
                },
                onLongPressEnd = { if (!uiState.isControlsLocked) viewModel.onLongPressEnd() },
                onVolumeGesture = { percent, isActive ->
                    if (!uiState.isControlsLocked) {
                        if (!isActive) {
                            dragStartVolume = -1
                        } else {
                            if (dragStartVolume == -1) {
                                dragStartVolume = viewModel.currentVolume()
                            }

                            val addedVolume = (percent * 50).toInt()
                            val targetVolume = (dragStartVolume + addedVolume).coerceIn(0, 100)

                            viewModel.handlePlayerEvent(PlayerEvent.SetVolume(targetVolume))
                        }
                    }
                },
                onBrightnessGesture = { percent, isActive ->
                    if (!uiState.isControlsLocked) {
                        if (!isActive) {
                            dragStartBrightness = -1f
                        } else {
                            if (dragStartBrightness < 0f) {
                                dragStartBrightness = viewModel.currentBrightness()
                            }
                            val targetBrightness = (dragStartBrightness + percent).coerceIn(0f, 1f)
                            viewModel.onScreenBrightnessGesture(targetBrightness, isAbsolute = true)
                        }
                    }
                },
                onSeekPreview = { isActive ->
                    if (!uiState.isControlsLocked) {
                        if (isActive) {
                            seekOriginTime = viewModel.player.currentPosition
                            viewModel.handlePlayerEvent(PlayerEvent.OnSeekBarDragStart)
                        } else {
                            viewModel.handlePlayerEvent(
                                PlayerEvent.OnSeekBarDragFinished(
                                    viewModel.uiState.value.seekPosition,
                                ),
                            )
                        }
                    }
                },
                onSeekGesture = { delta ->
                    if (!uiState.isControlsLocked) {
                        val timeShiftMs = (delta * uiState.duration).toLong()
                        val targetTime =
                            (seekOriginTime + timeShiftMs).coerceIn(0L, uiState.duration)
                        viewModel.updateTrickplayPreview(targetTime)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                (viewModel.player as? ExoPlayer)?.let { exoPlayer ->
                    val resizeMode = uiState.videoZoomMode.toExoPlayerResizeMode()
                    val subtitleRaise = remember { ExoSubtitleRaise() }
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    subtitleView?.apply {
                                        setApplyEmbeddedStyles(false)
                                        setApplyEmbeddedFontSizes(false)
                                        setStyle(
                                            CaptionStyleCompat(
                                                AndroidColor.WHITE,
                                                AndroidColor.TRANSPARENT,
                                                AndroidColor.TRANSPARENT,
                                                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                                AndroidColor.BLACK,
                                                Typeface.SANS_SERIF,
                                            ),
                                        )
                                        setFractionalTextSize(0.0625f, true)
                                    }
                                    this.player = exoPlayer
                                    (videoSurfaceView as? SurfaceView)?.let(
                                        viewModel::attachVideoSurface,
                                    )
                                    subtitleRaise.attach(this, exoPlayer)
                                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                                        (v as PlayerView).fitSubtitlesToScreen()
                                        v.post { subtitleRaise.apply() }
                                    }
                                }
                            },
                            onRelease = { subtitleRaise.detach() },
                            update = { view ->
                                view.resizeMode = resizeMode
                                view.fitSubtitlesToScreen()
                                subtitleRaise.clearance = subtitleClearance
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (LocalIsTelevision.current) {
                TvPlayerControls(
                    uiState = uiState,
                    playbackProgress = playbackProgress,
                    player = viewModel.player,
                    onPlayerEvent = viewModel::handlePlayerEvent,
                    onShowControls = viewModel::showControls,
                    onHideControls = viewModel::hideControls,
                    onNextClick = viewModel::onNextEpisode,
                    onPreviousClick = viewModel::onPreviousEpisode,
                    playlistQueue = playlistState.queue,
                    currentPlaylistIndex = playlistState.currentIndex,
                    playlistContentStartIndex = playlistState.contentStartIndex,
                    playlistCollectionName = playlistState.collectionName,
                    onJumpToEpisode = viewModel::jumpToEpisode,
                    isVersionPickerOpen = isVersionPickerOpen,
                    onVersionToggleRequest = { showVersionPicker = !showVersionPicker },
                    onPanelOpenChange = { isControlsPanelOpen = it },
                    onSeekBarFocusChange = { viewModel.isSeekBarFocused = it },
                    seekBarAnchor = seekBarAnchor,
                )
            } else {
                PlayerControls(
                    uiState = uiState,
                    playbackProgress = playbackProgress,
                    player = viewModel.player,
                    onPlayerEvent = viewModel::handlePlayerEvent,
                    onBackClick = exitPlayer,
                    onNextClick = viewModel::onNextEpisode,
                    onPreviousClick = viewModel::onPreviousEpisode,
                    onPipToggle = {
                        viewModel.handlePlayerEvent(PlayerEvent.EnterPictureInPicture)
                    },
                    playlistQueue = playlistState.queue,
                    currentPlaylistIndex = playlistState.currentIndex,
                    playlistContentStartIndex = playlistState.contentStartIndex,
                    playlistCollectionName = playlistState.collectionName,
                    onJumpToEpisode = viewModel::jumpToEpisode,
                    onVersionToggleRequest = { showVersionPicker = !showVersionPicker },
                    onPanelOpenChange = { isControlsPanelOpen = it },
                    seekBarAnchor = seekBarAnchor,
                )
            }

            TrickplayPreview(
                isVisible = uiState.showTrickplayPreview,
                previewImage = uiState.trickplayPreviewImage,
                positionMs = uiState.trickplayPreviewPosition,
                durationMs = uiState.duration,
                chapters = uiState.chapters,
                seekBarAnchor = seekBarAnchor,
                modifier = Modifier.fillMaxSize(),
            )

            DoubleTapSeekOverlay(state = doubleTapSeekFeedback, modifier = Modifier.fillMaxSize())

            PlayerIndicators(uiState = uiState, modifier = Modifier.fillMaxSize())

            ErrorIndicator(
                isVisible = uiState.showError,
                errorMessage = uiState.errorMessage,
                onRetryClick = { viewModel.handlePlayerEvent(PlayerEvent.RetryLoad) },
                canPlayAnyway = uiState.canPlayAnywayWithTranscoding,
                onPlayAnywayClick = {
                    viewModel.handlePlayerEvent(PlayerEvent.PlayAnywayWithTranscoding)
                },
                onCloseClick = exitPlayer,
                modifier = Modifier.align(Alignment.Center),
            )

            PlayerPanelVisibility(visible = uiState.showPlaybackStats) {
                val closeStats = { viewModel.handlePlayerEvent(PlayerEvent.TogglePlaybackStats) }
                if (LocalIsTelevision.current) {
                    TvPlaybackStats(stats = uiState.playbackStats, onClose = closeStats)
                } else {
                    PlaybackStatsOverlay(stats = uiState.playbackStats, onClose = closeStats)
                }
            }

            PlayerPanelVisibility(
                visible = isVersionPickerOpen,
                transformOrigin = TransformOrigin(1f, 1f),
            ) {
                Box(modifier = Modifier.fillMaxSize().panelBackdrop { showVersionPicker = false }) {
                    Box(
                        modifier =
                            Modifier.align(Alignment.BottomEnd)
                                .playerOverlayInsets()
                                .padding(bottom = 100.dp, end = 16.dp),
                    ) {
                        VersionPickerSheet(
                            sources = uiState.availableSources,
                            currentSourceId = uiState.currentMediaSourceId,
                            onVersionSelected = { source ->
                                viewModel.handlePlayerEvent(PlayerEvent.SwitchVersion(source.id))
                                showVersionPicker = false
                            },
                            onDismiss = { showVersionPicker = false },
                        )
                    }
                }
            }
        }
    }

    ScreenBrightnessController(brightness = uiState.brightnessLevel)
    KeepScreenOn(keepOn = uiState.isPlaying)
    PlayerSystemBarsController()
}

@UnstableApi
@Composable
private fun controlBarClearance(uiState: PlayerViewModel.PlayerUiState): Int {
    val isTelevision = LocalIsTelevision.current
    val density = LocalDensity.current
    val showsControlBar =
        uiState.showControls &&
            !uiState.isInPictureInPictureMode &&
            !uiState.isControlsLocked &&
            !(isTelevision && uiState.showPlaybackStats)
    if (!showsControlBar) return 0
    return with(density) {
        if (isTelevision) TvPlayerControlsClearance.roundToPx()
        else PlayerControlsClearance.roundToPx() + WindowInsets.safeDrawing.getBottom(this)
    }
}

@UnstableApi
private fun PlayerView.fitSubtitlesToScreen() {
    val subtitles = subtitleView ?: return
    val params = subtitles.layoutParams as? FrameLayout.LayoutParams ?: return
    val zoomed = resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM && width > 0 && height > 0
    val targetWidth = if (zoomed) width else ViewGroup.LayoutParams.MATCH_PARENT
    val targetHeight = if (zoomed) height else ViewGroup.LayoutParams.MATCH_PARENT
    if (
        params.width == targetWidth &&
            params.height == targetHeight &&
            params.gravity == Gravity.CENTER
    )
        return
    params.width = targetWidth
    params.height = targetHeight
    params.gravity = Gravity.CENTER
    subtitles.post { subtitles.layoutParams = params }
}
