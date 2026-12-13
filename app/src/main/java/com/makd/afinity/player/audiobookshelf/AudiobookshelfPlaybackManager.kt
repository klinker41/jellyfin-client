package com.makd.afinity.player.audiobookshelf

import com.makd.afinity.data.models.audiobook.AudioTrack
import com.makd.afinity.data.models.audiobook.BookChapter
import com.makd.afinity.data.models.music.AfinityTrack
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Singleton
class AudiobookshelfPlaybackManager @Inject constructor() {

    private val _playbackState = MutableStateFlow(AudiobookshelfPlaybackState())
    val playbackState: StateFlow<AudiobookshelfPlaybackState> = _playbackState.asStateFlow()

    private val _currentAudioDecoder = MutableStateFlow("Unknown")
    val currentAudioDecoder: StateFlow<String> = _currentAudioDecoder.asStateFlow()

    fun updateAudioDecoder(decoderName: String, isHardwareAccelerated: Boolean) {
        _currentAudioDecoder.value = if (isHardwareAccelerated) "H/W Dec" else "S/W Dec"
    }

    fun setJellyfinSession(
        session: JellyfinAudiobookSession,
        librarySpeedKey: String? = null,
        playbackSpeed: Float = 1.0f,
    ) {
        _playbackState.update {
            it.copy(
                sessionId = session.sessionId,
                itemId = session.bookId,
                duration = session.tracks.sumOf { it.duration },
                currentTime = 0.0,
                bufferedPosition = 0.0,
                chapters = session.chapters,
                currentChapter = null,
                audioTracks = session.tracks,
                displayTitle = session.title,
                displayAuthor = session.author,
                coverUrl = session.coverUrl,
                jellyfinPartIds = session.partIds,
                playerError = null,
                playbackSpeed = playbackSpeed,
                librarySpeedKey = librarySpeedKey,
                isPodcast = session.isPodcast,
            )
        }
    }

    fun updatePosition(
        currentTime: Double,
        bufferedPosition: Double? = null,
        duration: Double? = null,
    ) {
        _playbackState.update {
            it.copy(
                currentTime = currentTime,
                bufferedPosition = bufferedPosition ?: it.bufferedPosition,
                duration =
                    if (duration != null && duration > 0.0 && it.duration <= 0.0) {
                        duration
                    } else {
                        it.duration
                    },
                currentChapter = findCurrentChapter(it, currentTime),
            )
        }
    }

    fun updatePlayingState(isPlaying: Boolean) {
        _playbackState.update { it.copy(isPlaying = isPlaying) }
    }

    fun updateBufferingState(isBuffering: Boolean) {
        _playbackState.update { it.copy(isBuffering = isBuffering) }
    }

    fun updatePlayerError(message: String?) {
        _playbackState.update { it.copy(playerError = message) }
    }

    fun updatePlaybackSpeed(speed: Float) {
        _playbackState.update { it.copy(playbackSpeed = speed) }
    }

    fun updateDisplayAuthor(sessionId: String, author: String): Boolean =
        updateDisplayMetadata(sessionId = sessionId, author = author)

    fun updateDisplayMetadata(
        sessionId: String,
        title: String? = null,
        author: String? = null,
    ): Boolean {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAuthor = author?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle == null && cleanAuthor == null) return false
        var updated = false
        _playbackState.update { current ->
            if (current.sessionId == sessionId) {
                updated = true
                current.copy(
                    displayTitle = cleanTitle ?: current.displayTitle,
                    displayAuthor = cleanAuthor ?: current.displayAuthor,
                )
            } else {
                updated = false
                current
            }
        }
        return updated
    }

    fun setSleepTimer(endTimeMillis: Long?) {
        _playbackState.update {
            it.copy(
                sleepTimerEndTime = endTimeMillis,
                sleepTimerTargetSeconds = null,
                sleepTimerChapterTarget = null,
            )
        }
    }

    fun setSleepTimerTarget(targetSeconds: Double?, chapterIndex: Int?) {
        _playbackState.update {
            it.copy(
                sleepTimerEndTime = null,
                sleepTimerTargetSeconds = targetSeconds,
                sleepTimerChapterTarget = chapterIndex,
            )
        }
    }

    fun clearSession() {
        _playbackState.update { current ->
            AudiobookshelfPlaybackState(
                itemId = current.itemId,
                displayTitle = current.displayTitle,
                displayAuthor = current.displayAuthor,
                coverUrl = current.coverUrl,
                sleepTimerEndTime = current.sleepTimerEndTime,
            )
        }
    }

    private fun findCurrentChapter(
        state: AudiobookshelfPlaybackState,
        currentTime: Double,
    ): BookChapter? {
        return state.chapters.find { chapter ->
            currentTime >= chapter.start && currentTime < chapter.end
        }
    }
}

data class JellyfinAudiobookSession(
    val sessionId: String,
    val bookId: String,
    val title: String,
    val author: String?,
    val coverUrl: String?,
    val tracks: List<AudioTrack>,
    val chapters: List<BookChapter>,
    val partIds: List<java.util.UUID>,
    val partRuntimeTicks: List<Long>,
    val localUris: List<String?> = emptyList(),
    val libraryId: UUID? = null,
    val isPodcast: Boolean = false,
    val podcastTrack: AfinityTrack? = null,
)

data class AudiobookshelfPlaybackState(
    val sessionId: String? = null,
    val itemId: String? = null,
    val displayTitle: String = "",
    val displayAuthor: String? = null,
    val coverUrl: String? = null,
    val currentTime: Double = 0.0,
    val bufferedPosition: Double = 0.0,
    val duration: Double = 0.0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val librarySpeedKey: String? = null,
    val isPodcast: Boolean = false,
    val chapters: List<BookChapter> = emptyList(),
    val audioTracks: List<AudioTrack> = emptyList(),
    val currentChapter: BookChapter? = null,
    val sleepTimerEndTime: Long? = null,
    val sleepTimerTargetSeconds: Double? = null,
    val sleepTimerChapterTarget: Int? = null,
    val jellyfinPartIds: List<UUID> = emptyList(),
    val playerError: String? = null,
) {
    val currentChapterIndex: Int
        get() = currentChapter?.let { chapter -> chapters.indexOf(chapter) } ?: -1

    val progress: Float
        get() = if (duration > 0) (currentTime / duration).toFloat() else 0f

    val remainingTime: Double
        get() = (duration - currentTime).coerceAtLeast(0.0)

    val hasSleepTimer: Boolean
        get() =
            (sleepTimerEndTime != null && sleepTimerEndTime > System.currentTimeMillis()) ||
                sleepTimerTargetSeconds != null

    val sleepTimerRemainingSeconds: Double?
        get() = sleepTimerTargetSeconds?.let { (it - currentTime).coerceAtLeast(0.0) }
}
