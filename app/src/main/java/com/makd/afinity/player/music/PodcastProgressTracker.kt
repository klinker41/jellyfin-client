package com.makd.afinity.player.music

import com.makd.afinity.data.autodownload.AutoDownloadPreferences
import com.makd.afinity.data.autodownload.PlayedItemEventBus
import com.makd.afinity.data.manager.MediaRefreshBus
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.RefreshTrigger
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.podcasts.podcastLibraries
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.data.sync.UserDataSyncScheduler
import com.makd.afinity.di.ApplicationScope
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.api.operations.UserDataApi
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UpdateUserItemDataDto
import timber.log.Timber

private const val TICKS_PER_MS = 10_000L
private const val MIN_RESUME_POSITION_MS = 10_000L
private const val COMPLETION_REMAINING_MS = 30_000L
private const val COMPLETION_FRACTION = 0.95
private const val PODCAST_ALBUMS_LIMIT = 500
private const val PODCAST_PROGRESS_SYNC_TICKS = 3

sealed interface PodcastTrackInfo {
    data object NotPodcast : PodcastTrackInfo

    data class Podcast(val libraryId: UUID?) : PodcastTrackInfo
}

data class PodcastProgressOutcome(
    val played: Boolean,
    val playbackPositionTicks: Long,
)

fun resolvePodcastProgress(
    positionMs: Long,
    durationMs: Long,
    isEnded: Boolean,
    wasPlayed: Boolean,
    allowCompletion: Boolean = true,
): PodcastProgressOutcome? {
    val safePos = positionMs.coerceAtLeast(0L)
    val completed =
        isEnded ||
            (allowCompletion &&
                durationMs > 0L &&
                (safePos >= durationMs - COMPLETION_REMAINING_MS ||
                    safePos.toDouble() / durationMs >= COMPLETION_FRACTION))
    return when {
        completed -> PodcastProgressOutcome(played = true, playbackPositionTicks = 0L)
        safePos >= MIN_RESUME_POSITION_MS ->
            PodcastProgressOutcome(played = false, playbackPositionTicks = safePos * TICKS_PER_MS)
        !wasPlayed -> PodcastProgressOutcome(played = false, playbackPositionTicks = 0L)
        else -> null
    }
}

@Singleton
class PodcastProgressTracker
private constructor(
    private val sessionManager: SessionManager,
    private val mediaRepository: MediaRepository,
    private val itemStore: ItemStore,
    private val mediaRefreshBus: MediaRefreshBus,
    private val databaseRepository: DatabaseRepository,
    private val preferencesRepository: PreferencesRepository,
    private val userDataSyncScheduler: UserDataSyncScheduler,
    private val autoDownloadPreferences: AutoDownloadPreferences,
    private val playedItemEventBus: PlayedItemEventBus,
    private val offlineModeManager: OfflineModeManager?,
    private val refreshScope: CoroutineScope?,
    @Suppress("UNUSED_PARAMETER") internalMarker: Unit,
) {
    @Inject
    constructor(
        sessionManager: SessionManager,
        mediaRepository: MediaRepository,
        itemStore: ItemStore,
        mediaRefreshBus: MediaRefreshBus,
        databaseRepository: DatabaseRepository,
        preferencesRepository: PreferencesRepository,
        userDataSyncScheduler: UserDataSyncScheduler,
        autoDownloadPreferences: AutoDownloadPreferences,
        playedItemEventBus: PlayedItemEventBus,
        offlineModeManager: OfflineModeManager,
        @ApplicationScope refreshScope: CoroutineScope,
    ) : this(
        sessionManager = sessionManager,
        mediaRepository = mediaRepository,
        itemStore = itemStore,
        mediaRefreshBus = mediaRefreshBus,
        databaseRepository = databaseRepository,
        preferencesRepository = preferencesRepository,
        userDataSyncScheduler = userDataSyncScheduler,
        autoDownloadPreferences = autoDownloadPreferences,
        playedItemEventBus = playedItemEventBus,
        offlineModeManager = offlineModeManager,
        refreshScope = refreshScope,
        internalMarker = Unit,
    )

    internal constructor(
        sessionManager: SessionManager,
        mediaRepository: MediaRepository,
        itemStore: ItemStore,
        mediaRefreshBus: MediaRefreshBus,
        databaseRepository: DatabaseRepository,
        preferencesRepository: PreferencesRepository,
        userDataSyncScheduler: UserDataSyncScheduler,
        autoDownloadPreferences: AutoDownloadPreferences,
        playedItemEventBus: PlayedItemEventBus,
        offlineModeManager: OfflineModeManager? = null,
    ) : this(
        sessionManager = sessionManager,
        mediaRepository = mediaRepository,
        itemStore = itemStore,
        mediaRefreshBus = mediaRefreshBus,
        databaseRepository = databaseRepository,
        preferencesRepository = preferencesRepository,
        userDataSyncScheduler = userDataSyncScheduler,
        autoDownloadPreferences = autoDownloadPreferences,
        playedItemEventBus = playedItemEventBus,
        offlineModeManager = offlineModeManager,
        refreshScope = null,
        internalMarker = Unit,
    )

    private val cacheMutex = Mutex()
    private val networkFetchMutex = Mutex()
    private var cachedSessionKey: String? = null
    private var cachedPodcastAlbumLibraries: Map<UUID, UUID>? = null
    private var backgroundRefreshJob: Job? = null
    private var backgroundRefreshSessionKey: String? = null

    private fun isSessionActive(sessionKey: String): Boolean {
        val current = sessionManager.currentSession.value ?: return false
        return "${current.serverId}_${current.userId}" == sessionKey
    }

    private suspend fun isOffline(): Boolean =
        preferencesRepository.getOfflineMode() || (offlineModeManager?.isCurrentlyOffline() == true)

    private suspend fun podcastAlbumLibraries(
        allowNetwork: Boolean = true,
        requireFreshForAlbumId: UUID? = null,
    ): Map<UUID, UUID> {
        val session = sessionManager.currentSession.value ?: return emptyMap()
        val sessionKey = "${session.serverId}_${session.userId}"
        val memCached = cacheMutex.withLock {
            if (cachedSessionKey == sessionKey) cachedPodcastAlbumLibraries else null
        }
        if (memCached != null) {
            return memCached
        }
        val persisted =
            autoDownloadPreferences.getCachedPodcastAlbumLibraries(
                session.serverId,
                session.userId,
            )
        if (!allowNetwork || isOffline()) {
            return persisted
        }
        if (
            persisted.isNotEmpty() &&
                (requireFreshForAlbumId == null || requireFreshForAlbumId in persisted)
        ) {
            scheduleBackgroundRefresh(sessionKey, session.serverId, session.userId)
            return persisted
        }
        return fetchAndCachePodcastAlbumLibraries(
            sessionKey,
            session.serverId,
            session.userId,
            persisted,
        )
    }

    private suspend fun scheduleBackgroundRefresh(
        sessionKey: String,
        serverId: String,
        userId: UUID,
    ) {
        val scope = refreshScope ?: return
        cacheMutex.withLock {
            if (
                backgroundRefreshJob?.isActive == true && backgroundRefreshSessionKey == sessionKey
            ) {
                return
            }
            backgroundRefreshJob?.cancel()
            backgroundRefreshSessionKey = sessionKey
            backgroundRefreshJob = scope.launch {
                try {
                    val persisted =
                        autoDownloadPreferences.getCachedPodcastAlbumLibraries(serverId, userId)
                    fetchAndCachePodcastAlbumLibraries(
                        sessionKey = sessionKey,
                        serverId = serverId,
                        userId = userId,
                        persisted = persisted,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Background refresh of podcast album libraries failed")
                }
            }
        }
    }

    private suspend fun fetchAndCachePodcastAlbumLibraries(
        sessionKey: String,
        serverId: String,
        userId: UUID,
        persisted: Map<UUID, UUID>,
    ): Map<UUID, UUID> = networkFetchMutex.withLock {
        val memCached = cacheMutex.withLock {
            if (cachedSessionKey == sessionKey) cachedPodcastAlbumLibraries else null
        }
        if (memCached != null) {
            return@withLock memCached
        }
        val allLibraries = mediaRepository.libraries.first()
        if (allLibraries.isEmpty() || !isSessionActive(sessionKey)) {
            return@withLock persisted
        }
        val libs = allLibraries.podcastLibraries()
        if (libs.isEmpty()) {
            if (!isSessionActive(sessionKey)) return@withLock persisted
            cacheMutex.withLock {
                cachedSessionKey = sessionKey
                cachedPodcastAlbumLibraries = emptyMap()
            }
            autoDownloadPreferences.setCachedPodcastAlbumLibraries(
                serverId,
                userId,
                emptyMap(),
            )
            autoDownloadPreferences.setCachedPodcastAlbumIds(
                serverId,
                userId,
                emptySet(),
            )
            return@withLock emptyMap()
        }
        val albumToLib = HashMap<UUID, UUID>()
        var allSucceeded = true
        for (lib in libs) {
            val result =
                mediaRepository.getItemsResult(
                    parentId = lib.id,
                    includeItemTypes = listOf("MUSIC_ALBUM"),
                    limit = PODCAST_ALBUMS_LIMIT,
                    fields = emptyList(),
                    recursive = true,
                    enableImages = false,
                    enableUserData = false,
                )
            if (result.isFailure) {
                allSucceeded = false
            } else {
                for (dto in result.getOrNull()?.items.orEmpty()) {
                    if (dto.type == BaseItemKind.MUSIC_ALBUM) {
                        albumToLib[dto.id] = lib.id
                    }
                }
            }
        }
        if (allSucceeded) {
            if (!isSessionActive(sessionKey)) return@withLock persisted
            cacheMutex.withLock {
                cachedSessionKey = sessionKey
                cachedPodcastAlbumLibraries = albumToLib
            }
            autoDownloadPreferences.setCachedPodcastAlbumLibraries(
                serverId,
                userId,
                albumToLib,
            )
            autoDownloadPreferences.setCachedPodcastAlbumIds(
                serverId,
                userId,
                albumToLib.keys,
            )
            albumToLib
        } else {
            persisted + albumToLib
        }
    }

    private suspend fun hasFreshLibraryCache(): Boolean {
        val session = sessionManager.currentSession.value ?: return false
        val sessionKey = "${session.serverId}_${session.userId}"
        return cacheMutex.withLock {
            cachedSessionKey == sessionKey && cachedPodcastAlbumLibraries != null
        }
    }

    private suspend fun isLegacyCachedPodcastAlbum(albumId: UUID): Boolean {
        if (hasFreshLibraryCache()) return false
        val session = sessionManager.currentSession.value ?: return false
        return albumId in
            autoDownloadPreferences.getCachedPodcastAlbumIds(
                session.serverId,
                session.userId,
            )
    }

    suspend fun isPodcastAlbumCached(albumId: UUID): Boolean =
        try {
            val session = sessionManager.currentSession.value ?: return false
            val sessionKey = "${session.serverId}_${session.userId}"
            val memCached = cacheMutex.withLock {
                if (cachedSessionKey == sessionKey) cachedPodcastAlbumLibraries else null
            }
            if (memCached != null) {
                albumId in memCached
            } else {
                val persisted =
                    autoDownloadPreferences.getCachedPodcastAlbumLibraries(
                        session.serverId,
                        session.userId,
                    )
                albumId in persisted || isLegacyCachedPodcastAlbum(albumId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to check cached podcast album status for $albumId")
            false
        }

    suspend fun isPodcastAlbum(albumId: UUID): Boolean =
        try {
            albumId in podcastAlbumLibraries(requireFreshForAlbumId = albumId) ||
                isLegacyCachedPodcastAlbum(albumId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to resolve whether album $albumId is a podcast")
            false
        }

    suspend fun resolvePodcastTrack(
        track: AfinityTrack,
        allowNetwork: Boolean = true,
    ): PodcastTrackInfo =
        try {
            val albumId = track.albumId
            if (albumId != null) {
                val libraryId =
                    podcastAlbumLibraries(
                        allowNetwork = allowNetwork,
                        requireFreshForAlbumId = albumId,
                    )[albumId]
                if (libraryId != null) return PodcastTrackInfo.Podcast(libraryId)
            }
            val legacyCached = albumId != null && isLegacyCachedPodcastAlbum(albumId)
            if (track.playbackPositionTicks > 0L || legacyCached) {
                val singleLibId =
                    mediaRepository.libraries.first().podcastLibraries().singleOrNull()?.id
                PodcastTrackInfo.Podcast(singleLibId)
            } else {
                PodcastTrackInfo.NotPodcast
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to resolve whether track ${track.id} is a podcast")
            PodcastTrackInfo.NotPodcast
        }

    suspend fun isPodcastTrack(track: AfinityTrack): Boolean =
        resolvePodcastTrack(track) is PodcastTrackInfo.Podcast

    suspend fun syncPeriodicIfDue(
        track: AfinityTrack,
        positionMs: Long,
        isPaused: Boolean,
        tickCount: Int,
        trustedPodcast: Boolean = false,
    ): AfinityTrack? {
        if (
            isPaused ||
                tickCount % PODCAST_PROGRESS_SYNC_TICKS != 0 ||
                positionMs < MIN_RESUME_POSITION_MS
        ) {
            return null
        }
        return syncProgress(
            track,
            positionMs,
            isEnded = false,
            allowCompletion = false,
            trustedPodcast = trustedPodcast,
        )
    }

    suspend fun syncProgress(
        track: AfinityTrack,
        positionMs: Long,
        isEnded: Boolean,
        allowCompletion: Boolean = true,
        trustedPodcast: Boolean = false,
    ): AfinityTrack? {
        try {
            if (!trustedPodcast && !isPodcastTrack(track)) return null
            val durationMs = track.runtimeTicks / TICKS_PER_MS
            val outcome =
                resolvePodcastProgress(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isEnded = isEnded,
                    wasPlayed = track.played,
                    allowCompletion = allowCompletion,
                ) ?: return null

            val session = sessionManager.currentSession.value ?: return null
            val apiClient = if (isOffline()) null else sessionManager.getCurrentApiClient()

            val syncedOnline =
                if (apiClient != null) {
                    try {
                        UserDataApi(apiClient)
                            .updateItemUserData(
                                itemId = track.id,
                                userId = session.userId,
                                data =
                                    UpdateUserItemDataDto(
                                        played = outcome.played,
                                        playbackPositionTicks = outcome.playbackPositionTicks,
                                        lastPlayedDate = DateTime.now(),
                                    ),
                            )
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "Failed to sync podcast progress online for ${track.id}")
                        false
                    }
                } else {
                    false
                }

            if (syncedOnline) {
                val updatedRows =
                    databaseRepository.updateSyncedPlaybackState(
                        userId = session.userId,
                        itemId = track.id,
                        serverId = session.serverId,
                        positionTicks = outcome.playbackPositionTicks,
                        played = outcome.played,
                        lastPlayedAt = System.currentTimeMillis(),
                    )
                if (
                    updatedRows == 0 &&
                        (track.localFilePath != null ||
                            databaseRepository.getMusicTrack(
                                track.id,
                                session.serverId,
                                session.userId.toString(),
                            ) != null)
                ) {
                    val existing = databaseRepository.getUserData(session.userId, track.id)
                    databaseRepository.insertUserData(
                        AfinityUserDataDto(
                            userId = session.userId,
                            itemId = track.id,
                            serverId = session.serverId,
                            played = outcome.played,
                            favorite = existing?.favorite ?: track.favorite,
                            likes = existing?.likes ?: false,
                            playbackPositionTicks = outcome.playbackPositionTicks,
                            toBeSynced = false,
                            lastPlayedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            } else {
                val existing = databaseRepository.getUserData(session.userId, track.id)
                databaseRepository.insertUserData(
                    AfinityUserDataDto(
                        userId = session.userId,
                        itemId = track.id,
                        serverId = session.serverId,
                        played = outcome.played,
                        favorite = existing?.favorite ?: track.favorite,
                        likes = existing?.likes ?: false,
                        playbackPositionTicks = outcome.playbackPositionTicks,
                        toBeSynced = true,
                        lastPlayedAt = System.currentTimeMillis(),
                    ),
                )
                userDataSyncScheduler.triggerSync()
            }

            val updatedTrack =
                track.copy(
                    played = outcome.played,
                    playbackPositionTicks = outcome.playbackPositionTicks,
                    lastPlayedDate = LocalDateTime.now(),
                )
            itemStore.putIfAbsent(listOf(updatedTrack))
            itemStore.applyPatch(
                track.id,
                UserDataPatch(
                    played = outcome.played,
                    playbackPositionTicks = outcome.playbackPositionTicks,
                ),
            )
            mediaRepository.updateContinueListeningPodcast(updatedTrack)
            if (outcome.played != track.played) {
                mediaRefreshBus.emit(RefreshTrigger.USER_DATA_CHANGED)
            }
            if (outcome.played) {
                playedItemEventBus.emitPlayed(track.id)
            }
            return updatedTrack
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to sync podcast progress for ${track.id}")
            return null
        }
    }
}
