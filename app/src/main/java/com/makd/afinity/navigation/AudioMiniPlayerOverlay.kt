@file:UnstableApi

package com.makd.afinity.navigation

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.cast.CastManager
import com.makd.afinity.player.AudioService
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlaybackManager
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.music.MusicPlaybackManager
import com.makd.afinity.ui.player.AudioMiniPlayerActions
import com.makd.afinity.ui.player.AudioMiniPlayerState
import com.makd.afinity.ui.player.audiobookMiniPlayerProgress
import com.makd.afinity.ui.player.components.PlayerSheetState
import com.makd.afinity.ui.player.musicMiniPlayerProgress
import com.makd.afinity.ui.tv.audio.TvNowPlaying
import com.makd.afinity.ui.tv.audio.rememberTvNowPlaying as rememberCombinedTvNowPlaying
import timber.log.Timber

private class AudioMiniPlayerController(
    val state: AudioMiniPlayerState?,
    val progress: () -> Float,
    val actions: AudioMiniPlayerActions,
)

@Composable
private fun rememberAudioMiniPlayerController(
    audiobookshelfPlaybackManager: AudiobookshelfPlaybackManager,
    musicPlaybackManager: MusicPlaybackManager,
    audiobookshelfPlayer: AudiobookshelfPlayer,
    castManager: CastManager,
    navigator: Navigator,
): AudioMiniPlayerController {
    val context = LocalContext.current
    val audiobookshelfPlaybackState by
        audiobookshelfPlaybackManager.playbackState.collectAsStateWithLifecycle()
    val absSeekBackStep by audiobookshelfPlayer.seekBackStep.collectAsStateWithLifecycle()
    val absSeekForwardStep by audiobookshelfPlayer.seekForwardStep.collectAsStateWithLifecycle()
    val musicPlaybackState by musicPlaybackManager.state.collectAsStateWithLifecycle()
    val activeState by remember {
        derivedStateOf(structuralEqualityPolicy()) {
            val absState = audiobookshelfPlaybackState
            val musicState = musicPlaybackState
            val currentTrack = musicState.currentTrack
            when {
                absState.sessionId != null ->
                    AudioMiniPlayerState.Abs(
                        title = absState.displayTitle,
                        author = absState.displayAuthor,
                        currentChapter = absState.currentChapter,
                        coverUrl = absState.coverUrl,
                        coverImageUrl = absState.coverUrl,
                        isPlaying = absState.isPlaying,
                        isBuffering = absState.isBuffering,
                        seekBackStep = absSeekBackStep,
                        seekForwardStep = absSeekForwardStep,
                    )
                currentTrack != null ->
                    AudioMiniPlayerState.Music(
                        title = currentTrack.name,
                        artist = currentTrack.artist ?: currentTrack.artists.firstOrNull(),
                        coverUrl = currentTrack.images.primary?.toString(),
                        blurHash = currentTrack.images.primaryImageBlurHash,
                        isPlaying = musicState.isPlaying,
                        isBuffering = musicState.isBuffering,
                    )
                else -> null
            }
        }
    }
    val progress: () -> Float = remember {
        {
            val absState = audiobookshelfPlaybackState
            if (absState.sessionId != null) {
                audiobookMiniPlayerProgress(
                    currentChapter = absState.currentChapter,
                    currentTime = absState.currentTime,
                    duration = absState.duration,
                )
            } else {
                val musicState = musicPlaybackState
                musicMiniPlayerProgress(musicState.positionMs, musicState.durationMs)
            }
        }
    }
    val actions =
        remember(
            activeState,
            audiobookshelfPlaybackManager,
            musicPlaybackManager,
            audiobookshelfPlayer,
            castManager,
            navigator,
            context,
        ) {
            AudioMiniPlayerActions(
                onPlayPause = {
                    when (activeState) {
                        is AudioMiniPlayerState.Abs ->
                            if (audiobookshelfPlayer.isPlaying()) audiobookshelfPlayer.pause()
                            else audiobookshelfPlayer.play()
                        is AudioMiniPlayerState.Music ->
                            if (musicPlaybackManager.state.value.isPlaying) {
                                musicPlaybackManager.pause()
                            } else {
                                musicPlaybackManager.play()
                            }
                        null -> Unit
                    }
                },
                onBackward = {
                    when (activeState) {
                        is AudioMiniPlayerState.Abs -> audiobookshelfPlayer.skipBackward()
                        is AudioMiniPlayerState.Music -> musicPlaybackManager.skipToPrevious()
                        null -> Unit
                    }
                },
                onForward = {
                    when (activeState) {
                        is AudioMiniPlayerState.Abs -> audiobookshelfPlayer.skipForward()
                        is AudioMiniPlayerState.Music -> musicPlaybackManager.skipToNext()
                        null -> Unit
                    }
                },
                onStop = {
                    when (activeState) {
                        is AudioMiniPlayerState.Abs -> {
                            Timber.tag("ABS-MiniPlayer")
                                .d("MainNavigation: ABS onStop, pause()+closeSession()")
                            audiobookshelfPlayer.pause()
                            audiobookshelfPlayer.closeSession()
                        }
                        is AudioMiniPlayerState.Music -> {
                            Timber.tag("ABS-MiniPlayer")
                                .d("MainNavigation: Music onStop, stop()+ACTION_STOP")
                            if (castManager.castState.value.isMusicCasting) {
                                castManager.stop()
                            }
                            musicPlaybackManager.stop()
                            context.startService(
                                Intent(context, AudioService::class.java)
                                    .setAction(AudioService.ACTION_STOP),
                            )
                        }
                        null -> Unit
                    }
                },
                onOpen = {
                    when (activeState) {
                        is AudioMiniPlayerState.Abs -> {
                            val absState = audiobookshelfPlaybackManager.playbackState.value
                            val itemId = absState.itemId
                            if (itemId != null) {
                                val source =
                                    if (absState.isPodcast) {
                                        Destination.AUDIOBOOK_SOURCE_PODCAST
                                    } else {
                                        Destination.AUDIOBOOK_SOURCE_JELLYFIN
                                    }
                                navigator.navigate(
                                    AudiobookshelfPlayerKey(
                                        itemId = itemId,
                                        source = source,
                                    ),
                                )
                            }
                        }
                        is AudioMiniPlayerState.Music -> navigator.navigate(MusicPlayerKey)
                        null -> Unit
                    }
                },
            )
        }
    return AudioMiniPlayerController(state = activeState, progress = progress, actions = actions)
}

@Composable
internal fun rememberTvNowPlaying(
    audiobookshelfPlaybackManager: AudiobookshelfPlaybackManager,
    musicPlaybackManager: MusicPlaybackManager,
    audiobookshelfPlayer: AudiobookshelfPlayer,
    castManager: CastManager,
    navigator: Navigator,
): TvNowPlaying? {
    val controller =
        rememberAudioMiniPlayerController(
            audiobookshelfPlaybackManager = audiobookshelfPlaybackManager,
            musicPlaybackManager = musicPlaybackManager,
            audiobookshelfPlayer = audiobookshelfPlayer,
            castManager = castManager,
            navigator = navigator,
        )
    val fromAfinity =
        controller.state?.let {
            TvNowPlaying.FromAfinity(
                state = it,
                actions = controller.actions,
                progress = controller.progress,
            )
        }
    return rememberCombinedTvNowPlaying(fromAfinity = fromAfinity)
}

/** Isolates high-frequency audio playback progress ticks from the root [MainNavigation] layout. */
@Composable
internal fun AudioPlayerSheetOverlay(
    sheet: PlayerSheetState,
    hasMiniPlayer: Boolean,
    audiobookshelfPlaybackManager: AudiobookshelfPlaybackManager,
    musicPlaybackManager: MusicPlaybackManager,
    audiobookshelfPlayer: AudiobookshelfPlayer,
    castManager: CastManager,
    navigator: Navigator,
    onClose: () -> Unit,
) {
    val controller =
        rememberAudioMiniPlayerController(
            audiobookshelfPlaybackManager = audiobookshelfPlaybackManager,
            musicPlaybackManager = musicPlaybackManager,
            audiobookshelfPlayer = audiobookshelfPlayer,
            castManager = castManager,
            navigator = navigator,
        )
    PlayerSheet(
        sheet = sheet,
        isOpen = { navigator.currentKey?.isAudioPlayer() == true },
        miniPlayer = { controller.state.takeIf { hasMiniPlayer } },
        miniPlayerProgress = controller.progress,
        miniPlayerActions = controller.actions,
        onClose = onClose,
    )
}
