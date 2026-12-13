package com.makd.afinity.player.podcast

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.audiobook.AudioTrack
import com.makd.afinity.data.models.extensions.toAfinityTrack
import com.makd.afinity.data.models.music.AfinityAlbum
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.podcasts.PODCAST_EPISODE_DETAIL_FIELDS
import com.makd.afinity.data.podcasts.applyPendingLocalTrackProgress
import com.makd.afinity.data.podcasts.loadLocalPodcastTrack
import com.makd.afinity.data.podcasts.mergeLocalPodcastTrackAssets
import com.makd.afinity.data.podcasts.overlayFreshPodcastTrackMetadata
import com.makd.afinity.data.podcasts.podcastLibraries
import com.makd.afinity.data.podcasts.resolveLocalAudioUri
import com.makd.afinity.data.podcasts.syncLocalPodcastTrackMetadata
import com.makd.afinity.data.podcasts.syncStorePodcastTrack
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.di.ApplicationScope
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.audiobookshelf.JellyfinAudiobookSession
import com.makd.afinity.player.music.PodcastProgressTracker
import com.makd.afinity.player.music.PodcastTrackInfo
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber

private const val TICKS_PER_SECOND = 10_000_000.0
private val MP4_CONTAINERS = setOf("mp4", "m4a", "m4b", "mov")

class PodcastNotFoundException : IllegalStateException("Podcast episode not found")

@Singleton
class JellyfinPodcastStarter
@Inject
constructor(
    private val mediaRepository: MediaRepository,
    private val musicRepository: MusicRepository,
    private val databaseRepository: DatabaseRepository,
    private val sessionManager: SessionManager,
    private val offlineModeManager: OfflineModeManager,
    private val podcastProgressTracker: PodcastProgressTracker,
    private val audiobookshelfPlayer: AudiobookshelfPlayer,
    private val itemStore: ItemStore,
    @param:ApplicationScope private val backgroundScope: CoroutineScope,
) {
    private data class LoadedEpisode(
        val track: AfinityTrack,
        val container: String?,
        val parentId: UUID?,
        val localUri: String? = null,
    )

    @OptIn(UnstableApi::class)
    suspend fun start(itemId: UUID, startPosition: Double?): Result<Unit> {
        val loaded =
            loadEpisode(itemId, fallbackTrack = null).getOrElse {
                return Result.failure(it)
            } ?: return Result.failure(PodcastNotFoundException())
        val session = sessionFor(loaded, itemId)
        audiobookshelfPlayer.loadJellyfinSession(
            session,
            startPosition ?: resumePosition(loaded.track),
        )
        scheduleLocalMetadataRefresh(loaded, session)
        return Result.success(Unit)
    }

    @OptIn(UnstableApi::class)
    suspend fun prepareForResumption(
        itemId: String,
        fallbackTrack: AfinityTrack? = null,
    ): AudiobookshelfPlayer.PreparedSession? {
        val id =
            try {
                UUID.fromString(itemId)
            } catch (_: IllegalArgumentException) {
                return null
            }
        val loaded =
            try {
                loadEpisode(id, fallbackTrack).getOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Podcast resumption: failed to load $itemId")
                null
            } ?: return null
        val session = sessionFor(loaded, id)
        val prepared =
            audiobookshelfPlayer.prepareJellyfinSession(
                session,
                resumePosition(loaded.track),
            )
        audiobookshelfPlayer.connectController()
        scheduleLocalMetadataRefresh(loaded, session)
        return prepared
    }

    private suspend fun loadDownloadedEpisode(
        itemId: UUID,
        fallbackTrack: AfinityTrack?,
    ): LoadedEpisode? {
        val cached =
            loadLocalPodcastTrack(itemId, sessionManager, databaseRepository) ?: return null
        val localUri = resolveLocalAudioUri(cached, databaseRepository) ?: return null
        val withFallback =
            if (fallbackTrack != null) {
                overlayFreshPodcastTrackMetadata(cached, fallbackTrack)
            } else {
                cached
            }
        val stored =
            itemStore.getAs<AfinityTrack>(itemId)?.takeIf { !itemStore.isContentStale(itemId) }
        val withStore =
            if (stored != null) {
                overlayFreshPodcastTrackMetadata(withFallback, stored)
            } else {
                withFallback
            }
        val resolved = applyPendingLocalTrackProgress(withStore, sessionManager, databaseRepository)
        val container =
            localUri.substringAfterLast('/', "").substringAfterLast('.', "").lowercase().takeIf {
                it.isNotEmpty()
            }
        return LoadedEpisode(
            track = resolved,
            container = container,
            parentId = null,
            localUri = localUri,
        )
    }

    private suspend fun loadEpisode(
        itemId: UUID,
        fallbackTrack: AfinityTrack?,
    ): Result<LoadedEpisode?> {
        loadDownloadedEpisode(itemId, fallbackTrack)?.let {
            return Result.success(it)
        }

        if (offlineModeManager.isCurrentlyOffline()) {
            val cached =
                loadLocalPodcastTrack(itemId, sessionManager, databaseRepository) ?: fallbackTrack
            val resolved = cached?.let {
                applyPendingLocalTrackProgress(it, sessionManager, databaseRepository)
            }
            return Result.success(
                resolved?.let { LoadedEpisode(it, container = null, parentId = null) },
            )
        }

        val online = mediaRepository.getItemResult(itemId, fields = PODCAST_EPISODE_DETAIL_FIELDS)
        if (online.isSuccess) {
            val dto = online.getOrNull()
            val rawTrack =
                dto?.toAfinityTrack(mediaRepository.getBaseUrl())
                    ?: loadLocalPodcastTrack(itemId, sessionManager, databaseRepository)
                    ?: fallbackTrack
            val resolved = rawTrack?.let {
                applyPendingLocalTrackProgress(it, sessionManager, databaseRepository)
            }
            return Result.success(
                resolved?.let {
                    LoadedEpisode(it, container = dto?.container, parentId = dto?.parentId)
                },
            )
        }

        val fallback =
            (loadLocalPodcastTrack(itemId, sessionManager, databaseRepository) ?: fallbackTrack)
                ?.let { applyPendingLocalTrackProgress(it, sessionManager, databaseRepository) }
        return if (fallback != null) {
            Result.success(LoadedEpisode(fallback, container = null, parentId = null))
        } else {
            Result.failure(online.exceptionOrNull() ?: PodcastNotFoundException())
        }
    }

    private suspend fun resolveShowName(
        track: AfinityTrack,
        parentId: UUID?,
        allowNetwork: Boolean = true,
    ): String? {
        track.album
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                return it
            }

        itemStore
            .getAs<AfinityTrack>(track.id)
            ?.album
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                return it
            }

        val albumOrParentId = track.albumId ?: parentId
        if (albumOrParentId != null) {
            itemStore
                .getAs<AfinityAlbum>(albumOrParentId)
                ?.name
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let {
                    return it
                }

            val session = sessionManager.currentSession.value
            if (session != null) {
                databaseRepository
                    .getMusicAlbum(albumOrParentId, session.serverId, session.userId.toString())
                    ?.name
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let {
                        return it
                    }
            }
        }

        databaseRepository
            .getDownloadByItemId(track.id)
            ?.seriesName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                return it
            }

        if (allowNetwork && albumOrParentId != null && !offlineModeManager.isCurrentlyOffline()) {
            val albumName =
                try {
                    musicRepository.getAlbumById(albumOrParentId)?.name?.trim()?.takeIf {
                        it.isNotEmpty()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            if (albumName != null) return albumName
        }

        return track.artist?.trim()?.takeIf { it.isNotEmpty() }
            ?: track.artists.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private suspend fun resolveLibraryId(
        track: AfinityTrack,
        allowNetwork: Boolean = true,
    ): UUID? {
        try {
            mediaRepository.libraries.first().podcastLibraries().singleOrNull()?.let {
                return it.id
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
        val info = podcastProgressTracker.resolvePodcastTrack(track, allowNetwork = allowNetwork)
        return (info as? PodcastTrackInfo.Podcast)?.libraryId
    }

    private suspend fun sessionFor(loaded: LoadedEpisode, routeId: UUID): JellyfinAudiobookSession {
        val localUri = loaded.localUri ?: resolveLocalAudioUri(loaded.track, databaseRepository)
        val isLocal = localUri != null
        val showName = resolveShowName(loaded.track, loaded.parentId, allowNetwork = !isLocal)
        val track =
            if (showName != null && loaded.track.album.isNullOrBlank()) {
                loaded.track.copy(album = showName)
            } else {
                loaded.track
            }
        val baseUrl =
            mediaRepository
                .getBaseUrl()
                .ifBlank { sessionManager.currentSession.value?.serverUrl.orEmpty() }
                .trimEnd('/')
        val libraryId = resolveLibraryId(track, allowNetwork = !isLocal)
        val durationSeconds = track.runtimeTicks / TICKS_PER_SECOND
        val audioTrack =
            AudioTrack(
                index = 0,
                startOffset = 0.0,
                duration = durationSeconds,
                title = track.name,
                contentUrl = "$baseUrl/Audio/${track.id}/stream?static=true",
                mimeType = mimeTypeFor(loaded.container),
                codec = loaded.container?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() },
            )
        return JellyfinAudiobookSession(
            sessionId = UUID.randomUUID().toString(),
            bookId = routeId.toString(),
            title = track.name,
            author = showName,
            coverUrl = track.images.primary?.toString(),
            tracks = listOf(audioTrack),
            chapters = emptyList(),
            partIds = listOf(track.id),
            partRuntimeTicks = listOf(track.runtimeTicks),
            localUris = listOf(localUri),
            libraryId = libraryId,
            isPodcast = true,
            podcastTrack = track,
        )
    }

    private fun scheduleLocalMetadataRefresh(
        loaded: LoadedEpisode,
        session: JellyfinAudiobookSession,
    ) {
        if (session.localUris.none { !it.isNullOrBlank() }) return
        val activeSession = sessionManager.currentSession.value ?: return
        val serverId = activeSession.serverId
        val userId = activeSession.userId
        val userIdText = userId.toString()

        backgroundScope.launch {
            try {
                if (offlineModeManager.isCurrentlyOffline()) return@launch
                val dto =
                    mediaRepository
                        .getItemResult(loaded.track.id, fields = PODCAST_EPISODE_DETAIL_FIELDS)
                        .getOrNull()
                val afterItem = sessionManager.currentSession.value
                if (
                    afterItem == null ||
                        afterItem.serverId != serverId ||
                        afterItem.userId != userId
                ) {
                    return@launch
                }
                val onlineTrack = dto?.toAfinityTrack(mediaRepository.getBaseUrl())
                val onlineAlbumName = onlineTrack?.album?.trim()?.takeIf { it.isNotEmpty() }
                val albumId =
                    (onlineTrack?.albumId
                            ?: loaded.track.albumId
                            ?: dto?.parentId
                            ?: loaded.parentId)
                        ?.takeIf { it != loaded.track.id }

                var fetchedAlbumName: String? = null
                if (onlineAlbumName == null && session.author.isNullOrBlank() && albumId != null) {
                    val album = musicRepository.getAlbumById(albumId)
                    val afterAlbum = sessionManager.currentSession.value
                    if (
                        afterAlbum == null ||
                            afterAlbum.serverId != serverId ||
                            afterAlbum.userId != userId
                    ) {
                        return@launch
                    }
                    val showName = album?.name?.trim()?.takeIf { it.isNotEmpty() }
                    if (album != null && showName != null) {
                        fetchedAlbumName = showName
                        if (
                            databaseRepository.getMusicAlbum(albumId, serverId, userIdText) == null
                        ) {
                            databaseRepository.insertMusicAlbum(album, serverId, userIdText)
                        }
                        databaseRepository.backfillMusicTrackAlbumName(
                            albumId,
                            serverId,
                            userIdText,
                            showName,
                        )
                        itemStore.put(album)
                    }
                }

                val resolvedShowName =
                    onlineAlbumName
                        ?: fetchedAlbumName
                        ?: session.author?.trim()?.takeIf { it.isNotEmpty() }

                if (onlineTrack != null) {
                    val merged = mergeLocalPodcastTrackAssets(onlineTrack, loaded.track)
                    val withShow =
                        if (merged.album.isNullOrBlank() && resolvedShowName != null) {
                            merged.copy(album = resolvedShowName)
                        } else {
                            merged
                        }
                    val refreshed =
                        applyPendingLocalTrackProgress(withShow, sessionManager, databaseRepository)
                    syncLocalPodcastTrackMetadata(refreshed, sessionManager, databaseRepository)
                    if (
                        albumId != null &&
                            onlineAlbumName != null &&
                            loaded.track.album.isNullOrBlank()
                    ) {
                        databaseRepository.backfillMusicTrackAlbumName(
                            albumId,
                            serverId,
                            userIdText,
                            onlineAlbumName,
                        )
                    }
                    syncStorePodcastTrack(itemStore, refreshed, publishContent = true)
                    val titleUpdate =
                        refreshed.name.trim().takeIf { it.isNotEmpty() && it != session.title }
                    val authorUpdate = resolvedShowName?.takeIf { it != session.author }
                    if (titleUpdate != null || authorUpdate != null) {
                        audiobookshelfPlayer.updateSessionMetadata(
                            session.sessionId,
                            title = titleUpdate,
                            author = authorUpdate,
                        )
                    }
                } else if (fetchedAlbumName != null) {
                    val cleanName = loaded.track.name.trim()
                    if (cleanName.isNotEmpty()) {
                        databaseRepository.updateDownloadMetadata(
                            loaded.track.id,
                            serverId,
                            userId,
                            cleanName,
                            fetchedAlbumName,
                        )
                    }
                    audiobookshelfPlayer.updateSessionMetadata(
                        session.sessionId,
                        author = fetchedAlbumName,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.d(e, "Background podcast metadata refresh failed for ${loaded.track.id}")
            }
        }
    }

    private fun mimeTypeFor(container: String?): String? {
        val parts = container?.lowercase()?.split(',')?.map { it.trim() } ?: return null
        return when {
            parts.any { it in MP4_CONTAINERS } -> "audio/mp4"
            "mp3" in parts -> "audio/mpeg"
            "flac" in parts -> "audio/flac"
            parts.any { it == "ogg" || it == "opus" } -> "audio/ogg"
            "wav" in parts -> "audio/wav"
            else -> null
        }
    }

    private fun resumePosition(track: AfinityTrack): Double =
        if (track.played) 0.0 else track.playbackPositionTicks / TICKS_PER_SECOND
}
