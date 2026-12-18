package com.makd.afinity.ui.audiobookshelf.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.R
import com.makd.afinity.cast.CastEvent
import com.makd.afinity.cast.CastManager
import com.makd.afinity.cast.MAX_CAST_SPEED
import com.makd.afinity.cast.MIN_CAST_SPEED
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.player.PlaybackStats
import com.makd.afinity.data.models.player.SeekStep
import com.makd.afinity.navigation.AudiobookshelfPlayerKey
import com.makd.afinity.navigation.Destination
import com.makd.afinity.player.ContinueListeningQueue
import com.makd.afinity.player.ContinueListeningQueueItem
import com.makd.afinity.player.audiobook.AudiobookNotFoundException
import com.makd.afinity.player.audiobook.JellyfinAudiobookStarter
import com.makd.afinity.player.audiobookshelf.AudiobookPlayerSettings
import com.makd.afinity.player.audiobookshelf.AudiobookshelfEqualizerManager
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlaybackManager
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.audiobookshelf.AudiobookshelfSkipSilenceManager
import com.makd.afinity.player.common.EqualizerPreset
import com.makd.afinity.player.podcast.JellyfinPodcastStarter
import com.makd.afinity.player.podcast.PodcastNotFoundException
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltViewModel(assistedFactory = AudiobookshelfPlayerViewModel.Factory::class)
class AudiobookshelfPlayerViewModel
@OptIn(UnstableApi::class)
@AssistedInject
constructor(
    @param:ApplicationContext private val context: Context,
    private val audiobookshelfPlayer: AudiobookshelfPlayer,
    val playbackManager: AudiobookshelfPlaybackManager,
    private val equalizerManager: AudiobookshelfEqualizerManager,
    private val skipSilenceManager: AudiobookshelfSkipSilenceManager,
    val castManager: CastManager,
    private val jellyfinAudiobookStarter: JellyfinAudiobookStarter,
    private val jellyfinPodcastStarter: JellyfinPodcastStarter,
    private val sessionManager: SessionManager,
    private val playerSettings: AudiobookPlayerSettings,
    private val continueListeningQueue: ContinueListeningQueue,
    @param:Assisted private val navKey: AudiobookshelfPlayerKey,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(navKey: AudiobookshelfPlayerKey): AudiobookshelfPlayerViewModel
    }

    private val itemId: String = navKey.itemId
    private val startPosition: Double? = navKey.startPosition
    private val source: String? = navKey.source
    private val autoPlay: Boolean = navKey.autoPlay

    private val _uiState = MutableStateFlow(AudiobookshelfPlayerUiState())
    val uiState: StateFlow<AudiobookshelfPlayerUiState> = _uiState.asStateFlow()

    val playbackState = playbackManager.playbackState
    val isContinueListeningAdvancing: StateFlow<Boolean> = continueListeningQueue.isAdvancing
    val continueListeningUpcoming: StateFlow<List<ContinueListeningQueueItem>> =
        continueListeningQueue.upcomingItems
    val equalizerState = equalizerManager.state
    val skipSilenceEnabled = skipSilenceManager.isEnabled
    val seekBackStep: StateFlow<SeekStep> = playerSettings.seekBack
    val seekForwardStep: StateFlow<SeekStep> = playerSettings.seekForward
    val smartRewindEnabled: StateFlow<Boolean> = playerSettings.smartRewind
    val shakeToExtendEnabled: StateFlow<Boolean> = playerSettings.shakeToExtend

    val isAbsCasting: StateFlow<Boolean> =
        castManager.castState
            .map { it.isAbsCasting }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        startPlayback()
        observePlayerErrors()
        observeCastEvents()
    }

    private fun observePlayerErrors() {
        viewModelScope.launch {
            playbackManager.playbackState.collect { state ->
                val error = state.playerError ?: return@collect
                _uiState.value = _uiState.value.copy(error = error)
                playbackManager.updatePlayerError(null)
            }
        }
    }

    private fun observeCastEvents() {
        viewModelScope.launch {
            castManager.castEvents.collect { event ->
                when (event) {
                    is CastEvent.Connected -> {
                        val state = playbackManager.playbackState.value
                        val sessionId = state.sessionId
                        if (
                            sessionId != null &&
                                !sessionId.startsWith("local_") &&
                                !isAbsCasting.value
                        ) {
                            castCurrentSession()
                        }
                    }
                    is CastEvent.AbsCastDisconnected -> {
                        audiobookshelfPlayer.restorePlaybackSpeed()
                        audiobookshelfPlayer.seekToPosition(event.lastPositionSeconds)
                        audiobookshelfPlayer.play()
                    }
                    else -> {}
                }
            }
        }
    }

    fun castCurrentSession() {
        val state = playbackManager.playbackState.value
        val sessionId = state.sessionId ?: return
        if (sessionId.startsWith("local_")) return
        val tracks = state.audioTracks
        if (tracks.isEmpty()) return
        val token = sessionManager.getCurrentApiClient()?.accessToken ?: return

        castManager.loadAbsSession(
            tracks = tracks,
            startGlobalTimeSeconds = state.currentTime,
            displayTitle = state.displayTitle,
            author = state.displayAuthor,
            coverUrl = state.coverUrl,
            baseUrl = "",
            token = token,
            playbackSpeed = state.playbackSpeed,
            tokenParam = "api_key",
        )
        playbackManager.updatePlaybackSpeed(
            state.playbackSpeed.coerceIn(MIN_CAST_SPEED, MAX_CAST_SPEED),
        )
        audiobookshelfPlayer.pause()
    }

    @UnstableApi
    private fun startPlayback() {
        val currentState = playbackManager.playbackState.value
        if (castManager.castState.value.isAbsCasting) {
            if (
                autoPlay && currentState.itemId == itemId && !castManager.castState.value.isPlaying
            ) {
                castManager.play()
            }
            return
        }
        if (currentState.sessionId != null && currentState.itemId == itemId) {
            Timber.d("Resuming existing playback session for item: $itemId")
            if (startPosition != null) {
                audiobookshelfPlayer.seekToPosition(startPosition)
            }
            if (autoPlay && !audiobookshelfPlayer.isPlaying()) {
                audiobookshelfPlayer.play()
            }
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            val result = runCatching {
                UUID.fromString(itemId)
            }
                .fold(
                    onSuccess = { uuid ->
                        if (source == Destination.AUDIOBOOK_SOURCE_PODCAST) {
                            jellyfinPodcastStarter.start(uuid, startPosition)
                        } else {
                            jellyfinAudiobookStarter.start(uuid, startPosition)
                        }
                    },
                    onFailure = { Result.failure(it) },
                )
            result.fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                    Timber.d("Started playback session for item: $itemId")
                },
                onFailure = { error ->
                    val message =
                        when (error) {
                            is AudiobookNotFoundException,
                            is PodcastNotFoundException ->
                                context.getString(R.string.item_error_not_found)
                            else -> error.message
                        }
                    _uiState.value = _uiState.value.copy(isLoading = false, error = message)
                    Timber.e(error, "Failed to start playback session")
                },
            )
        }
    }

    fun togglePlayPause() {
        if (isAbsCasting.value) {
            if (castManager.castState.value.isPlaying) castManager.pause() else castManager.play()
        } else if (audiobookshelfPlayer.isPlaying()) {
            audiobookshelfPlayer.pause()
        } else {
            audiobookshelfPlayer.play()
        }
    }

    fun seekTo(positionSeconds: Double) {
        if (isAbsCasting.value) {
            castManager.seekAbsGlobalPosition((positionSeconds * 1000).toLong())
        } else {
            audiobookshelfPlayer.seekToPosition(positionSeconds)
        }
    }

    fun skipForward() {
        val step = seekForwardStep.value
        if (isAbsCasting.value) {
            val newPos =
                (castManager.castState.value.currentPosition + step.millis).coerceAtMost(
                    (playbackManager.playbackState.value.duration * 1000).toLong(),
                )
            castManager.seekAbsGlobalPosition(newPos)
        } else {
            audiobookshelfPlayer.skipForward(step.seconds)
        }
    }

    fun skipBackward() {
        val step = seekBackStep.value
        if (isAbsCasting.value) {
            val newPos =
                (castManager.castState.value.currentPosition - step.millis).coerceAtLeast(0L)
            castManager.seekAbsGlobalPosition(newPos)
        } else {
            audiobookshelfPlayer.skipBackward(step.seconds)
        }
    }

    fun cycleSeekBackStep() {
        playerSettings.setSeekBack(nextSeekStep(seekBackStep.value))
    }

    fun cycleSeekForwardStep() {
        playerSettings.setSeekForward(nextSeekStep(seekForwardStep.value))
    }

    private fun nextSeekStep(step: SeekStep): SeekStep =
        SeekStep.entries[(step.ordinal + 1) % SeekStep.entries.size]

    fun setSmartRewind(enabled: Boolean) {
        playerSettings.setSmartRewind(enabled)
    }

    fun setShakeToExtend(enabled: Boolean) {
        playerSettings.setShakeToExtend(enabled)
    }

    fun seekToChapter(chapterIndex: Int) {
        if (isAbsCasting.value) {
            val chapter =
                playbackManager.playbackState.value.chapters.getOrNull(chapterIndex) ?: return
            castManager.seekAbsGlobalPosition((chapter.start * 1000).toLong())
        } else {
            audiobookshelfPlayer.seekToChapter(chapterIndex)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        audiobookshelfPlayer.setPlaybackSpeed(speed)
    }

    fun setSleepTimer(minutes: Int) {
        audiobookshelfPlayer.setSleepTimer(minutes)
    }

    fun setChapterSleepTimer(extraChapters: Int) {
        audiobookshelfPlayer.setChapterSleepTimer(extraChapters)
    }

    fun cancelSleepTimer() {
        audiobookshelfPlayer.cancelSleepTimer()
    }

    fun adjustSleepTimer(deltaMinutes: Int) {
        audiobookshelfPlayer.adjustSleepTimer(deltaMinutes)
    }

    fun adjustChapterSleepTimer(delta: Int) {
        audiobookshelfPlayer.adjustChapterSleepTimer(delta)
    }

    fun setEqEnabled(enabled: Boolean) = equalizerManager.setEnabled(enabled)

    fun applyEqPreset(preset: EqualizerPreset) = equalizerManager.applyPreset(preset)

    fun setEqBandGain(index: Int, gainDb: Int) = equalizerManager.setBandGain(index, gainDb)

    fun setVolumeBoost(db: Int) = equalizerManager.setVolumeBoost(db)

    @OptIn(UnstableApi::class)
    fun setSkipSilence(enabled: Boolean) = skipSilenceManager.setEnabled(enabled)

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    override fun onCleared() {
        statsPollingJob?.cancel()
    }

    private var statsPollingJob: kotlinx.coroutines.Job? = null

    fun togglePlaybackStats() {
        val willShow = !_uiState.value.showPlaybackStats
        _uiState.value = _uiState.value.copy(showPlaybackStats = willShow)
        if (willShow) {
            startStatsPolling()
        } else {
            statsPollingJob?.cancel()
        }
    }

    private fun startStatsPolling() {
        statsPollingJob?.cancel()
        statsPollingJob = viewModelScope.launch {
            while (true) {
                if (_uiState.value.showPlaybackStats) {
                    _uiState.value =
                        _uiState.value.copy(playbackStats = audiobookshelfPlayer.getPlaybackStats())
                }
                delay(1.seconds)
            }
        }
    }

    fun stopPlayback() {
        audiobookshelfPlayer.pause()
        audiobookshelfPlayer.closeSession()
    }

    fun playContinueListeningItem(index: Int) {
        continueListeningQueue.requestJumpToUpcoming(index)
    }

    fun moveContinueListeningItem(from: Int, to: Int) {
        continueListeningQueue.moveUpcoming(from, to)
    }

    fun removeContinueListeningItem(index: Int) {
        continueListeningQueue.removeUpcomingAt(index)
    }

    fun clearContinueListeningQueue() {
        continueListeningQueue.clearUpcoming()
    }
}

data class AudiobookshelfPlayerUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val showPlaybackStats: Boolean = false,
    val playbackStats: PlaybackStats = PlaybackStats(),
)
