package com.makd.afinity.ui.player.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.R
import com.makd.afinity.data.models.extensions.logoImageUrlWithTransparency
import com.makd.afinity.data.models.extensions.withLogoFormat
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMediaStream
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.player.PlayerEvent
import com.makd.afinity.data.models.player.SeekStep
import com.makd.afinity.data.models.player.VideoQuality
import com.makd.afinity.player.common.TrackMapping
import com.makd.afinity.ui.components.AsyncImage
import com.makd.afinity.ui.components.formatClock
import com.makd.afinity.ui.components.windowWidthDp
import com.makd.afinity.ui.livetv.components.LiveBadge
import com.makd.afinity.ui.player.PlayerViewModel
import com.makd.afinity.ui.player.toLocalizedLanguageName
import com.makd.afinity.ui.theme.focusOutline
import com.makd.afinity.ui.utils.LocalIsTelevision
import com.makd.afinity.ui.utils.episodeDesignatorWithTitle
import com.makd.afinity.ui.utils.requestFocusSafely
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.TranscodeReason

data class AudioStreamOption(
    val stream: AfinityMediaStream,
    val displayName: String,
    val isDefault: Boolean,
    val position: Int = 0,
    val secondaryName: String? = null,
)

data class SubtitleStreamOption(
    val stream: AfinityMediaStream?,
    val displayName: String,
    val isDefault: Boolean,
    val index: Int,
    val isNone: Boolean = false,
    val secondaryName: String? = null,
)

@OptIn(UnstableApi::class)
@Composable
fun PlayerControls(
    uiState: PlayerViewModel.PlayerUiState,
    playbackProgress: State<PlayerViewModel.PlaybackProgress>,
    player: Player,
    onPlayerEvent: (PlayerEvent) -> Unit,
    onBackClick: () -> Unit,
    onNextClick: () -> Unit = {},
    onPreviousClick: () -> Unit = {},
    onPipToggle: () -> Unit = {},
    playlistQueue: List<AfinityItem> = emptyList(),
    currentPlaylistIndex: Int = -1,
    playlistContentStartIndex: Int = 0,
    playlistCollectionName: String? = null,
    onJumpToEpisode: (java.util.UUID) -> Unit = {},
    onVersionToggleRequest: () -> Unit = {},
    onPanelOpenChange: (Boolean) -> Unit = {},
    isExternalOverlayOpen: Boolean = false,
    onShowControls: () -> Unit = {},
    onKeepControlsVisible: () -> Unit = {},
    seekBarAnchor: SeekBarAnchor? = null,
) {
    var showTrackPanel by remember { mutableStateOf(false) }
    var showQualityPanel by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showEpisodeSwitcher by remember { mutableStateOf(false) }
    var showChapterSwitcher by remember { mutableStateOf(false) }
    var showSleepTimerPanel by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.sleepTimerExpired) {
        if (uiState.sleepTimerExpired) showSleepTimerPanel = false
    }

    // Same conditions the panels render under, so a panel that vanished doesn't stay "open".
    val isPanelOpen =
        showTrackPanel ||
            showQualityPanel ||
            showSpeedDialog ||
            (showEpisodeSwitcher && playlistQueue.isNotEmpty()) ||
            (showChapterSwitcher && uiState.chapters.isNotEmpty() && uiState.currentItem != null) ||
            showSleepTimerPanel ||
            (uiState.sleepTimerExpired && !uiState.isInPictureInPictureMode)
    DisposableEffect(isPanelOpen) {
        onPanelOpenChange(isPanelOpen)
        onDispose { onPanelOpenChange(false) }
    }

    BackHandler(enabled = isPanelOpen) {
        showTrackPanel = false
        showQualityPanel = false
        showSpeedDialog = false
        showEpisodeSwitcher = false
        showChapterSwitcher = false
        showSleepTimerPanel = false
    }

    val sleepTimerEndOfItemRemainingMs: () -> Long = {
        if (uiState.isLiveChannel || uiState.duration <= 0L) {
            0L
        } else {
            ((uiState.duration - playbackProgress.value.currentPosition).coerceAtLeast(0L) /
                    uiState.playbackSpeed.coerceAtLeast(0.1f))
                .toLong()
        }
    }

    val currentItem = uiState.currentItem

    val unknownLang = stringResource(R.string.track_unknown)
    val trackTags =
        TrackTagLabels(
            forced = stringResource(R.string.track_tag_forced),
            hearingImpaired = stringResource(R.string.track_tag_sdh),
            external = stringResource(R.string.track_tag_external),
            original = stringResource(R.string.track_tag_original),
        )

    val isServerTranscoding = uiState.playMethod == PlayMethod.TRANSCODE
    val context = LocalContext.current

    val audioStreamOptions =
        remember(
            currentItem,
            uiState.currentMediaSourceId,
            player.currentTracks,
            isServerTranscoding,
            unknownLang,
            trackTags,
            context,
        ) {
            val currentSource =
                currentItem?.sources?.firstOrNull { it.id == uiState.currentMediaSourceId }
                    ?: currentItem?.sources?.firstOrNull()

            val embeddedAudioStreams =
                currentSource
                    ?.mediaStreams
                    ?.filter { it.type == MediaStreamType.AUDIO && !it.isExternal }
                    .orEmpty()

            val selectableStreams =
                if (isServerTranscoding) {
                    embeddedAudioStreams
                } else {
                    player.currentTracks.groups
                        .filter { it.type == C.TRACK_TYPE_AUDIO }
                        .sortedBy { group ->
                            TrackMapping.audioSortKey(group.mediaTrackGroup.getFormat(0).id)
                        }
                        .mapIndexedNotNull { ordinal, group ->
                            if (!group.isSupported) return@mapIndexedNotNull null
                            embeddedAudioStreams.getOrNull(ordinal)
                        }
                }

            val streams = selectableStreams.map { stream ->
                val localizedLang =
                    stream.localizedLanguage?.takeIf { it.isNotBlank() }
                        ?: if (stream.language.isNotEmpty() && stream.language != "und") {
                            stream.language.toLocalizedLanguageName() ?: stream.language.uppercase()
                        } else {
                            unknownLang
                        }
                val channelStr = formatAudioChannels(context, stream)
                val profileStr = prettyAudioProfile(stream.profile, stream.codec)
                val displayName = buildString {
                    append(localizedLang)
                    if (stream.isOriginal) {
                        append(" [${stream.localizedOriginal ?: trackTags.original}]")
                    }
                    if (stream.codec.isNotBlank()) append(" • ${stream.codec.uppercase()}")
                    if (channelStr != null) append(" $channelStr")
                    if (profileStr != null) append(" • $profileStr")
                }
                AudioStreamOption(
                    stream = stream,
                    displayName = displayName,
                    isDefault = stream.isDefault,
                    position = stream.index,
                    secondaryName = trackTitle(stream, null, localizedLang),
                )
            }
            assertAudioOptions(streams)
        }

    val noneText = stringResource(R.string.track_none)
    val trackFmt = stringResource(R.string.track_number_fmt)

    val subtitleStreamOptions =
        remember(
            currentItem,
            uiState.currentMediaSourceId,
            uiState.sideLoadedSubtitleUris,
            player.currentTracks,
            noneText,
            trackFmt,
            trackTags,
        ) {
            val currentSource =
                currentItem?.sources?.firstOrNull { it.id == uiState.currentMediaSourceId }
                    ?: currentItem?.sources?.firstOrNull()
            val serverSubtitleStreams =
                currentSource?.mediaStreams?.filter { it.type == MediaStreamType.SUBTITLE }
                    ?: emptyList()
            val embeddedSubtitleStreams = serverSubtitleStreams.filter { !it.isExternal }

            val options = mutableListOf<SubtitleStreamOption>()
            options.add(
                SubtitleStreamOption(
                    stream = null,
                    displayName = noneText,
                    isDefault = false,
                    index = -1,
                    isNone = true,
                ),
            )
            var embeddedOrdinal = 0
            val textTrackGroups =
                player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            val externalUris = textTrackGroups.mapNotNull {
                it.mediaTrackGroup.getFormat(0).customData as? String
            }
            textTrackGroups.forEachIndexed { index, trackGroup ->
                val format = trackGroup.mediaTrackGroup.getFormat(0)
                val sideLoadedIndex =
                    TrackMapping.streamIndexFromSideLoadedId(format.id)
                        ?: TrackMapping.streamIndexFromExternalUri(
                            format.customData as? String,
                            uiState.sideLoadedSubtitleUris,
                            externalUris,
                        )
                val serverStream =
                    if (sideLoadedIndex != null) {
                        serverSubtitleStreams.firstOrNull { it.index == sideLoadedIndex }
                    } else if (format.customData == null) {
                        embeddedSubtitleStreams.getOrNull(embeddedOrdinal++)
                    } else {
                        null
                    }
                if (!trackGroup.isSupported) return@forEachIndexed
                val streamIndex = serverStream?.index ?: sideLoadedIndex ?: return@forEachIndexed

                val displayName =
                    if (serverStream != null) {
                        val langCode = serverStream.language.ifEmpty { format.language.orEmpty() }
                        val localizedLang =
                            serverStream.localizedLanguage?.takeIf {
                                it.isNotBlank() && !isPlaceholderLanguage(it)
                            }
                                ?: if (!isPlaceholderLanguage(langCode)) {
                                    langCode.toLocalizedLanguageName() ?: langCode.uppercase()
                                } else {
                                    cleanTrackTitle(
                                        serverStream.title,
                                        serverStream,
                                        format.sampleMimeType,
                                    ) ?: String.format(trackFmt, index + 1)
                                }
                        buildString {
                            append(localizedLang)
                            if (serverStream.isOriginal) {
                                append(
                                    " [${serverStream.localizedOriginal ?: trackTags.original}]",
                                )
                            }
                            if (serverStream.isForced) {
                                append(" [${serverStream.localizedForced ?: trackTags.forced}]")
                            }
                            if (serverStream.isHearingImpaired) {
                                append(
                                    " [${serverStream.localizedHearingImpaired ?: trackTags.hearingImpaired}]",
                                )
                            }
                        }
                    } else {
                        val langCode = format.language.orEmpty()
                        cleanTrackTitle(format.label, null, format.sampleMimeType, langCode)
                            ?: if (!isPlaceholderLanguage(langCode)) {
                                langCode.toLocalizedLanguageName() ?: langCode.uppercase()
                            } else {
                                String.format(trackFmt, index + 1)
                            }
                    }

                options.add(
                    SubtitleStreamOption(
                        stream = serverStream,
                        displayName = displayName,
                        isDefault = trackGroup.isSelected,
                        index = streamIndex,
                        isNone = false,
                        secondaryName =
                            subtitleSecondaryLabel(
                                stream = serverStream,
                                formatLabel = format.label,
                                formatMimeType = format.sampleMimeType,
                                primaryLabel = displayName,
                                externalTag =
                                    if (
                                        serverStream?.isExternal == true ||
                                            (serverStream == null && format.customData != null)
                                    ) {
                                        serverStream?.localizedExternal ?: trackTags.external
                                    } else {
                                        null
                                    },
                            ),
                    ),
                )
            }
            val ordered = options.sortedBy { option ->
                when {
                    option.isNone -> Int.MIN_VALUE
                    option.stream != null -> option.stream.index
                    else -> Int.MAX_VALUE
                }
            }
            assertSubtitleOptions(ordered, trackFmt)
        }

    val shouldShowControls = uiState.showControls && !uiState.isInPictureInPictureMode
    val logoStartPadding =
        animateDpAsState(
            targetValue = if (shouldShowControls) 60.dp else 0.dp,
            animationSpec = tween(300),
            label = "logoStartPadding",
        )
    val overlayBottomPadding =
        animateDpAsState(
            targetValue = if (shouldShowControls) 116.dp else 24.dp,
            animationSpec = tween(300),
            label = "overlayBottomPadding",
        )

    val anyOverlayOpen = isPanelOpen || isExternalOverlayOpen
    val isTelevision = LocalIsTelevision.current
    val inputModeManager = LocalInputModeManager.current
    val controlsFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    var wasAnyOverlayOpen by remember { mutableStateOf(false) }

    LaunchedEffect(anyOverlayOpen, shouldShowControls, isTelevision, inputModeManager.inputMode) {
        if (
            wasAnyOverlayOpen &&
                !anyOverlayOpen &&
                shouldShowControls &&
                (isTelevision || inputModeManager.inputMode == InputMode.Keyboard)
        ) {
            val restored = runCatching {
                controlsFocusRequester.restoreFocusedChild()
            }
                .getOrDefault(false)
            if (!restored) {
                requestFocusSafely(playPauseFocusRequester)
            }
        }
        wasAnyOverlayOpen = anyOverlayOpen
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = shouldShowControls,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(200)),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.46f)))
        }

        AnimatedVisibility(
            visible = !uiState.isInPictureInPictureMode && uiState.showControls,
            enter = fadeIn(animationSpec = tween(300)),
            exit = fadeOut(animationSpec = tween(300)),
        ) {
            Box(
                modifier =
                    Modifier.align(Alignment.TopStart)
                        .fillMaxWidth()
                        .playerOverlayInsets(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier.deferredPadding(start = { logoStartPadding.value }),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        val displayItem =
                            if (uiState.isPlayingIntro) {
                                playlistQueue.getOrNull(currentPlaylistIndex + 1)
                                    ?: uiState.currentItem
                            } else {
                                uiState.currentItem
                            }

                        if (displayItem is AfinityMovie) {
                            if (displayItem.images.logo != null) {
                                AsyncImage(
                                    imageUrl = displayItem.images.logoImageUrlWithTransparency(),
                                    contentDescription = stringResource(R.string.cd_logo),
                                    modifier = Modifier.height(60.dp).widthIn(max = 200.dp),
                                    contentScale = ContentScale.Fit,
                                    blurHash = null,
                                    targetWidth = 200.dp,
                                    targetHeight = 60.dp,
                                )
                            } else {
                                Text(
                                    text = displayItem.name,
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (displayItem is AfinityEpisode) {
                            val episodeTitle = displayItem.name
                            val seriesName = displayItem.seriesName

                            Column(
                                horizontalAlignment = Alignment.Start,
                                modifier = Modifier.wrapContentWidth(),
                            ) {
                                val seriesLogoUri =
                                    displayItem.seriesLogo ?: displayItem.images.showLogo
                                if (seriesLogoUri != null) {
                                    val logoUrl = seriesLogoUri.toString().withLogoFormat()
                                    AsyncImage(
                                        imageUrl = logoUrl,
                                        contentDescription =
                                            stringResource(R.string.cd_series_logo),
                                        modifier = Modifier.height(60.dp).widthIn(max = 200.dp),
                                        contentScale = ContentScale.Fit,
                                        targetWidth = 200.dp,
                                        targetHeight = 60.dp,
                                    )
                                } else {
                                    Text(
                                        text = seriesName,
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 18.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = episodeDesignatorWithTitle(displayItem, episodeTitle),
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = shouldShowControls,
            enter = fadeIn(animationSpec = tween(300)),
            exit = fadeOut(animationSpec = tween(300)),
        ) {
            Box(
                modifier =
                    Modifier.fillMaxSize().focusProperties {
                        if (anyOverlayOpen) onEnter = { cancelFocusChange() }
                    },
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .focusRequester(controlsFocusRequester)
                            .focusRestorer(playPauseFocusRequester)
                            .focusGroup(),
                ) {
                    TopControls(
                        modifier = Modifier.align(Alignment.TopCenter),
                        uiState = uiState,
                        onPlayerEvent = onPlayerEvent,
                        onBackClick = onBackClick,
                        onLockToggle = { onPlayerEvent(PlayerEvent.ToggleLock) },
                        onPipToggle = onPipToggle,
                    )

                    if (!uiState.isControlsLocked && !uiState.isInPictureInPictureMode) {
                        CenterPlayButton(
                            uiState = uiState,
                            isPlaying = uiState.isPlaying,
                            showPlayButton =
                                uiState.showPlayButton ||
                                    (uiState.isBuffering && uiState.playWhenReady),
                            isBuffering = uiState.isBuffering && uiState.playWhenReady,
                            hasQueueNeighbors = playlistQueue.size > 1,
                            playPauseFocusRequester = playPauseFocusRequester,
                            blockInitialFocus = anyOverlayOpen,
                            onPlayPauseClick = {
                                if (uiState.isPlaying) onPlayerEvent(PlayerEvent.Pause)
                                else onPlayerEvent(PlayerEvent.Play)
                            },
                            onSeekBackward = {
                                onPlayerEvent(
                                    PlayerEvent.SeekRelative(-SeekStep.defaultBack.millis),
                                )
                            },
                            onSeekForward = {
                                onPlayerEvent(
                                    PlayerEvent.SeekRelative(SeekStep.defaultForward.millis),
                                )
                            },
                            onNextClick = onNextClick,
                            onPreviousClick = onPreviousClick,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        BottomControls(
                            uiState = uiState,
                            playbackProgress = playbackProgress,
                            onPlayerEvent = onPlayerEvent,
                            onSpeedToggle = { showSpeedDialog = !showSpeedDialog },
                            onTrackPanelToggle = { showTrackPanel = !showTrackPanel },
                            onQualityToggle =
                                if (
                                    uiState.availableQualities.size > 1 &&
                                        !uiState.isLiveChannel &&
                                        !uiState.isQualityLocked
                                ) {
                                    { showQualityPanel = !showQualityPanel }
                                } else {
                                    null
                                },
                            onSleepTimerToggle = { showSleepTimerPanel = !showSleepTimerPanel },
                            onEpisodeSwitcherToggle = {
                                showEpisodeSwitcher = !showEpisodeSwitcher
                            },
                            showEpisodeSwitcherButton =
                                (playlistQueue.size - playlistContentStartIndex) > 1 &&
                                    !uiState.isPlayingIntro,
                            onChapterSwitcherToggle = {
                                showChapterSwitcher = !showChapterSwitcher
                            },
                            showChapterSwitcherButton =
                                uiState.chapters.isNotEmpty() && !uiState.isPlayingIntro,
                            onVersionToggle = onVersionToggleRequest,
                            onKeepControlsVisible = onKeepControlsVisible,
                            seekBarAnchor = seekBarAnchor,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible =
                uiState.isSeeking && !uiState.showControls && !uiState.isInPictureInPictureMode,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                                ),
                            )
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    SeekBar(
                        uiState = uiState,
                        playbackProgress = playbackProgress,
                        onPlayerEvent = onPlayerEvent,
                        seekBarAnchor = seekBarAnchor,
                    )
                    Spacer(modifier = Modifier.height(48.dp))
                }
            }
        }
        val currentSegment = uiState.currentSegment
        AnimatedVisibility(
            visible =
                uiState.showSkipButton && currentSegment != null && !uiState.sleepTimerExpired,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    )
                    .deferredPadding(end = 16.dp, bottom = { overlayBottomPadding.value })
                    .focusProperties { if (anyOverlayOpen) onEnter = { cancelFocusChange() } },
            enter =
                fadeIn(tween(300)) +
                    scaleIn(
                        initialScale = 0.8f,
                        animationSpec = tween(300),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ),
            exit =
                fadeOut(tween(300)) +
                    scaleOut(
                        targetScale = 0.8f,
                        animationSpec = tween(300),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ),
        ) {
            if (currentSegment != null) {
                val nextItem = playlistQueue.getOrNull(currentPlaylistIndex + 1)

                NextUpSkipOverlay(
                    nextItem = nextItem,
                    segment = currentSegment,
                    skipButtonText = uiState.skipButtonText,
                    onSkipClick = { onPlayerEvent(PlayerEvent.SkipPromptPressed) },
                    countdownMs = uiState.skipCountdownMs,
                )
            }
        }

        AnimatedVisibility(
            visible =
                uiState.undoSkipPositionMs != null &&
                    !uiState.showSkipButton &&
                    !uiState.sleepTimerExpired,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    )
                    .deferredPadding(end = 16.dp, bottom = { overlayBottomPadding.value })
                    .focusProperties { if (anyOverlayOpen) onEnter = { cancelFocusChange() } },
            enter =
                fadeIn(tween(300)) +
                    scaleIn(
                        initialScale = 0.8f,
                        animationSpec = tween(300),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ),
            exit =
                fadeOut(tween(300)) +
                    scaleOut(
                        targetScale = 0.8f,
                        animationSpec = tween(300),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ),
        ) {
            UndoSkipChip(onClick = { onPlayerEvent(PlayerEvent.UndoSkip) })
        }

        if (showChapterSwitcher && uiState.chapters.isNotEmpty()) {
            val chapterItemId = uiState.currentItem?.id
            if (chapterItemId != null) {
                ChapterSwitcher(
                    chapters = uiState.chapters,
                    currentPosition = {
                        if (uiState.isSeeking) uiState.seekPosition
                        else playbackProgress.value.currentPosition
                    },
                    itemId = chapterItemId,
                    imageBase = uiState.imageBase,
                    onChapterClick = { startPosition ->
                        onPlayerEvent(PlayerEvent.Seek(startPosition))
                        showChapterSwitcher = false
                    },
                    onDismiss = { showChapterSwitcher = false },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        AnimatedVisibility(
            visible =
                uiState.showSleepTimerExtendPrompt &&
                    uiState.isPlaying &&
                    !uiState.showSkipButton &&
                    uiState.undoSkipPositionMs == null &&
                    !uiState.isControlsLocked &&
                    !uiState.isInPictureInPictureMode,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    )
                    .deferredPadding(end = 16.dp, bottom = { overlayBottomPadding.value })
                    .focusProperties { if (anyOverlayOpen) onEnter = { cancelFocusChange() } },
            enter =
                fadeIn(tween(300)) +
                    scaleIn(
                        initialScale = 0.8f,
                        animationSpec = tween(300),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ),
            exit =
                fadeOut(tween(300)) +
                    scaleOut(
                        targetScale = 0.8f,
                        animationSpec = tween(300),
                        transformOrigin = TransformOrigin(1f, 1f),
                    ),
        ) {
            SleepTimerExtendPrompt(
                remainingMs = uiState.sleepTimerRemainingMs,
                onExtend = { onPlayerEvent(PlayerEvent.ExtendSleepTimer) },
            )
        }

        if (showSleepTimerPanel) {
            SleepTimerPanel(
                uiState = uiState,
                endOfItemRemainingMs = sleepTimerEndOfItemRemainingMs,
                onSelectMode = { mode -> onPlayerEvent(PlayerEvent.SetSleepTimer(mode)) },
                onCancel = { onPlayerEvent(PlayerEvent.CancelSleepTimer) },
                onDismiss = { showSleepTimerPanel = false },
            )
        }

        if (showTrackPanel) {
            TrackPanel(
                uiState = uiState,
                audioOptions = audioStreamOptions,
                subtitleOptions = subtitleStreamOptions,
                currentAudioIndex = uiState.audioStreamIndex ?: -1,
                currentSubtitleIndex = uiState.subtitleStreamIndex ?: -1,
                onSelectTrack = { trackType, index ->
                    val subtitleOption = subtitleStreamOptions.firstOrNull { it.index == index }
                    val needsServer =
                        isServerTranscoding &&
                            when {
                                trackType == C.TRACK_TYPE_AUDIO -> true
                                trackType != C.TRACK_TYPE_TEXT -> false
                                subtitleOption?.stream?.index?.let {
                                    it in uiState.clientRenderedSubtitles
                                } == true -> false
                                subtitleOption?.stream?.isExternal == true -> false
                                subtitleOption?.isNone == true ->
                                    uiState.burnedInSubtitleIndex != null
                                else -> true
                            }
                    if (needsServer) {
                        onPlayerEvent(
                            if (trackType == C.TRACK_TYPE_AUDIO) {
                                PlayerEvent.RenegotiateTracks(audioStreamIndex = index)
                            } else {
                                PlayerEvent.RenegotiateTracks(subtitleStreamIndex = index)
                            },
                        )
                    } else {
                        onPlayerEvent(PlayerEvent.SwitchToTrack(trackType, index))
                    }
                },
                onDismiss = { showTrackPanel = false },
            )
        }

        if (showQualityPanel) {
            val qualitySource =
                uiState.currentItem?.sources?.firstOrNull { it.id == uiState.currentMediaSourceId }
            val qualitySourceVideo =
                qualitySource?.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
            QualityPanel(
                options = uiState.availableQualities,
                selected = uiState.videoQuality,
                playMethod = uiState.playMethod,
                transcodeReasons = uiState.transcodeReasons,
                outputWidth = uiState.outputVideoWidth,
                outputHeight = uiState.outputVideoHeight,
                sourceWidth = qualitySourceVideo?.width,
                sourceHeight = qualitySourceVideo?.height,
                sourceBitrate = qualitySource?.bitrate?.toInt(),
                onSelectQuality = { quality ->
                    onPlayerEvent(PlayerEvent.SelectVideoQuality(quality))
                },
                onDismiss = { showQualityPanel = false },
            )
        }

        if (showSpeedDialog) {
            PlayerOverlayBackdrop(onDismiss = { showSpeedDialog = false }) {
                PlaybackSpeedPanel(
                    currentSpeed = uiState.playbackSpeed,
                    onSpeedChange = { speed -> onPlayerEvent(PlayerEvent.SetPlaybackSpeed(speed)) },
                    onDismiss = { showSpeedDialog = false },
                    modifier =
                        Modifier.playerOverlayInsets()
                            .padding(horizontal = 24.dp)
                            .widthIn(max = 560.dp),
                )
            }
        }

        if (showEpisodeSwitcher && playlistQueue.isNotEmpty()) {
            val switcherQueue = playlistQueue.drop(playlistContentStartIndex)
            val switcherIndex = (currentPlaylistIndex - playlistContentStartIndex).coerceAtLeast(0)
            EpisodeSwitcher(
                episodes = switcherQueue,
                currentIndex = switcherIndex,
                isPlaying = uiState.isPlaying,
                collectionName = playlistCollectionName,
                currentPositionMs = { playbackProgress.value.currentPosition },
                currentDurationMs = uiState.duration,
                onEpisodeClick = { episodeId ->
                    onJumpToEpisode(episodeId)
                    showEpisodeSwitcher = false
                },
                onDismiss = { showEpisodeSwitcher = false },
            )
        }

        if (uiState.sleepTimerExpired && !uiState.isInPictureInPictureMode) {
            SleepTimerEndedOverlay(
                uiState = uiState,
                currentPositionMs = { playbackProgress.value.currentPosition },
                onResume = { onPlayerEvent(PlayerEvent.ResumeFromSleepTimer) },
            )
        }
    }
}

private fun Modifier.deferredPadding(
    start: () -> Dp = { 0.dp },
    end: Dp = 0.dp,
    bottom: () -> Dp = { 0.dp },
): Modifier = layout { measurable, constraints ->
    val startPx = start().roundToPx()
    val horizontal = startPx + end.roundToPx()
    val vertical = bottom().roundToPx()
    val placeable = measurable.measure(constraints.offset(-horizontal, -vertical))
    layout(
        constraints.constrainWidth(placeable.width + horizontal),
        constraints.constrainHeight(placeable.height + vertical),
    ) {
        placeable.placeRelative(startPx, 0)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TopControls(
    uiState: PlayerViewModel.PlayerUiState,
    onPlayerEvent: (PlayerEvent) -> Unit,
    onBackClick: () -> Unit,
    onLockToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onPipToggle: () -> Unit = {},
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
                    ),
                )
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.size(36.dp).focusOutline(CircleShape),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val unlockFocusRequester =
                    rememberPlayerOverlayInitialFocusRequester(
                        key = uiState.isControlsLocked,
                        enabled = uiState.isControlsLocked,
                    )
                IconButton(
                    onClick = onLockToggle,
                    modifier =
                        Modifier.size(40.dp)
                            .then(
                                if (uiState.isControlsLocked) {
                                    Modifier.focusRequester(unlockFocusRequester)
                                } else {
                                    Modifier
                                },
                            )
                            .focusOutline(CircleShape),
                ) {
                    Icon(
                        painter =
                            painterResource(
                                id =
                                    if (uiState.isControlsLocked) R.drawable.ic_unlock_player
                                    else R.drawable.ic_lock_player,
                            ),
                        contentDescription =
                            if (uiState.isControlsLocked) stringResource(R.string.cd_unlock)
                            else stringResource(R.string.cd_lock),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (!uiState.isControlsLocked && !uiState.isInPictureInPictureMode) {
                    IconButton(
                        onClick = { onPlayerEvent(PlayerEvent.RequestCastDeviceSelection) },
                        modifier = Modifier.size(40.dp).focusOutline(CircleShape),
                    ) {
                        Icon(
                            painter =
                                painterResource(
                                    id =
                                        if (uiState.isCasting) R.drawable.ic_cast_connected
                                        else R.drawable.ic_cast,
                                ),
                            contentDescription = stringResource(R.string.cd_cast),
                            tint =
                                if (uiState.isCasting) MaterialTheme.colorScheme.primary
                                else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    IconButton(
                        onClick = onPipToggle,
                        modifier = Modifier.size(40.dp).focusOutline(CircleShape),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_pip),
                            contentDescription = stringResource(R.string.cd_enter_pip),
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    IconButton(
                        onClick = { onPlayerEvent(PlayerEvent.CycleVideoZoomMode) },
                        modifier = Modifier.size(40.dp).focusOutline(CircleShape),
                    ) {
                        Icon(
                            painter = uiState.videoZoomMode.getIconPainter(),
                            contentDescription = stringResource(R.string.cd_aspect_ratio),
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CenterPlayButton(
    uiState: PlayerViewModel.PlayerUiState,
    isPlaying: Boolean,
    showPlayButton: Boolean,
    isBuffering: Boolean,
    onPlayPauseClick: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasQueueNeighbors: Boolean = false,
    playPauseFocusRequester: FocusRequester = remember { FocusRequester() },
    blockInitialFocus: Boolean = false,
) {
    val showSkipButtons = hasQueueNeighbors && !uiState.isPlayingIntro
    val isCompact = windowWidthDp() < 420.dp
    val buttonSize = if (isCompact) 48.dp else 60.dp
    val iconSize = if (isCompact) 26.dp else 32.dp
    val playIconSize = if (isCompact) 32.dp else 40.dp
    val spacing = if (isCompact) 8.dp else 16.dp

    val isTelevision = LocalIsTelevision.current
    val inputModeManager = LocalInputModeManager.current

    AnimatedVisibility(
        visible = showPlayButton,
        enter = scaleIn(animationSpec = tween(200)) + fadeIn(),
        exit = scaleOut(animationSpec = tween(200)) + fadeOut(),
        modifier = modifier,
    ) {
        LaunchedEffect(showPlayButton) {
            if (
                showPlayButton &&
                    !blockInitialFocus &&
                    (isTelevision || inputModeManager.inputMode == InputMode.Keyboard)
            ) {
                requestFocusSafely(playPauseFocusRequester)
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showSkipButtons) {
                IconButton(
                    onClick = onPreviousClick,
                    modifier = Modifier.size(buttonSize).focusOutline(CircleShape),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_player_skip_back),
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = Color.White,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }

            if (!uiState.isPlayingIntro) {
                IconButton(
                    onClick = onSeekBackward,
                    modifier = Modifier.size(buttonSize).focusOutline(CircleShape),
                ) {
                    Icon(
                        painter = painterResource(id = SeekStep.defaultBack.backIcon),
                        contentDescription =
                            stringResource(
                                R.string.cd_rewind_seconds_fmt,
                                SeekStep.defaultBack.seconds,
                            ),
                        tint = Color.White,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }

            IconButton(
                onClick = onPlayPauseClick,
                modifier =
                    Modifier.size(buttonSize)
                        .focusRequester(playPauseFocusRequester)
                        .focusOutline(CircleShape),
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(playIconSize),
                        color = Color.White,
                        strokeWidth = if (isCompact) 3.dp else 4.dp,
                    )
                } else {
                    Icon(
                        painter =
                            if (isPlaying) painterResource(id = R.drawable.ic_player_pause_filled)
                            else painterResource(id = R.drawable.ic_player_play_filled),
                        contentDescription =
                            if (isPlaying) stringResource(R.string.cd_pause)
                            else stringResource(R.string.cd_play),
                        tint = Color.White,
                        modifier = Modifier.size(playIconSize),
                    )
                }
            }

            if (!uiState.isPlayingIntro) {
                IconButton(
                    onClick = onSeekForward,
                    modifier = Modifier.size(buttonSize).focusOutline(CircleShape),
                ) {
                    Icon(
                        painter = painterResource(id = SeekStep.defaultForward.forwardIcon),
                        contentDescription =
                            stringResource(
                                R.string.cd_forward_seconds_fmt,
                                SeekStep.defaultForward.seconds,
                            ),
                        tint = Color.White,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }

            if (showSkipButtons) {
                IconButton(
                    onClick = onNextClick,
                    modifier = Modifier.size(buttonSize).focusOutline(CircleShape),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_player_skip_forward),
                        contentDescription = stringResource(R.string.cd_next),
                        tint = Color.White,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun BottomControls(
    uiState: PlayerViewModel.PlayerUiState,
    playbackProgress: State<PlayerViewModel.PlaybackProgress>,
    onPlayerEvent: (PlayerEvent) -> Unit,
    onSpeedToggle: () -> Unit,
    onTrackPanelToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onQualityToggle: (() -> Unit)? = null,
    onSleepTimerToggle: () -> Unit = {},
    onEpisodeSwitcherToggle: () -> Unit = {},
    showEpisodeSwitcherButton: Boolean = false,
    onChapterSwitcherToggle: () -> Unit = {},
    showChapterSwitcherButton: Boolean = false,
    onVersionToggle: () -> Unit = {},
    onKeepControlsVisible: () -> Unit = {},
    seekBarAnchor: SeekBarAnchor? = null,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Column {
            if (!uiState.isPlayingIntro) {
                SeekBar(
                    uiState = uiState,
                    playbackProgress = playbackProgress,
                    onPlayerEvent = onPlayerEvent,
                    seekBarAnchor = seekBarAnchor,
                    onKeepControlsVisible = onKeepControlsVisible,
                )
            } else {
                Text(
                    text = stringResource(R.string.playing_intro_text),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(start = 8.dp, bottom = 12.dp),
                )
            }
            if (!uiState.isPlayingIntro) {
                val isCompact = windowWidthDp() < 540.dp
                if (isCompact) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaybackBadges(uiState = uiState, onClick = onQualityToggle)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (uiState.availableSources.size > 1) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_versions),
                                    label = stringResource(R.string.cd_version_selector),
                                    showLabel = false,
                                    onClick = onVersionToggle,
                                )
                            }
                            if (showChapterSwitcherButton) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_bookmarks),
                                    label = stringResource(R.string.chapters_title),
                                    showLabel = false,
                                    onClick = onChapterSwitcherToggle,
                                )
                            }
                            if (showEpisodeSwitcherButton) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_episodes_list),
                                    label = stringResource(R.string.cd_episodes),
                                    showLabel = false,
                                    onClick = onEpisodeSwitcherToggle,
                                )
                            }
                            LabeledControl(
                                painter = painterResource(id = R.drawable.ic_info),
                                label = stringResource(R.string.cd_playback_info),
                                showLabel = false,
                                onClick = { onPlayerEvent(PlayerEvent.TogglePlaybackStats) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LabeledControl(
                                painter = painterResource(id = R.drawable.ic_subtitles),
                                label = stringResource(R.string.player_tracks_label),
                                showLabel = false,
                                onClick = onTrackPanelToggle,
                            )
                            if (!uiState.isLiveChannel) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_speed),
                                    label = stringResource(R.string.cd_speed),
                                    showLabel = false,
                                    onClick = onSpeedToggle,
                                )
                            }
                            val sleepTimerArmed = uiState.isSleepTimerArmed
                            LabeledControl(
                                painter =
                                    painterResource(
                                        id =
                                            if (sleepTimerArmed) R.drawable.ic_moon_filled
                                            else R.drawable.ic_moon,
                                    ),
                                label =
                                    if (sleepTimerArmed) formatClock(uiState.sleepTimerRemainingMs)
                                    else stringResource(R.string.player_sleep_timer_title),
                                tint =
                                    if (sleepTimerArmed) MaterialTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.72f),
                                showLabel = sleepTimerArmed,
                                onClick = onSleepTimerToggle,
                            )
                        }
                        LabeledControl(
                            painter = painterResource(id = R.drawable.ic_screen_rotation),
                            label = stringResource(R.string.cd_screen_rotation),
                            showLabel = false,
                            onClick = { onPlayerEvent(PlayerEvent.CycleScreenRotation) },
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LabeledControl(
                                painter = painterResource(id = R.drawable.ic_subtitles),
                                label = stringResource(R.string.player_tracks_label),
                                showLabel = false,
                                onClick = onTrackPanelToggle,
                            )
                            if (!uiState.isLiveChannel) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_speed),
                                    label = stringResource(R.string.cd_speed),
                                    showLabel = false,
                                    onClick = onSpeedToggle,
                                )
                            }
                            val sleepTimerArmed = uiState.isSleepTimerArmed
                            LabeledControl(
                                painter =
                                    painterResource(
                                        id =
                                            if (sleepTimerArmed) R.drawable.ic_moon_filled
                                            else R.drawable.ic_moon,
                                    ),
                                label =
                                    if (sleepTimerArmed) formatClock(uiState.sleepTimerRemainingMs)
                                    else stringResource(R.string.player_sleep_timer_title),
                                tint =
                                    if (sleepTimerArmed) MaterialTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.72f),
                                showLabel = sleepTimerArmed,
                                onClick = onSleepTimerToggle,
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlaybackBadges(uiState = uiState, onClick = onQualityToggle)

                            if (uiState.availableSources.size > 1) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_versions),
                                    label = stringResource(R.string.cd_version_selector),
                                    showLabel = false,
                                    onClick = onVersionToggle,
                                )
                            }
                            if (showChapterSwitcherButton) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_bookmarks),
                                    label = stringResource(R.string.chapters_title),
                                    showLabel = false,
                                    onClick = onChapterSwitcherToggle,
                                )
                            }
                            if (showEpisodeSwitcherButton) {
                                LabeledControl(
                                    painter = painterResource(id = R.drawable.ic_episodes_list),
                                    label = stringResource(R.string.cd_episodes),
                                    showLabel = false,
                                    onClick = onEpisodeSwitcherToggle,
                                )
                            }
                            LabeledControl(
                                painter = painterResource(id = R.drawable.ic_screen_rotation),
                                label = stringResource(R.string.cd_screen_rotation),
                                showLabel = false,
                                onClick = { onPlayerEvent(PlayerEvent.CycleScreenRotation) },
                            )
                            LabeledControl(
                                painter = painterResource(id = R.drawable.ic_info),
                                label = stringResource(R.string.cd_playback_info),
                                showLabel = false,
                                onClick = { onPlayerEvent(PlayerEvent.TogglePlaybackStats) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlaybackBadges(uiState: PlayerViewModel.PlayerUiState, onClick: (() -> Unit)?) {
    val resolution = resolutionLabelFor(uiState.outputVideoWidth, uiState.outputVideoHeight)
    val playMethod = uiState.playMethod
    if (resolution == null && playMethod == null) return

    val showPlayMethod = playMethod != null && !uiState.isLiveChannel

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            if (onClick != null) {
                Modifier.padding(end = 2.dp)
                    .focusOutline(RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(),
                        onClickLabel = stringResource(R.string.cd_quality),
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            } else {
                Modifier.padding(end = 10.dp)
            },
    ) {
        resolution?.let { ResolutionLabel(label = it) }
        if (resolution != null && showPlayMethod) {
            Box(
                modifier =
                    Modifier.size(width = 1.dp, height = 10.dp)
                        .background(Color.White.copy(alpha = 0.22f)),
            )
        }
        if (showPlayMethod) {
            PlayMethodBadge(isTranscoding = playMethod == PlayMethod.TRANSCODE)
        }
        if (onClick != null) {
            Icon(
                painter = painterResource(id = R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun LabeledControl(
    painter: Painter,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.White.copy(alpha = 0.72f),
    showLabel: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            modifier
                .focusOutline(RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            painter = painter,
            contentDescription = if (showLabel) null else label,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
        if (showLabel) {
            Text(
                text = label,
                color = tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun SeekBar(
    uiState: PlayerViewModel.PlayerUiState,
    playbackProgress: State<PlayerViewModel.PlaybackProgress>,
    onPlayerEvent: (PlayerEvent) -> Unit,
    seekBarAnchor: SeekBarAnchor?,
    modifier: Modifier = Modifier,
    onKeepControlsVisible: () -> Unit = {},
) {
    val anchorOwner = remember { Any() }
    DisposableEffect(seekBarAnchor) { onDispose { seekBarAnchor?.release(anchorOwner) } }
    var draggedPosition by remember { mutableStateOf<Float?>(null) }
    var isSeekBarFocused by remember { mutableStateOf(false) }
    val dpadController =
        rememberPlayerSeekBarDpadController(
            onPlayerEvent = onPlayerEvent,
            onKeepControlsVisible = onKeepControlsVisible,
        )
    DisposableEffect(Unit) { onDispose { dpadController.commitIfScrubbing() } }
    val duration = uiState.duration
    val position: () -> Long = {
        when {
            dpadController.isScrubbing -> dpadController.scrubPositionMs
            uiState.isSeeking -> uiState.seekPosition
            else -> playbackProgress.value.currentPosition
        }
    }

    if (uiState.isLiveChannel) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier.weight(1f)
                        .height(6.dp)
                        .padding(start = 8.dp)
                        .background(Color.Red.copy(alpha = 0.8f), RoundedCornerShape(3.dp)),
            )
            LiveBadge()
        }
    } else {
        val seekRange = 0f..duration.toFloat().coerceAtLeast(0f)
        val seekState = remember(seekRange) { SliderState(trackRange = seekRange) }
        SyncSliderValue(seekState) { draggedPosition ?: position().toFloat() }
        val interactionSource = remember { MutableInteractionSource() }
        val seekBarStyle =
            rememberSeekBarVisualStyle(
                isFocused = isSeekBarFocused,
                isSeeking = uiState.isSeeking,
                primaryColor = MaterialTheme.colorScheme.primary,
                onPrimaryColor = MaterialTheme.colorScheme.onPrimary,
            )
        val sliderColors =
            SliderDefaults.colors(
                thumbColor = seekBarStyle.dotColor,
                activeTrackColor = seekBarStyle.activeTrackColor,
                inactiveTrackColor = seekBarStyle.inactiveTrackColor,
            )
        Column(
            modifier =
                modifier.fillMaxWidth().padding(horizontal = 8.dp).onGloballyPositioned {
                    seekBarAnchor?.report(anchorOwner, it.boundsInWindow())
                },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SeekBarTimestampsContainer(
                positionMs = { draggedPosition?.toLong() ?: position() },
                durationMs = duration,
                showRemainingTime = uiState.showRemainingTime,
                onToggleRemainingTime = { onPlayerEvent(PlayerEvent.ToggleRemainingTime) },
            )
            Slider(
                state = seekState,
                onValueChange = { newPosition ->
                    dpadController.cancelForTouchDrag()
                    if (!uiState.isSeeking) {
                        onPlayerEvent(PlayerEvent.OnSeekBarDragStart)
                    }
                    draggedPosition = newPosition
                    onPlayerEvent(PlayerEvent.OnSeekBarValueChange(newPosition.toLong()))
                },
                onValueChangeFinished = {
                    onPlayerEvent(
                        PlayerEvent.OnSeekBarDragFinished(draggedPosition?.toLong() ?: position()),
                    )
                    draggedPosition = null
                },
                interactionSource = interactionSource,
                colors = sliderColors,
                thumb = {
                    if (seekBarStyle.useDotThumb) {
                        TvSeekBarThumb(
                            dotSize = seekBarStyle.dotSize,
                            dotColor = seekBarStyle.dotColor,
                        )
                    } else {
                        SliderDefaults.Thumb(
                            interactionSource = interactionSource,
                            colors = sliderColors,
                        )
                    }
                },
                track = { sliderState ->
                    val trackHeight = seekBarStyle.trackHeight
                    Box(
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            modifier = Modifier.height(trackHeight),
                            thumbTrackGapSize = seekBarStyle.thumbTrackGapSize,
                            colors = sliderColors,
                            drawStopIndicator = null,
                        )
                        Canvas(modifier = Modifier.fillMaxWidth().height(trackHeight)) {
                            if (duration > 0) {
                                val rangeSpan =
                                    (sliderState.trackRange.endInclusive -
                                            sliderState.trackRange.start)
                                        .coerceAtLeast(1f)
                                val progress =
                                    (sliderState.value - sliderState.trackRange.start) / rangeSpan
                                val thumbTrackGapPx = seekBarStyle.thumbTrackGapSize.toPx()
                                val thumbCenterX = progress * size.width
                                val bufferStartX =
                                    (thumbCenterX + thumbTrackGapPx).coerceAtMost(size.width)
                                val bufferedFraction =
                                    (playbackProgress.value.bufferedPosition.toFloat() /
                                            duration.toFloat())
                                        .coerceIn(0f, 1f)
                                val bufferedEndX =
                                    (bufferedFraction * size.width).coerceAtMost(size.width)
                                val h = size.height
                                val cornerR = CornerRadius(h / 2f, h / 2f)
                                if (bufferedEndX > bufferStartX) {
                                    drawRoundRect(
                                        color = seekBarStyle.bufferedTrackColor,
                                        topLeft = Offset(bufferStartX, 0f),
                                        size = Size(bufferedEndX - bufferStartX, h),
                                        cornerRadius = cornerR,
                                    )
                                }
                                val markerRadius = 2.dp.toPx()
                                uiState.chapters.forEach { chapter ->
                                    val x =
                                        (chapter.startPosition.toFloat() / duration.toFloat()) *
                                            size.width
                                    val cx = x.coerceIn(markerRadius, size.width - markerRadius)
                                    val markerColor =
                                        if (cx < thumbCenterX) {
                                            seekBarStyle.activeChapterMarkerColor
                                        } else {
                                            seekBarStyle.inactiveChapterMarkerColor
                                        }
                                    drawCircle(
                                        color = markerColor,
                                        radius = markerRadius,
                                        center = Offset(cx, h / 2),
                                    )
                                }
                            }
                        }
                    }
                },
                modifier =
                    Modifier.fillMaxWidth()
                        .height(24.dp)
                        .onFocusChanged { focusState ->
                            val focused = focusState.isFocused || focusState.hasFocus
                            if (isSeekBarFocused && !focused) {
                                dpadController.commitIfScrubbing()
                            }
                            isSeekBarFocused = focused
                        }
                        .onPreviewKeyEvent { keyEvent ->
                            dpadController.handleKeyEvent(
                                key = keyEvent.key,
                                type = keyEvent.type,
                                currentPositionMs = position(),
                                durationMs = duration,
                                seekBackMs = SeekStep.defaultBack.millis,
                                seekForwardMs = SeekStep.defaultForward.millis,
                                onTogglePlayPause = {
                                    onPlayerEvent(
                                        if (uiState.isPlaying) PlayerEvent.Pause
                                        else PlayerEvent.Play,
                                    )
                                },
                            )
                        },
            )
        }
    }
}

@Composable
private fun SyncSliderValue(state: SliderState, value: () -> Float) {
    state.value = value()
}

@Composable
private fun SeekBarTimestampsContainer(
    positionMs: () -> Long,
    durationMs: Long,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
) {
    SeekBarTimestamps(
        positionMs = positionMs(),
        durationMs = durationMs,
        showRemainingTime = showRemainingTime,
        onToggleRemainingTime = onToggleRemainingTime,
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun TrackPanel(
    uiState: PlayerViewModel.PlayerUiState,
    audioOptions: List<AudioStreamOption>,
    subtitleOptions: List<SubtitleStreamOption>,
    currentAudioIndex: Int,
    currentSubtitleIndex: Int,
    onSelectTrack: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val qualityAvailable = uiState.availableQualities.size > 1 && !uiState.isLiveChannel
    val reasonText =
        if (uiState.playMethod == PlayMethod.TRANSCODE && !qualityAvailable) {
            transcodeReasonText(uiState.transcodeReasons)
        } else {
            null
        }
    val initialFocusRequester = rememberPlayerOverlayInitialFocusRequester("track_panel")
    val targetAudioIndex =
        audioOptions.firstOrNull { it.position == currentAudioIndex }?.position
            ?: audioOptions.firstOrNull()?.position
    val targetSubtitleIndex =
        if (targetAudioIndex == null) {
            subtitleOptions.firstOrNull { it.index == currentSubtitleIndex }?.index
                ?: subtitleOptions.firstOrNull()?.index
        } else null

    PlayerOverlayBackdrop(onDismiss = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier =
                Modifier.focusProperties { canFocus = false }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .playerOverlayInsets()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 560.dp)
                    .heightIn(max = 440.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                PlayerPanelHeader(
                    title = stringResource(R.string.player_tracks_label),
                    onClose = onDismiss,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    TrackColumn(
                        title = stringResource(R.string.player_audio_title),
                        modifier = Modifier.weight(1f),
                    ) {
                        audioOptions.forEach { option ->
                            TrackRow(
                                label = option.displayName,
                                selected = currentAudioIndex == option.position,
                                onClick = {
                                    onSelectTrack(C.TRACK_TYPE_AUDIO, option.position)
                                    onDismiss()
                                },
                                modifier =
                                    if (option.position == targetAudioIndex) {
                                        Modifier.focusRequester(initialFocusRequester)
                                    } else {
                                        Modifier
                                    },
                                secondaryLabel = option.secondaryName,
                            )
                        }
                    }
                    TrackColumn(
                        title = stringResource(R.string.player_subtitle_title),
                        modifier = Modifier.weight(1f),
                    ) {
                        subtitleOptions.forEach { option ->
                            val burnedIn =
                                uiState.burnedInSubtitleIndex != null &&
                                    uiState.burnedInSubtitleIndex == option.index
                            TrackRow(
                                label = option.displayName,
                                selected = currentSubtitleIndex == option.index,
                                onClick = {
                                    onSelectTrack(C.TRACK_TYPE_TEXT, option.index)
                                    onDismiss()
                                },
                                modifier =
                                    if (option.index == targetSubtitleIndex) {
                                        Modifier.focusRequester(initialFocusRequester)
                                    } else {
                                        Modifier
                                    },
                                secondaryLabel =
                                    if (burnedIn) {
                                        stringResource(R.string.player_subtitle_burned_in)
                                    } else {
                                        option.secondaryName
                                    },
                            )
                        }
                    }
                }
                if (reasonText != null) {
                    TranscodeReasonLine(
                        text = reasonText,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun TranscodeReasonLine(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_info),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun QualityPanel(
    options: List<VideoQuality>,
    selected: VideoQuality,
    playMethod: PlayMethod?,
    transcodeReasons: List<TranscodeReason>,
    outputWidth: Int,
    outputHeight: Int,
    sourceWidth: Int?,
    sourceHeight: Int?,
    sourceBitrate: Int?,
    onSelectQuality: (VideoQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    val reasonText =
        if (playMethod == PlayMethod.TRANSCODE) transcodeReasonText(transcodeReasons) else null
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = (options.indexOf(selected) - 2).coerceAtLeast(0),
        )
    val playingText =
        when {
            playMethod == PlayMethod.TRANSCODE &&
                outputWidth > 0 &&
                outputHeight > 0 &&
                sourceWidth != null &&
                sourceHeight != null &&
                sourceWidth > 0 ->
                stringResource(
                    R.string.player_quality_playing_transcoded_fmt,
                    outputWidth,
                    outputHeight,
                    sourceWidth,
                    sourceHeight,
                )

            playMethod != null && playMethod != PlayMethod.TRANSCODE ->
                stringResource(R.string.player_quality_playing_original)

            else -> null
        }

    val initialFocusRequester = rememberPlayerOverlayInitialFocusRequester("quality_panel")
    val targetQuality = options.firstOrNull { it == selected } ?: options.firstOrNull()

    PlayerOverlayBackdrop(onDismiss = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier =
                Modifier.focusProperties { canFocus = false }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .playerOverlayInsets()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp)
                    .heightIn(max = 440.dp),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                PlayerPanelHeader(
                    title = stringResource(R.string.player_quality_title),
                    onClose = onDismiss,
                )
                if (playingText != null) {
                    Text(
                        text = playingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    items(options, key = { it.maxBitrate }) { option ->
                        QualityOptionRow(
                            label = qualityLabel(option),
                            detail =
                                qualitySecondaryLabel(
                                    quality = option,
                                    sourceWidth = sourceWidth,
                                    sourceHeight = sourceHeight,
                                    sourceBitrate = sourceBitrate,
                                ),
                            selected = option == selected,
                            onClick = {
                                onSelectQuality(option)
                                onDismiss()
                            },
                            modifier =
                                if (option == targetQuality) {
                                    Modifier.focusRequester(initialFocusRequester)
                                } else {
                                    Modifier
                                },
                        )
                    }
                }
                if (reasonText != null) {
                    TranscodeReasonLine(
                        text = reasonText,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QualityOptionRow(
    label: String,
    detail: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .focusOutline(RoundedCornerShape(12.dp), focusedScale = 1.02f)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    else Color.Transparent,
                )
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color =
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (!detail.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (selected) {
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun TrackColumn(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

@Composable
private fun TrackRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .focusOutline(RoundedCornerShape(12.dp), focusedScale = 1.02f)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    else Color.Transparent,
                )
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (!secondaryLabel.isNullOrBlank()) {
                Text(
                    text = secondaryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun formatAudioChannels(context: Context, stream: AfinityMediaStream?): String? {
    val channels = stream?.channels
    when (channels) {
        1 -> return context.getString(R.string.audio_channels_mono)
        2 -> return context.getString(R.string.audio_channels_stereo)
    }
    stream?.channelLayout?.let { layout ->
        val base = layout.substringBefore('(').trim()
        if (base.isNotBlank()) {
            return when (base.lowercase()) {
                "mono" -> context.getString(R.string.audio_channels_mono)
                "stereo",
                "downmix" -> context.getString(R.string.audio_channels_stereo)
                else -> base
            }
        }
    }
    return channels?.let { context.getString(R.string.audio_channels_fmt, it) }
}

private fun rawAudioChannels(stream: AfinityMediaStream?): String? {
    val channels = stream?.channels
    when (channels) {
        1 -> return "mono"
        2 -> return "stereo"
    }
    return channels?.let { "${it}ch" }
}

private val parentheticalRegex = Regex("""\(([^)]+)\)""")

private fun extractRegionalHint(displayTitle: String?): String? = displayTitle?.let {
    parentheticalRegex.find(it)?.groupValues?.get(1)?.trim()
}

private fun assertAudioOptions(options: List<AudioStreamOption>): List<AudioStreamOption> {
    val duplicates = options.groupBy { it.displayName }.filter { it.value.size > 1 }.keys
    return options.map { opt ->
        if (opt.displayName !in duplicates) return@map opt
        val hint = extractRegionalHint(opt.stream.displayTitle) ?: return@map opt
        opt.copy(displayName = "${opt.displayName} ($hint)")
    }
}

private fun prettySubtitleCodec(codec: String?): String? =
    when (val value = codec?.lowercase()) {
        null,
        "" -> null
        "subrip",
        "srt",
        "application/x-subrip" -> "SRT"
        "ass",
        "ssa",
        "text/x-ssa",
        "text/x-ass" -> "ASS"
        "webvtt",
        "vtt",
        "text/vtt" -> "VTT"
        "pgssub",
        "pgs",
        "hdmv_pgs_subtitle",
        "application/pgs" -> "PGS"
        "dvdsub",
        "vobsub",
        "dvd_subtitle",
        "application/vobsub" -> "VOBSUB"
        "dvbsub",
        "dvb_subtitle",
        "application/dvbsubs" -> "DVBSUB"
        "mov_text",
        "tx3g",
        "application/x-quicktime-tx3g" -> "TX3G"
        "application/cea-608",
        "application/cea-708" -> "CEA"
        else ->
            value.substringAfterLast('/').removePrefix("x-").takeIf { it.isNotBlank() }?.uppercase()
    }

private data class TrackTagLabels(
    val forced: String,
    val hearingImpaired: String,
    val external: String,
    val original: String,
)

private fun strippedDisplayTitle(stream: AfinityMediaStream?): String? {
    val raw = stream?.displayTitle?.takeIf { it.isNotBlank() } ?: return null
    val noise = buildSet {
        add(stream.language.lowercase())
        stream.language.toLocalizedLanguageName()?.let { add(it.lowercase()) }
        add(stream.codec.lowercase())
        stream.channelLayout?.let { add(it.lowercase()) }
        rawAudioChannels(stream)?.let { add(it.lowercase()) }
        prettySubtitleCodec(stream.codec)?.let { add(it.lowercase()) }
        addAll(listOf("default", "forced", "external", "undefined", "und"))
    }
    return raw.split(" - ")
        .map { it.trim() }
        .filter { it.isNotBlank() && it.lowercase() !in noise }
        .joinToString(" - ")
        .takeIf { it.isNotBlank() }
}

private fun prettyAudioProfile(profile: String?, codec: String): String? {
    val value = profile?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val lower = value.lowercase()
    return when {
        lower.contains("atmos") -> "Atmos"
        lower.contains("dts:x") || lower.contains("dts-x") -> "DTS:X"
        lower == "ma" || lower.contains("dts-hd ma") -> "DTS-HD MA"
        lower == "hra" || lower.contains("dts-hd hra") -> "DTS-HD HR"
        lower == "lc" -> null
        lower == codec.lowercase() -> null
        else -> value
    }
}

private fun trackTitle(
    stream: AfinityMediaStream?,
    formatLabel: String?,
    primaryLabel: String,
): String? {
    val candidate =
        stream?.title?.takeIf { it.isNotBlank() }
            ?: formatLabel?.takeIf { it.isNotBlank() }
            ?: strippedDisplayTitle(stream)
            ?: return null
    val isRedundant =
        candidate.equals(primaryLabel, ignoreCase = true) ||
            candidate.equals(stream?.language, ignoreCase = true) ||
            candidate.equals(primaryLabel.substringBefore(" ["), ignoreCase = true)
    return candidate.takeIf { !isRedundant }
}

private fun subtitleSecondaryLabel(
    stream: AfinityMediaStream?,
    formatLabel: String?,
    formatMimeType: String?,
    primaryLabel: String,
    externalTag: String? = null,
): String? {
    val codec = prettySubtitleCodec(stream?.codec?.takeIf { it.isNotBlank() } ?: formatMimeType)
    val title =
        listOf(stream?.title, formatLabel, stream?.displayTitle)
            .firstNotNullOfOrNull {
                cleanTrackTitle(it, stream, formatMimeType, primaryLabel.substringBefore(" ["))
            }
            ?.takeIf { !it.equals(primaryLabel, ignoreCase = true) }
    return listOfNotNull(title, codec, externalTag?.takeIf { it.isNotBlank() })
        .distinctBy { it.lowercase() }
        .joinToString(" · ")
        .takeIf { it.isNotBlank() }
}

private fun cleanTrackTitle(
    raw: String?,
    stream: AfinityMediaStream?,
    formatMimeType: String?,
    vararg extraNoise: String?,
): String? {
    val value = raw?.replace(placeholderTagRegex, "")?.trim()?.takeIf { it.isNotBlank() }
    if (value == null) return null
    val codec = prettySubtitleCodec(stream?.codec?.takeIf { it.isNotBlank() } ?: formatMimeType)
    val noise = buildSet {
        stream?.let {
            add(it.language.lowercase())
            it.language.toLocalizedLanguageName()?.let { name -> add(name.lowercase()) }
            add(it.codec.lowercase())
            listOfNotNull(
                    it.localizedLanguage,
                    it.localizedExternal,
                    it.localizedForced,
                    it.localizedHearingImpaired,
                    it.localizedOriginal,
                )
                .forEach { tag -> add(tag.lowercase()) }
        }
        extraNoise.filterNotNull().forEach { extra ->
            add(extra.lowercase())
            extra.toLocalizedLanguageName()?.let { add(it.lowercase()) }
        }
        addAll(listOf("default", "forced", "external", "undefined", "und", "unknown"))
    }
    return value
        .split(" - ")
        .map { it.trim() }
        .filter { part ->
            part.isNotBlank() &&
                part.lowercase() !in noise &&
                !isPlaceholderLanguage(part) &&
                (codec == null || prettySubtitleCodec(part) != codec)
        }
        .joinToString(" - ")
        .takeIf { it.isNotBlank() }
}

private val placeholderTagRegex =
    Regex("""\s*\[(?:unk\w*|und|undefined|unknown|n/?a|none)]""", RegexOption.IGNORE_CASE)

private fun isPlaceholderLanguage(code: String): Boolean {
    val value = code.trim().lowercase()
    return value.isEmpty() ||
        value == "und" ||
        value == "undefined" ||
        value == "unknown" ||
        value == "zxx" ||
        value == "mis" ||
        value.startsWith("unk")
}

private fun assertSubtitleOptions(
    options: List<SubtitleStreamOption>,
    trackFmt: String,
): List<SubtitleStreamOption> {
    val duplicates =
        options.filter { !it.isNone }.groupBy { it.displayName }.filter { it.value.size > 1 }.keys

    val disambiguated = options.map { opt ->
        if (opt.isNone || opt.displayName !in duplicates) return@map opt
        if (!opt.secondaryName.isNullOrBlank()) return@map opt
        val fallback = opt.stream?.fileName ?: String.format(trackFmt, opt.index + 1)
        opt.copy(secondaryName = fallback)
    }

    val stillColliding =
        disambiguated
            .filter { !it.isNone }
            .groupBy { it.displayName to it.secondaryName }
            .filter { it.value.size > 1 }
            .keys

    return disambiguated.map { opt ->
        if (opt.isNone || (opt.displayName to opt.secondaryName) !in stillColliding) return@map opt
        val track = String.format(trackFmt, opt.index + 1)
        val secondary =
            listOfNotNull(opt.secondaryName?.takeIf { it.isNotBlank() }, track).joinToString(" · ")
        opt.copy(secondaryName = secondary)
    }
}
