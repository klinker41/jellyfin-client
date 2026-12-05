package com.makd.afinity.player.podcast

import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.audiobook.AudioTrack
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.extensions.toAfinityTrack
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.podcasts.PODCAST_EPISODE_DETAIL_FIELDS
import com.makd.afinity.data.podcasts.podcastLibraries
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.audiobookshelf.JellyfinAudiobookSession
import com.makd.afinity.player.music.PodcastProgressTracker
import com.makd.afinity.player.music.PodcastTrackInfo
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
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
) {
    private data class LoadedEpisode(
        val track: AfinityTrack,
        val container: String?,
        val parentId: UUID?,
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
        val prepared =
            audiobookshelfPlayer.prepareJellyfinSession(
                sessionFor(loaded, id),
                resumePosition(loaded.track),
            )
        audiobookshelfPlayer.connectController()
        return prepared
    }

    private suspend fun loadEpisode(
        itemId: UUID,
        fallbackTrack: AfinityTrack?,
    ): Result<LoadedEpisode?> {
        if (offlineModeManager.isCurrentlyOffline()) {
            val cached = loadCachedTrack(itemId) ?: fallbackTrack
            val resolved = cached?.let { applyPendingLocalProgress(it) }
            return Result.success(
                resolved?.let { LoadedEpisode(it, container = null, parentId = null) },
            )
        }

        val online = mediaRepository.getItemResult(itemId, fields = PODCAST_EPISODE_DETAIL_FIELDS)
        if (online.isSuccess) {
            val dto = online.getOrNull()
            val rawTrack =
                dto?.toAfinityTrack(mediaRepository.getBaseUrl())
                    ?: loadCachedTrack(itemId)
                    ?: fallbackTrack
            val resolved = rawTrack?.let { applyPendingLocalProgress(it) }
            return Result.success(
                resolved?.let {
                    LoadedEpisode(it, container = dto?.container, parentId = dto?.parentId)
                },
            )
        }

        val fallback =
            (loadCachedTrack(itemId) ?: fallbackTrack)?.let { applyPendingLocalProgress(it) }
        return if (fallback != null) {
            Result.success(LoadedEpisode(fallback, container = null, parentId = null))
        } else {
            Result.failure(online.exceptionOrNull() ?: PodcastNotFoundException())
        }
    }

    private suspend fun loadCachedTrack(itemId: UUID): AfinityTrack? {
        val session = sessionManager.currentSession.value ?: return null
        databaseRepository.getMusicTrack(itemId, session.serverId, session.userId.toString())?.let {
            return it
        }
        val dl =
            databaseRepository.getDownloadByItemId(itemId)?.takeIf {
                it.status == DownloadStatus.COMPLETED && it.filePath != null
            } ?: return null
        val userData = databaseRepository.getUserData(session.userId, itemId)
        val albumUuid =
            dl.seriesId?.let {
                try {
                    UUID.fromString(it)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        return AfinityTrack(
            id = dl.itemId,
            name = dl.itemName,
            albumId = albumUuid,
            album = dl.seriesName,
            artistId = null,
            artist = null,
            artists = emptyList(),
            indexNumber = dl.episodeNumber,
            discNumber = dl.seasonNumber,
            productionYear = dl.releaseYear?.toIntOrNull(),
            runtimeTicks = dl.runtimeTicks ?: 0L,
            playbackPositionTicks = userData?.playbackPositionTicks ?: 0L,
            played = userData?.played ?: false,
            favorite = userData?.favorite ?: false,
            playCount = null,
            normalizationGain = null,
            images = AfinityImages(primary = dl.imageUrl?.toUri()),
            localFilePath = dl.filePath,
        )
    }

    private suspend fun applyPendingLocalProgress(track: AfinityTrack): AfinityTrack {
        val userId = sessionManager.currentSession.value?.userId ?: return track
        val local = databaseRepository.getUserData(userId, track.id)
        return if (local != null && local.toBeSynced) {
            track.copy(played = local.played, playbackPositionTicks = local.playbackPositionTicks)
        } else {
            track
        }
    }

    private suspend fun resolveLocalUri(track: AfinityTrack): String? {
        val rawPath =
            track.localFilePath
                ?: databaseRepository
                    .getDownloadByItemId(track.id)
                    ?.takeIf { it.status == DownloadStatus.COMPLETED }
                    ?.filePath
                ?: return null
        return withContext(Dispatchers.IO) {
            val filePath =
                if (rawPath.startsWith("file://"))
                    rawPath.toUri().path ?: rawPath.removePrefix("file://")
                else rawPath
            val file = File(filePath)
            if (file.exists()) file.toUri().toString() else null
        }
    }

    private suspend fun resolveShowName(track: AfinityTrack, parentId: UUID?): String? {
        track.album
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                return it
            }

        val albumOrParentId = track.albumId ?: parentId
        if (albumOrParentId != null) {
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

        if (albumOrParentId != null && !offlineModeManager.isCurrentlyOffline()) {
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

    private suspend fun resolveLibraryId(track: AfinityTrack): UUID? {
        val info = podcastProgressTracker.resolvePodcastTrack(track)
        if (info is PodcastTrackInfo.Podcast && info.libraryId != null) {
            return info.libraryId
        }
        return try {
            mediaRepository.libraries.first().podcastLibraries().singleOrNull()?.id
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun sessionFor(loaded: LoadedEpisode, routeId: UUID): JellyfinAudiobookSession {
        val showName = resolveShowName(loaded.track, loaded.parentId)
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
        val libraryId = resolveLibraryId(track)
        val localUri = resolveLocalUri(track)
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
