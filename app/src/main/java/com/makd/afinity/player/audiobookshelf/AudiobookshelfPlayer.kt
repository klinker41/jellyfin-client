package com.makd.afinity.player.audiobookshelf

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.core.net.toUri
import androidx.media3.common.C.TRACK_TYPE_AUDIO
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.makd.afinity.R
import com.makd.afinity.cast.CastManager
import com.makd.afinity.data.image.ImageUrlResolver
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.audiobook.AudioTrack
import com.makd.afinity.data.models.player.PlaybackStats
import com.makd.afinity.data.models.player.SeekStep
import com.makd.afinity.player.ContinueListeningQueue
import com.makd.afinity.player.LibraryPlaybackSpeedStore
import com.makd.afinity.player.audiobook.JellyfinAudiobookReporter
import com.makd.afinity.player.music.MusicPlaybackManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber

private const val SLEEP_FADE_MS = 60_000L
private const val SLEEP_FADE_MIN_VOLUME = 0.1f
private const val SHAKE_AFTER_SLEEP_MS = 2 * 60_000L
private const val MIN_SLEEP_REMAINING_MS = 60_000L
private const val MIN_SMART_REWIND_SECONDS = 1.0

private fun smartRewindSeconds(pausedMs: Long): Int =
    when {
        pausedMs < 10_000L -> 0
        pausedMs < 60_000L -> 3
        pausedMs < 5 * 60_000L -> 10
        pausedMs < 30 * 60_000L -> 20
        else -> 30
    }

@Singleton
class AudiobookshelfPlayer
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val playbackManager: AudiobookshelfPlaybackManager,
    private val sessionManager: SessionManager,
    private val musicPlaybackManager: MusicPlaybackManager,
    private val castManager: dagger.Lazy<CastManager>,
    private val jellyfinReporter: JellyfinAudiobookReporter,
    private val libraryPlaybackSpeedStore: LibraryPlaybackSpeedStore,
    private val continueListeningQueue: ContinueListeningQueue,
    private val settings: AudiobookPlayerSettings,
    private val imageUrlResolver: ImageUrlResolver,
) {
    private var mediaController: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    data class PreparedSession(
        val mediaItems: List<MediaItem>,
        val startIndex: Int,
        val startPositionMs: Long,
        val playbackSpeed: Float = LibraryPlaybackSpeedStore.DEFAULT_SPEED,
    )

    private sealed interface SleepTimerKind {
        data class Minutes(val minutes: Int) : SleepTimerKind

        data object Chapter : SleepTimerKind
    }

    private class PauseMark(val sessionId: String, val at: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sleepTimerJob: Job? = null
    private var activeSleepTimer: SleepTimerKind? = null
    private var firedSleepTimer: SleepTimerKind? = null
    private var sleepRemainingMs = 0L
    private var shakeWindowJob: Job? = null
    private var fadeBaseVolume: Float? = null

    private data class PendingMetadataUpdate(
        val sessionId: String,
        val title: String? = null,
        val author: String? = null,
    )

    private var lastPause: PauseMark? = null
    private var rewoundPause: PauseMark? = null
    private val pendingMetadataUpdate = AtomicReference<PendingMetadataUpdate?>(null)
    private val shakeDetector = ShakeDetector(context) { onShake() }
    private val shakeWakeLock =
        context
            .getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AFinity:SleepTimerShake")
            ?.apply { setReferenceCounted(false) }

    val seekBackStep: StateFlow<SeekStep> = settings.seekBack
    val seekForwardStep: StateFlow<SeekStep> = settings.seekForward

    init {
        scope.launch {
            var previousSessionKey: String? = null
            sessionManager.currentSession.collect { session ->
                val newKey = session?.let { "${it.serverId}/${it.userId}" }
                if (previousSessionKey != null && newKey != previousSessionKey) {
                    if (playbackManager.playbackState.value.sessionId != null) {
                        Timber.d("Jellyfin session changed, closing Audiobookshelf playback")
                        closeSession()
                    }
                }
                previousSessionKey = newKey
            }
        }

        scope.launch {
            playbackManager.playbackState
                .map { state -> state.sessionId to state.isPlaying }
                .distinctUntilChanged()
                .collect { (sessionId, playing) ->
                    val now = SystemClock.elapsedRealtime()
                    lastPause =
                        if (sessionId != null && !playing) PauseMark(sessionId, now) else null
                }
        }
    }

    @VisibleForTesting
    @UnstableApi
    internal suspend fun getConnectedController(): MediaController? {
        if (mediaController != null) {
            return mediaController
        }

        val sessionToken =
            SessionToken(
                context,
                ComponentName(context, com.makd.afinity.player.AudioService::class.java),
            )

        val future =
            controllerFuture
                ?: MediaController.Builder(context, sessionToken).buildAsync().also {
                    controllerFuture = it
                }

        return try {
            mediaController = future.await()
            mediaController
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to connect to AudioService")
            if (controllerFuture === future) controllerFuture = null
            null
        }
    }

    @VisibleForTesting internal fun activeController(): MediaController? = mediaController

    @UnstableApi
    fun loadJellyfinSession(session: JellyfinAudiobookSession, startPosition: Double) {
        scope.launch {
            if (session.isPodcast) {
                continueListeningQueue.clearIfDifferentPodcast(session.bookId)
            } else {
                continueListeningQueue.clearIfDifferentAudiobook(session.bookId)
            }
            if (playbackManager.playbackState.value.sessionId != null) {
                closeSession(stopService = false, clearState = false)
            }
            musicPlaybackManager.updateTrack(null)
            context.startService(
                Intent(context, com.makd.afinity.player.AudioService::class.java)
                    .setAction(com.makd.afinity.player.AudioService.ACTION_ENGINE_ABS),
            )
            val controller = getConnectedController()
            if (controller == null) {
                playbackManager.clearSession()
                return@launch
            }
            controller.stop()
            controller.clearMediaItems()
            val prepared = prepareJellyfinSession(session, startPosition)
            controller.setMediaItems(
                prepared.mediaItems,
                prepared.startIndex,
                prepared.startPositionMs,
            )
            controller.setPlaybackSpeed(prepared.playbackSpeed)
            controller.prepare()
            controller.play()
        }
    }

    suspend fun prepareJellyfinSession(
        session: JellyfinAudiobookSession,
        startPosition: Double,
    ): PreparedSession {
        val pending =
            pendingMetadataUpdate
                .getAndUpdate { existing ->
                    if (existing?.sessionId == session.sessionId) null else existing
                }
                ?.takeIf { it.sessionId == session.sessionId }
        val resolvedTitle = pending?.title ?: session.title
        val resolvedAuthor = pending?.author ?: session.author
        val resolvedPodcastTrack =
            session.podcastTrack?.let { track ->
                track.copy(
                    name = pending?.title ?: track.name,
                    album = pending?.author ?: track.album,
                )
            }
        val resolvedSession =
            if (resolvedTitle != session.title || resolvedAuthor != session.author) {
                session.copy(
                    title = resolvedTitle,
                    author = resolvedAuthor,
                    podcastTrack = resolvedPodcastTrack,
                )
            } else {
                session
            }
        val speedKey =
            if (resolvedSession.isPodcast) {
                LibraryPlaybackSpeedStore.jellyfinPodcastKey(resolvedSession.libraryId)
            } else {
                LibraryPlaybackSpeedStore.jellyfinAudiobookKey(resolvedSession.libraryId)
            }
        val savedSpeed = libraryPlaybackSpeedStore.getSpeed(speedKey)
        playbackManager.setJellyfinSession(
            session = resolvedSession,
            librarySpeedKey = speedKey,
            playbackSpeed = savedSpeed,
        )
        val latePending =
            pendingMetadataUpdate
                .getAndUpdate { existing ->
                    if (existing?.sessionId == resolvedSession.sessionId) null else existing
                }
                ?.takeIf { it.sessionId == resolvedSession.sessionId }
        if (latePending != null) {
            playbackManager.updateDisplayMetadata(
                sessionId = resolvedSession.sessionId,
                title = latePending.title,
                author = latePending.author,
            )
        }
        val liveState =
            playbackManager.playbackState.value.takeIf { it.sessionId == resolvedSession.sessionId }
        val effectiveTitle =
            liveState?.displayTitle?.takeIf { it.isNotBlank() } ?: resolvedSession.title
        val effectiveAuthor = liveState?.displayAuthor ?: resolvedSession.author
        val effectivePodcastTrack =
            resolvedSession.podcastTrack?.let { track ->
                track.copy(
                    name = effectiveTitle,
                    album = effectiveAuthor ?: track.album,
                )
            }
        val effectiveSession =
            if (
                effectiveTitle != resolvedSession.title || effectiveAuthor != resolvedSession.author
            ) {
                resolvedSession.copy(
                    title = effectiveTitle,
                    author = effectiveAuthor,
                    podcastTrack = effectivePodcastTrack,
                )
            } else {
                resolvedSession
            }
        val artUri = imageUrlResolver.resolveNow(effectiveSession.coverUrl)?.toUri()
        val mediaItems =
            effectiveSession.tracks.mapIndexed { index, track ->
                MediaItem.Builder()
                    .setUri(effectiveSession.localUris.getOrNull(index) ?: track.contentUrl)
                    .setMediaId(index.toString())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(effectiveTitle)
                            .setArtist(effectiveAuthor ?: "")
                            .setArtworkUri(artUri)
                            .build(),
                    )
                    .build()
            }
        val (startIndex, startOffsetMs) =
            if (startPosition > 0) {
                playbackManager.updatePosition(startPosition)
                locate(effectiveSession.tracks, startPosition)
            } else {
                0 to 0L
            }
        jellyfinReporter.begin(effectiveSession, startIndex)
        return PreparedSession(mediaItems, startIndex, startOffsetMs, playbackSpeed = savedSpeed)
    }

    fun updateSessionAuthor(sessionId: String, author: String) {
        updateSessionMetadata(sessionId = sessionId, author = author)
    }

    fun updateSessionMetadata(
        sessionId: String,
        title: String? = null,
        author: String? = null,
    ) {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAuthor = author?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle == null && cleanAuthor == null) return
        val update = pendingMetadataUpdate.updateAndGet { existing ->
            if (existing?.sessionId == sessionId) {
                PendingMetadataUpdate(
                    sessionId = sessionId,
                    title = cleanTitle ?: existing.title,
                    author = cleanAuthor ?: existing.author,
                )
            } else {
                PendingMetadataUpdate(
                    sessionId = sessionId,
                    title = cleanTitle,
                    author = cleanAuthor,
                )
            }
        }
        if (playbackManager.updateDisplayMetadata(sessionId, cleanTitle, cleanAuthor)) {
            pendingMetadataUpdate.compareAndSet(update, null)
            scope.launch {
                if (playbackManager.playbackState.value.sessionId == sessionId) {
                    jellyfinReporter.updatePodcastTrackMetadata(sessionId, cleanTitle, cleanAuthor)
                    updateControllerMetadata(cleanTitle, cleanAuthor)
                }
            }
        }
    }

    private fun updateControllerMetadata(title: String?, author: String?) {
        val controller = activeController() ?: return
        if (!controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return
        for (index in 0 until controller.mediaItemCount) {
            val item = controller.getMediaItemAt(index)
            val meta = item.mediaMetadata
            val titleChanged = title != null && meta.title?.toString() != title
            val authorChanged = author != null && meta.artist?.toString() != author
            if (!titleChanged && !authorChanged) continue
            val builder = meta.buildUpon()
            if (titleChanged) builder.setTitle(title)
            if (authorChanged) builder.setArtist(author)
            val updated = item.buildUpon().setMediaMetadata(builder.build()).build()
            controller.replaceMediaItem(index, updated)
        }
    }

    @UnstableApi suspend fun connectController(): Boolean = getConnectedController() != null

    private fun locate(tracks: List<AudioTrack>, positionSeconds: Double): Pair<Int, Long> {
        var accumulatedDuration = 0.0
        for ((index, track) in tracks.withIndex()) {
            if (
                positionSeconds < accumulatedDuration + track.duration || index == tracks.lastIndex
            ) {
                val posInTrack = (positionSeconds - accumulatedDuration).coerceAtLeast(0.0)
                return index to (posInTrack * 1000).toLong()
            }
            accumulatedDuration += track.duration
        }
        return 0 to 0L
    }

    fun play() {
        val controller = mediaController ?: return
        if (controller.playbackState == Player.STATE_IDLE || controller.playerError != null) {
            controller.prepare()
        }
        controller.play()
    }

    fun pause() = mediaController?.pause()

    fun isPlaying(): Boolean = mediaController?.isPlaying == true

    @OptIn(UnstableApi::class)
    fun getPlaybackStats(): PlaybackStats {
        val controller =
            mediaController ?: return PlaybackStats(playerType = "ABS Service (Initializing)")

        var audioFormat: Format? = null
        for (group in controller.currentTracks.groups) {
            if (group.type == TRACK_TYPE_AUDIO && group.isSelected) {
                audioFormat = group.mediaTrackGroup.getFormat(0)
                break
            }
        }

        val bufferSeconds = (controller.totalBufferedDuration / 1000L).coerceAtLeast(0)
        val bitrateKbps = (audioFormat?.bitrate ?: 0) / 1000f

        val isLocal = playbackManager.playbackState.value.sessionId?.startsWith("local_") == true
        val playMethod =
            if (isLocal) context.getString(R.string.playback_stats_value_direct_play_local)
            else context.getString(R.string.playback_stats_value_direct_play)

        return PlaybackStats(
            playerType = "ExoPlayer (Audiobook Service)",
            playMethod = playMethod,
            videoResolution = "0x0",
            audioCodec = PlaybackStats.friendlyCodecName(audioFormat?.sampleMimeType),
            audioChannels = audioFormat?.channelCount ?: 0,
            audioSampleRate = audioFormat?.sampleRate ?: 0,
            bufferHealth =
                context.resources.getQuantityString(
                    R.plurals.playback_stats_value_seconds_fmt,
                    bufferSeconds.toInt(),
                    bufferSeconds,
                ),
            audioBitrate =
                if (bitrateKbps > 0) String.format(Locale.US, "%.0f kbps", bitrateKbps) else "",
            hwDec = playbackManager.currentAudioDecoder.value,
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        val cast = castManager.get()
        val applied =
            if (cast.castState.value.isAbsCasting) {
                cast.setPlaybackSpeed(speed)
            } else {
                val clamped =
                    speed.coerceIn(
                        LibraryPlaybackSpeedStore.MIN_SPEED,
                        LibraryPlaybackSpeedStore.MAX_SPEED,
                    )
                mediaController?.setPlaybackSpeed(clamped)
                clamped
            }
        playbackManager.updatePlaybackSpeed(applied)
        playbackManager.playbackState.value.librarySpeedKey?.let { key ->
            libraryPlaybackSpeedStore.saveSpeed(key, applied)
        }
    }

    fun restorePlaybackSpeed() {
        val key = playbackManager.playbackState.value.librarySpeedKey ?: return
        scope.launch {
            val savedSpeed = libraryPlaybackSpeedStore.getSpeed(key)
            if (playbackManager.playbackState.value.librarySpeedKey != key) return@launch
            mediaController?.setPlaybackSpeed(savedSpeed)
            playbackManager.updatePlaybackSpeed(savedSpeed)
        }
    }

    fun seekToPosition(positionSeconds: Double): Boolean {
        val controller = mediaController ?: return false
        val audioTracks = playbackManager.playbackState.value.audioTracks
        if (audioTracks.isEmpty()) return false

        playbackManager.updatePosition(positionSeconds)

        val (index, offsetMs) = locate(audioTracks, positionSeconds)
        controller.seekTo(index, offsetMs)
        return true
    }

    fun seekOn(player: Player, positionSeconds: Double) {
        val tracks = playbackManager.playbackState.value.audioTracks
        if (tracks.isEmpty()) return
        playbackManager.updatePosition(positionSeconds)
        val (index, offsetMs) = locate(tracks, positionSeconds)
        player.seekTo(index, offsetMs)
    }

    fun seekToChapter(chapterIndex: Int) {
        val state = playbackManager.playbackState.value
        if (chapterIndex !in state.chapters.indices) return
        seekToPosition(state.chapters[chapterIndex].start)
    }

    fun skipForward(seconds: Int = settings.seekForward.value.seconds): Boolean {
        val current = playbackManager.playbackState.value.currentTime
        return seekToPosition(current + seconds)
    }

    fun skipBackward(seconds: Int = settings.seekBack.value.seconds): Boolean {
        val current = playbackManager.playbackState.value.currentTime
        return seekToPosition((current - seconds).coerceAtLeast(0.0))
    }

    fun applySmartRewind(player: Player) {
        if (!settings.smartRewind.value) return
        val pause = lastPause ?: return
        if (pause === rewoundPause) return
        val state = playbackManager.playbackState.value
        if (state.sessionId != pause.sessionId) return
        if (castManager.get().castState.value.isAbsCasting) return
        val rewind = smartRewindSeconds(SystemClock.elapsedRealtime() - pause.at)
        if (rewind <= 0) return
        val tracks = state.audioTracks
        val index = player.currentMediaItemIndex
        if (tracks.isEmpty() || index !in tracks.indices) return
        val current = tracks.take(index).sumOf { it.duration } + player.currentPosition / 1000.0
        val floor = state.chapters.lastOrNull { it.start <= current }?.start ?: 0.0
        val target = (current - rewind).coerceAtLeast(floor)
        if (current - target < MIN_SMART_REWIND_SECONDS) return
        rewoundPause = pause
        val (trackIndex, offsetMs) = locate(tracks, target)
        playbackManager.updatePosition(target)
        player.seekTo(trackIndex, offsetMs)
        Timber.d("Smart rewind: ${current - target}s after pausing")
    }

    fun onExternalSeek() {
        rewoundPause = lastPause
    }

    fun setSleepTimer(durationMinutes: Int) {
        if (durationMinutes <= 0) {
            stopSleepTimer()
            return
        }
        startDurationTimer(durationMinutes)
    }

    fun adjustSleepTimer(deltaMinutes: Int) {
        if (activeSleepTimer !is SleepTimerKind.Minutes) return
        sleepRemainingMs =
            (sleepRemainingMs + deltaMinutes * 60_000L).coerceAtLeast(MIN_SLEEP_REMAINING_MS)
        playbackManager.setSleepTimer(System.currentTimeMillis() + sleepRemainingMs)
        if (sleepRemainingMs > SLEEP_FADE_MS) restoreSleepFade()
        updateShakeListening()
    }

    private fun startDurationTimer(minutes: Int) {
        stopSleepTimer()
        activeSleepTimer = SleepTimerKind.Minutes(minutes)
        sleepRemainingMs = minutes * 60_000L
        playbackManager.setSleepTimer(System.currentTimeMillis() + sleepRemainingMs)

        sleepTimerJob = scope.launch {
            var lastTick = SystemClock.elapsedRealtime()
            while (true) {
                delay(sleepRemainingMs.coerceIn(1L, 1_000L).milliseconds)
                val now = SystemClock.elapsedRealtime()
                val playing = isPlayingForSleepTimer()
                if (playing) sleepRemainingMs -= now - lastTick
                lastTick = now
                if (sleepRemainingMs <= 0L) break
                if (!playing) {
                    playbackManager.setSleepTimer(System.currentTimeMillis() + sleepRemainingMs)
                }
                updateSleepFade(sleepRemainingMs, playing)
                updateShakeListening()
            }
            onSleepTimerFired()
        }
    }

    private fun isPlayingForSleepTimer(): Boolean {
        val cast = castManager.get().castState.value
        return if (cast.isAbsCasting) cast.isPlaying
        else playbackManager.playbackState.value.isPlaying
    }

    fun setChapterSleepTimer(extraChapters: Int = 0) {
        stopSleepTimer()
        val state = playbackManager.playbackState.value
        val chapters = state.chapters

        val targetSeconds: Double
        val chapterIndex: Int?

        if (chapters.isEmpty()) {
            if (state.duration <= 0.0) return
            targetSeconds = state.duration
            chapterIndex = null
        } else {
            val currentIndex = state.currentChapterIndex.takeIf { it >= 0 } ?: 0
            val index = (currentIndex + extraChapters).coerceIn(chapters.indices)
            targetSeconds = chapters[index].end
            chapterIndex = index
        }

        if (targetSeconds <= state.currentTime) return

        startChapterTimer(targetSeconds, chapterIndex)
    }

    fun adjustChapterSleepTimer(delta: Int) {
        if (activeSleepTimer != SleepTimerKind.Chapter) return
        val state = playbackManager.playbackState.value
        val target = state.sleepTimerChapterTarget ?: return
        if (state.chapters.isEmpty()) return
        val current = state.currentChapterIndex.coerceAtLeast(0)
        val index = (target + delta).coerceIn(current, state.chapters.lastIndex)
        if (index == target) return
        startChapterTimer(state.chapters[index].end, index)
    }

    private fun startChapterTimer(targetSeconds: Double, chapterIndex: Int?) {
        stopSleepTimer()
        activeSleepTimer = SleepTimerKind.Chapter
        playbackManager.setSleepTimerTarget(targetSeconds, chapterIndex)

        sleepTimerJob = scope.launch {
            while (true) {
                val current = playbackManager.playbackState.value
                val remainingSeconds = targetSeconds - current.currentTime
                if (remainingSeconds <= 0.0) break

                val speed = current.playbackSpeed.coerceAtLeast(0.1f)
                sleepRemainingMs = (remainingSeconds / speed * 1000).toLong()
                val playing = isPlayingForSleepTimer()
                updateSleepFade(sleepRemainingMs, playing)
                updateShakeListening()
                delay(
                    (if (playing) sleepRemainingMs.coerceIn(1L, 1_000L) else 1_000L).milliseconds,
                )
            }
            Timber.d("Chapter sleep timer triggered at ${targetSeconds}s")
            onSleepTimerFired()
        }
    }

    private fun onSleepTimerFired() {
        val fired = activeSleepTimer
        sleepTimerJob = null
        activeSleepTimer = null
        pauseForSleepTimer()
        restoreSleepFade()
        playbackManager.setSleepTimer(null)
        Timber.d("Sleep timer triggered")

        if (fired != null && settings.shakeToExtend.value) {
            firedSleepTimer = fired
            shakeWakeLock?.acquire(SHAKE_AFTER_SLEEP_MS)
            shakeWindowJob?.cancel()
            shakeWindowJob = scope.launch {
                delay(SHAKE_AFTER_SLEEP_MS.milliseconds)
                shakeWindowJob = null
                endShakeWindow()
            }
        }
        updateShakeListening()
    }

    private fun onShake() {
        val active = activeSleepTimer
        if (active != null) {
            if (sleepRemainingMs > SLEEP_FADE_MS) return
            Timber.d("Sleep timer reset by shake")
            when (active) {
                is SleepTimerKind.Minutes -> startDurationTimer(active.minutes)
                SleepTimerKind.Chapter -> adjustChapterSleepTimer(1)
            }
            return
        }
        val fired = firedSleepTimer ?: return
        endShakeWindow()
        Timber.d("Playback resumed by shake after the sleep timer")
        resumeAfterSleep()
        when (fired) {
            is SleepTimerKind.Minutes -> startDurationTimer(fired.minutes)
            SleepTimerKind.Chapter -> setChapterSleepTimer()
        }
    }

    private fun endShakeWindow() {
        shakeWindowJob?.cancel()
        shakeWindowJob = null
        firedSleepTimer = null
        if (shakeWakeLock?.isHeld == true) shakeWakeLock.release()
        updateShakeListening()
    }

    private fun updateShakeListening() {
        val nearEnd =
            activeSleepTimer != null &&
                sleepRemainingMs <= SLEEP_FADE_MS &&
                isPlayingForSleepTimer()
        val listen = settings.shakeToExtend.value && (nearEnd || firedSleepTimer != null)
        shakeDetector.setListening(listen)
    }

    private fun updateSleepFade(remainingMs: Long, playing: Boolean) {
        val controller = mediaController
        if (
            controller == null ||
                castManager.get().castState.value.isAbsCasting ||
                remainingMs > SLEEP_FADE_MS
        ) {
            restoreSleepFade()
            return
        }
        if (!playing) return
        val base = fadeBaseVolume ?: controller.volume.also { fadeBaseVolume = it }
        val fraction = (remainingMs.toFloat() / SLEEP_FADE_MS).coerceIn(0f, 1f)
        controller.volume = base * (SLEEP_FADE_MIN_VOLUME + (1f - SLEEP_FADE_MIN_VOLUME) * fraction)
    }

    private fun restoreSleepFade() {
        val base = fadeBaseVolume ?: return
        fadeBaseVolume = null
        mediaController?.volume = base
    }

    private fun resumeAfterSleep() {
        val cast = castManager.get()
        if (cast.castState.value.isAbsCasting) cast.play() else play()
    }

    private fun pauseForSleepTimer() {
        val cast = castManager.get()
        if (cast.castState.value.isAbsCasting) cast.pause() else pause()
    }

    fun cancelSleepTimer() {
        stopSleepTimer()
    }

    private fun stopSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        activeSleepTimer = null
        restoreSleepFade()
        endShakeWindow()
        playbackManager.setSleepTimer(null)
    }

    @OptIn(UnstableApi::class)
    fun closeSession(
        stopService: Boolean = true,
        isEnded: Boolean = false,
        clearState: Boolean = true,
    ) {
        if (stopService) {
            continueListeningQueue.clear()
        }
        if (stopService || activeSleepTimer == SleepTimerKind.Chapter) stopSleepTimer()
        val state = playbackManager.playbackState.value
        val sessionId = state.sessionId
        if (sessionId != null) {
            pendingMetadataUpdate.updateAndGet { pending ->
                if (pending?.sessionId == sessionId) null else pending
            }
            jellyfinReporter.end(state.currentTime, isEnded = isEnded)
        }

        controllerFuture?.let { future ->
            if (mediaController != null) {
                MediaController.releaseFuture(future)
            } else {
                future.cancel(false)
            }
        }
        mediaController = null
        controllerFuture = null

        if (clearState) {
            playbackManager.clearSession()
        }
        if (sessionId != null && stopService) {
            context.startService(
                Intent(context, com.makd.afinity.player.AudioService::class.java)
                    .setAction(com.makd.afinity.player.AudioService.ACTION_STOP),
            )
        }
    }

    fun release() {
        closeSession()
    }

    fun releaseAndAwaitFinalSave() {
        closeSession()
    }

    fun releaseForEngineSwitch() {
        closeSession(stopService = false)
    }
}

private suspend fun <T> ListenableFuture<T>.await(): T {
    return suspendCancellableCoroutine { continuation ->
        addListener(
            {
                if (isCancelled) {
                    continuation.cancel()
                    return@addListener
                }
                try {
                    continuation.resume(Futures.getDone(this@await))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    continuation.resumeWithException(e)
                }
            },
            MoreExecutors.directExecutor(),
        )

        continuation.invokeOnCancellation { cancel(false) }
    }
}
