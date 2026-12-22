@file:UnstableApi

package com.makd.afinity.navigation

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.cast.CastManager
import com.makd.afinity.player.AudioService
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlaybackManager
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.music.MusicPlaybackManager
import com.makd.afinity.ui.player.AudioMiniPlayer
import com.makd.afinity.ui.player.AudioMiniPlayerActions
import com.makd.afinity.ui.player.AudioMiniPlayerState
import com.makd.afinity.ui.player.audiobookMiniPlayerProgress
import com.makd.afinity.ui.player.musicMiniPlayerProgress
import com.makd.afinity.ui.tv.audio.TvNowPlaying
import timber.log.Timber

@Composable
internal fun rememberTvNowPlaying(
    audiobookshelfPlaybackManager: AudiobookshelfPlaybackManager,
    musicPlaybackManager: MusicPlaybackManager,
    audiobookshelfPlayer: AudiobookshelfPlayer,
    castManager: CastManager,
    navigator: Navigator,
): TvNowPlaying? {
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
    val currentState = activeState ?: return null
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
            currentState,
            audiobookshelfPlaybackManager,
            musicPlaybackManager,
            audiobookshelfPlayer,
            castManager,
            navigator,
            context,
        ) {
            AudioMiniPlayerActions(
                onPlayPause = {
                    when (currentState) {
                        is AudioMiniPlayerState.Abs ->
                            if (audiobookshelfPlayer.isPlaying()) audiobookshelfPlayer.pause()
                            else audiobookshelfPlayer.play()
                        is AudioMiniPlayerState.Music ->
                            if (musicPlaybackManager.state.value.isPlaying) {
                                musicPlaybackManager.pause()
                            } else {
                                musicPlaybackManager.play()
                            }
                    }
                },
                onBackward = {
                    when (currentState) {
                        is AudioMiniPlayerState.Abs -> audiobookshelfPlayer.skipBackward()
                        is AudioMiniPlayerState.Music -> musicPlaybackManager.skipToPrevious()
                    }
                },
                onForward = {
                    when (currentState) {
                        is AudioMiniPlayerState.Abs -> audiobookshelfPlayer.skipForward()
                        is AudioMiniPlayerState.Music -> musicPlaybackManager.skipToNext()
                    }
                },
                onStop = {
                    when (currentState) {
                        is AudioMiniPlayerState.Abs -> {
                            audiobookshelfPlayer.pause()
                            audiobookshelfPlayer.closeSession()
                        }
                        is AudioMiniPlayerState.Music -> {
                            if (castManager.castState.value.isMusicCasting) {
                                castManager.stop()
                            }
                            musicPlaybackManager.stop()
                            context.startService(
                                Intent(context, AudioService::class.java)
                                    .setAction(AudioService.ACTION_STOP),
                            )
                        }
                    }
                },
                onOpen = {
                    when (currentState) {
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
                    }
                },
            )
        }
    return TvNowPlaying(state = currentState, actions = actions, progress = progress)
}

/** Isolates high-frequency audio playback progress ticks from the root [MainNavigation] layout. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.AudioMiniPlayerOverlay(
    visible: Boolean,
    audiobookshelfPlaybackManager: AudiobookshelfPlaybackManager,
    musicPlaybackManager: MusicPlaybackManager,
    audiobookshelfPlayer: AudiobookshelfPlayer,
    castManager: CastManager,
    navigator: Navigator,
    onMeasuredHeightDp: (Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        val audiobookshelfPlaybackState by
            audiobookshelfPlaybackManager.playbackState.collectAsStateWithLifecycle()
        val absSeekBackStep by audiobookshelfPlayer.seekBackStep.collectAsStateWithLifecycle()
        val absSeekForwardStep by audiobookshelfPlayer.seekForwardStep.collectAsStateWithLifecycle()
        val musicPlaybackState by musicPlaybackManager.state.collectAsStateWithLifecycle()
        val miniPlayerState by remember {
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
        val miniPlayerProgress: () -> Float = remember {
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

        val activeMiniPlayerState = miniPlayerState
        if (activeMiniPlayerState != null) {
            val density = LocalDensity.current
            AudioMiniPlayer(
                state = activeMiniPlayerState,
                progress = miniPlayerProgress,
                modifier =
                    Modifier.navigationBarsPadding().onSizeChanged { size ->
                        if (size.height > 0) {
                            onMeasuredHeightDp(with(density) { size.height.toDp() })
                        }
                    },
                animatedVisibilityScope = this@AnimatedVisibility,
                onPlayPauseClick = {
                    when (activeMiniPlayerState) {
                        is AudioMiniPlayerState.Abs ->
                            if (audiobookshelfPlayer.isPlaying()) audiobookshelfPlayer.pause()
                            else audiobookshelfPlayer.play()

                        is AudioMiniPlayerState.Music ->
                            if (musicPlaybackManager.state.value.isPlaying) {
                                musicPlaybackManager.pause()
                            } else {
                                musicPlaybackManager.play()
                            }
                    }
                },
                onBackward = {
                    when (activeMiniPlayerState) {
                        is AudioMiniPlayerState.Abs -> audiobookshelfPlayer.skipBackward()
                        is AudioMiniPlayerState.Music -> musicPlaybackManager.skipToPrevious()
                    }
                },
                onForward = {
                    when (activeMiniPlayerState) {
                        is AudioMiniPlayerState.Abs -> audiobookshelfPlayer.skipForward()
                        is AudioMiniPlayerState.Music -> musicPlaybackManager.skipToNext()
                    }
                },
                onCloseClick = {
                    when (activeMiniPlayerState) {
                        is AudioMiniPlayerState.Abs -> {
                            Timber.tag("ABS-MiniPlayer")
                                .d(
                                    "MainNavigation: ABS onCloseClick — calling pause()+closeSession()",
                                )
                            audiobookshelfPlayer.pause()
                            audiobookshelfPlayer.closeSession()
                        }

                        is AudioMiniPlayerState.Music -> {
                            Timber.tag("ABS-MiniPlayer")
                                .d(
                                    "MainNavigation: Music onCloseClick — calling stop()+ACTION_STOP",
                                )
                            if (castManager.castState.value.isMusicCasting) {
                                castManager.stop()
                            }
                            musicPlaybackManager.stop()
                            context.startService(
                                Intent(context, AudioService::class.java)
                                    .setAction(AudioService.ACTION_STOP),
                            )
                        }
                    }
                },
                onClick = {
                    when (activeMiniPlayerState) {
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
                    }
                },
            )
        }
    }
}
