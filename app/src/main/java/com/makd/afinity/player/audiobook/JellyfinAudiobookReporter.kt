package com.makd.afinity.player.audiobook

import com.makd.afinity.data.autodownload.PlayedItemEventBus
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.repository.playback.PlaybackCompletion
import com.makd.afinity.data.repository.playback.PlaybackRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.data.sync.UserDataSyncScheduler
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlaybackManager
import com.makd.afinity.player.audiobookshelf.JellyfinAudiobookSession
import com.makd.afinity.player.music.PodcastProgressTracker
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

private const val TICKS_PER_SECOND = 10_000_000L
private const val TICKS_PER_MS = 10_000L
private const val CAST_END_SLACK = 5.0
private const val SESSION_RESTART_PAUSE_MS = 15L * 60L * 1000L

@Singleton
class JellyfinAudiobookReporter
internal constructor(
    private val playbackRepository: PlaybackRepository,
    private val playbackManager: AudiobookshelfPlaybackManager,
    private val itemStore: ItemStore,
    private val playedItemEventBus: PlayedItemEventBus,
    private val userDataSyncScheduler: UserDataSyncScheduler,
    private val podcastProgressTracker: PodcastProgressTracker? = null,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val progressInterval: Duration = 10.seconds,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    @Inject
    constructor(
        playbackRepository: PlaybackRepository,
        playbackManager: AudiobookshelfPlaybackManager,
        itemStore: ItemStore,
        playedItemEventBus: PlayedItemEventBus,
        userDataSyncScheduler: UserDataSyncScheduler,
        podcastProgressTracker: PodcastProgressTracker,
    ) : this(
        playbackRepository = playbackRepository,
        playbackManager = playbackManager,
        itemStore = itemStore,
        playedItemEventBus = playedItemEventBus,
        userDataSyncScheduler = userDataSyncScheduler,
        podcastProgressTracker = podcastProgressTracker,
        nowMs = { System.nanoTime() / 1_000_000L },
        progressInterval = 10.seconds,
        dispatcher = Dispatchers.IO,
    )

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val reportOrder = Mutex()
    private var progressJob: Job? = null
    private var latestPodcastTrack: AfinityTrack? = null

    @Volatile private var session: JellyfinAudiobookSession? = null

    private data class PartState(val index: Int, val playSessionId: String)

    @Volatile private var part = PartState(-1, "")
    @Volatile private var started: Boolean = false
    @Volatile private var serverStarted: Boolean = false
    @Volatile private var pausedAtMs: Long? = null
    @Volatile private var castPlaying: Boolean = false
    @Volatile private var lastCastSeconds: Double = 0.0

    fun begin(session: JellyfinAudiobookSession, startIndex: Int) {
        stopProgress()
        this.session = session
        part =
            PartState(
                startIndex.coerceIn(0, session.partIds.lastIndex),
                UUID.randomUUID().toString(),
            )
        started = false
        serverStarted = false
        pausedAtMs = null
        castPlaying = false
        val initialPodcastTrack = session.podcastTrack
        inOrder { latestPodcastTrack = initialPodcastTrack }
    }

    fun updatePodcastTrackMetadata(sessionId: String, title: String?, author: String?) {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAuthor = author?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle == null && cleanAuthor == null) return
        inOrder {
            if (session?.sessionId != sessionId) return@inOrder
            val active = latestPodcastTrack ?: return@inOrder
            latestPodcastTrack =
                active.copy(
                    name = cleanTitle ?: active.name,
                    album = cleanAuthor ?: active.album,
                )
        }
    }

    fun onLocalPlayingChanged(isPlaying: Boolean) {
        castPlaying = false
        lastCastSeconds = playbackManager.playbackState.value.currentTime
        onPlayingChanged(isPlaying)
    }

    fun onCastProgress(globalSeconds: Double, isPlaying: Boolean) {
        val current = session ?: return
        val index = current.tracks.indexOfLast { it.startOffset <= globalSeconds }.coerceAtLeast(0)
        val old = part.index
        if (index != old && index in current.partIds.indices) {
            val oldTrack = current.tracks.getOrNull(old)
            val oldPositionMs =
                oldTrack?.let {
                    ((lastCastSeconds - it.startOffset).coerceIn(0.0, it.duration) * 1000).toLong()
                } ?: 0L
            val ended =
                oldTrack != null &&
                    index == old + 1 &&
                    lastCastSeconds >= oldTrack.startOffset + oldTrack.duration - CAST_END_SLACK
            onPartChanged(old, oldPositionMs, index, ended)
        }
        lastCastSeconds = globalSeconds
        if (isPlaying != castPlaying) {
            castPlaying = isPlaying
            onPlayingChanged(isPlaying)
        }
    }

    private fun onPlayingChanged(isPlaying: Boolean) {
        val current = session ?: return
        val fallbackTrack = current.podcastTrack
        if (fallbackTrack != null) {
            if (isPlaying) {
                pausedAtMs = null
                started = true
                startProgress()
            } else {
                stopProgress()
                pausedAtMs = nowMs()
                if (started) {
                    val positionMs =
                        (playbackManager.playbackState.value.currentTime * 1000.0)
                            .toLong()
                            .coerceAtLeast(0L)
                    inOrder {
                        val track =
                            latestPodcastTrack?.takeIf { it.id == fallbackTrack.id }
                                ?: fallbackTrack
                        val updated =
                            podcastProgressTracker?.syncProgress(
                                track = track,
                                positionMs = positionMs,
                                isEnded = false,
                                allowCompletion = false,
                                trustedPodcast = true,
                            )
                        if (updated != null && latestPodcastTrack?.id == updated.id) {
                            latestPodcastTrack = updated
                        }
                    }
                }
            }
            return
        }
        val state = part
        if (isPlaying) {
            val longPause =
                started && pausedAtMs?.let { nowMs() - it >= SESSION_RESTART_PAUSE_MS } == true
            pausedAtMs = null
            if (!started) {
                reportStart(current, state)
            } else if (longPause) {
                val newState = PartState(state.index, UUID.randomUUID().toString())
                part = newState
                reportStart(current, newState)
            } else {
                reportProgress(
                    current,
                    state,
                    positionInPartTicks(current, state.index),
                    paused = false,
                    isPauseEvent = false,
                )
            }
            startProgress()
        } else {
            stopProgress()
            pausedAtMs = nowMs()
            if (started) {
                reportProgress(
                    current,
                    state,
                    positionInPartTicks(current, state.index),
                    paused = true,
                    isPauseEvent = true,
                )
            }
        }
    }

    fun onPartChanged(oldIndex: Int, oldPositionMs: Long, newIndex: Int, ended: Boolean) {
        val current = session ?: return
        if (oldIndex == newIndex || newIndex !in current.partIds.indices) return
        val oldState = part
        if (started && oldIndex == oldState.index) {
            val runtime = current.partRuntimeTicks.getOrElse(oldIndex) { 0L }
            val position = if (ended) runtime else oldPositionMs * TICKS_PER_MS
            reportStop(current, oldState, position, ended)
        }
        val newState = PartState(newIndex, UUID.randomUUID().toString())
        part = newState
        started = false
        serverStarted = false
        pausedAtMs = null
        if (playbackManager.playbackState.value.isPlaying) reportStart(current, newState)
    }

    fun end(globalSeconds: Double, isEnded: Boolean = false, allowCompletion: Boolean = true) {
        val current = session ?: return
        stopProgress()
        val wasStarted = started
        val state = part
        val fallbackTrack = current.podcastTrack
        if (fallbackTrack != null) {
            val positionMs = (globalSeconds * 1000.0).toLong().coerceAtLeast(0L)
            inOrder {
                val track =
                    latestPodcastTrack?.takeIf { it.id == fallbackTrack.id } ?: fallbackTrack
                latestPodcastTrack = null
                if (wasStarted) {
                    podcastProgressTracker?.syncProgress(
                        track = track,
                        positionMs = positionMs,
                        isEnded = isEnded,
                        allowCompletion = allowCompletion,
                        trustedPodcast = true,
                    )
                }
            }
        } else if (wasStarted) {
            val runtime = current.partRuntimeTicks.getOrElse(state.index) { 0L }
            val position = positionInPartTicks(current, state.index, globalSeconds)
            val ended =
                allowCompletion &&
                    (isEnded || (runtime > 0 && position >= runtime - TICKS_PER_SECOND))
            reportStop(current, state, if (ended) runtime else position, ended)
        }
        session = null
        part = PartState(-1, "")
        started = false
        serverStarted = false
        pausedAtMs = null
    }

    private fun positionInPartTicks(
        current: JellyfinAudiobookSession,
        index: Int,
        globalSeconds: Double = playbackManager.playbackState.value.currentTime,
    ): Long {
        val track = current.tracks.getOrNull(index) ?: return 0L
        val seconds = (globalSeconds - track.startOffset).coerceIn(0.0, track.duration)
        return (seconds * TICKS_PER_SECOND).toLong()
    }

    private fun startProgress() {
        stopProgress()
        progressJob = scope.launch {
            var ticks = 0
            while (isActive) {
                delay(progressInterval)
                val current = session ?: break
                if (!started) continue
                val fallbackTrack = current.podcastTrack
                if (fallbackTrack != null) {
                    val posMs =
                        (playbackManager.playbackState.value.currentTime * 1000.0)
                            .toLong()
                            .coerceAtLeast(0L)
                    val paused = !playbackManager.playbackState.value.isPlaying
                    ticks++
                    val tickCount = ticks
                    inOrder {
                        val track =
                            latestPodcastTrack?.takeIf { it.id == fallbackTrack.id }
                                ?: return@inOrder
                        val updated =
                            podcastProgressTracker?.syncPeriodicIfDue(
                                track = track,
                                positionMs = posMs,
                                isPaused = paused,
                                tickCount = tickCount,
                                trustedPodcast = true,
                            )
                        if (updated != null && latestPodcastTrack?.id == updated.id) {
                            latestPodcastTrack = updated
                        }
                    }
                    continue
                }
                val state = part
                reportProgress(
                    current,
                    state,
                    positionInPartTicks(current, state.index),
                    paused = false,
                    isPauseEvent = false,
                )
            }
        }
    }

    private fun stopProgress() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun reportStart(current: JellyfinAudiobookSession, state: PartState) {
        val partId = current.partIds.getOrNull(state.index) ?: return
        val sessionId = state.playSessionId
        val positionTicks = positionInPartTicks(current, state.index)
        started = true
        serverStarted = false
        inOrder {
            val ok =
                playbackRepository.reportPlaybackStart(
                    itemId = partId,
                    sessionId = sessionId,
                    mediaSourceId = partId.toString(),
                    playMethod = "DirectPlay",
                    canSeek = true,
                    positionTicks = positionTicks,
                )
            if (ok && part.playSessionId == sessionId) {
                serverStarted = true
            }
        }
    }

    private fun reportProgress(
        current: JellyfinAudiobookSession,
        state: PartState,
        positionTicks: Long,
        paused: Boolean,
        isPauseEvent: Boolean = paused,
    ) {
        val partId = current.partIds.getOrNull(state.index) ?: return
        val sessionId = state.playSessionId
        if (positionTicks > 0L) {
            itemStore.applyPatch(partId, UserDataPatch(playbackPositionTicks = positionTicks))
        }
        inOrder {
            if (!paused && !serverStarted && part.playSessionId == sessionId) {
                val startedOk =
                    playbackRepository.reportPlaybackStart(
                        itemId = partId,
                        sessionId = sessionId,
                        mediaSourceId = partId.toString(),
                        playMethod = "DirectPlay",
                        canSeek = true,
                        positionTicks = positionTicks,
                    )
                if (startedOk && part.playSessionId == sessionId) {
                    serverStarted = true
                    return@inOrder
                }
            }
            val ok =
                playbackRepository.reportPlaybackProgress(
                    itemId = partId,
                    sessionId = sessionId,
                    positionTicks = positionTicks,
                    isPaused = paused,
                    playMethod = "DirectPlay",
                )
            if (!ok) {
                if (isPauseEvent) userDataSyncScheduler.triggerSync()
                else userDataSyncScheduler.ifIdle()
            }
        }
    }

    private fun reportStop(
        current: JellyfinAudiobookSession,
        state: PartState,
        positionTicks: Long,
        ended: Boolean,
    ) {
        val partId = current.partIds.getOrNull(state.index) ?: return
        val runtime = current.partRuntimeTicks.getOrElse(state.index) { 0L }
        val sessionId = state.playSessionId
        applyLocally(partId, positionTicks, runtime, ended)
        inOrder {
            val ok =
                playbackRepository.reportPlaybackStop(
                    itemId = partId,
                    sessionId = sessionId,
                    positionTicks = positionTicks,
                    mediaSourceId = partId.toString(),
                    runtimeTicks = runtime,
                    isEnded = ended,
                    isAudiobook = true,
                )
            if (!ok) {
                userDataSyncScheduler.triggerSync()
            }
        }
    }

    private fun applyLocally(
        partId: UUID,
        positionTicks: Long,
        runtimeTicks: Long,
        ended: Boolean,
    ) {
        val resolved =
            PlaybackCompletion.audiobookCompletionResolved(positionTicks, runtimeTicks, ended)
        val patch =
            if (resolved.played) {
                UserDataPatch(played = true, playbackPositionTicks = 0L)
            } else {
                UserDataPatch(playbackPositionTicks = resolved.positionTicks)
            }
        itemStore.applyPatch(partId, patch)
        if (resolved.played) {
            playedItemEventBus.emitPlayed(partId)
        }
    }

    private fun inOrder(block: suspend () -> Unit) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            reportOrder.withLock {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Failed to report audiobook playback")
                }
            }
        }
    }
}
