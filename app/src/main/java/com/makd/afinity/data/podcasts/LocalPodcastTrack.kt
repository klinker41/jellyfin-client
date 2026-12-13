package com.makd.afinity.data.podcasts

import androidx.core.net.toUri
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.store.ItemStore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

internal suspend fun loadLocalPodcastTrack(
    itemId: UUID,
    sessionManager: SessionManager,
    databaseRepository: DatabaseRepository,
): AfinityTrack? {
    val session = sessionManager.currentSession.value ?: return null
    val userIdText = session.userId.toString()
    databaseRepository.getMusicTrack(itemId, session.serverId, userIdText)?.let { cached ->
        val cachedAlbumId = cached.albumId
        val resolvedAlbum =
            if (cached.album.isNullOrBlank() && cachedAlbumId != null && cachedAlbumId != itemId) {
                databaseRepository
                    .getMusicAlbum(cachedAlbumId, session.serverId, userIdText)
                    ?.name
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        return if (resolvedAlbum != null) cached.copy(album = resolvedAlbum) else cached
    }
    val dl =
        databaseRepository.getDownloadByItemId(itemId)?.takeIf {
            it.status == DownloadStatus.COMPLETED && !it.filePath.isNullOrBlank()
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
    val resolvedAlbum =
        dl.seriesName?.trim()?.takeIf { it.isNotEmpty() }
            ?: albumUuid
                ?.takeIf { it != dl.itemId }
                ?.let {
                    databaseRepository
                        .getMusicAlbum(it, session.serverId, userIdText)
                        ?.name
                        ?.trim()
                        ?.takeIf { name -> name.isNotEmpty() }
                }
    return AfinityTrack(
        id = dl.itemId,
        name = dl.itemName,
        albumId = albumUuid,
        album = resolvedAlbum,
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
        images = AfinityImages(primary = dl.imageUrl?.takeIf { it.isNotBlank() }?.toUri()),
        localFilePath = dl.filePath,
    )
}

internal suspend fun resolveLocalAudioUri(
    track: AfinityTrack,
    databaseRepository: DatabaseRepository,
): String? {
    val rawPath =
        track.localFilePath?.takeIf { it.isNotBlank() }
            ?: databaseRepository
                .getDownloadByItemId(track.id)
                ?.takeIf { it.status == DownloadStatus.COMPLETED }
                ?.filePath
                ?.takeIf { it.isNotBlank() }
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

internal suspend fun applyPendingLocalTrackProgress(
    track: AfinityTrack,
    sessionManager: SessionManager,
    databaseRepository: DatabaseRepository,
): AfinityTrack {
    val userId = sessionManager.currentSession.value?.userId ?: return track
    val local = databaseRepository.getUserData(userId, track.id)
    return if (local != null && local.toBeSynced) {
        track.copy(played = local.played, playbackPositionTicks = local.playbackPositionTicks)
    } else {
        track
    }
}

internal fun mergeLocalPodcastTrackAssets(online: AfinityTrack, local: AfinityTrack): AfinityTrack {
    val localFilePath = online.localFilePath ?: local.localFilePath
    val localImagePath = online.localImagePath ?: local.localImagePath
    val localCover =
        localImagePath?.takeIf { it.isNotBlank() }?.toUri()
            ?: local.images.primary?.takeIf { it.scheme == "file" }
    val mergedImages =
        if (localCover != null) online.images.copy(primary = localCover) else online.images
    return online.copy(
        albumId = online.albumId ?: local.albumId,
        album = online.album?.takeIf { it.isNotBlank() } ?: local.album,
        images = mergedImages,
        localFilePath = localFilePath,
        localImagePath = localImagePath,
    )
}

internal suspend fun syncLocalTrackUserDataIfSynced(
    track: AfinityTrack,
    sessionManager: SessionManager,
    databaseRepository: DatabaseRepository,
) {
    val session = sessionManager.currentSession.value ?: return
    val existing = databaseRepository.getUserData(session.userId, track.id)
    if (existing?.toBeSynced == true) return
    if (
        existing != null &&
            existing.played == track.played &&
            existing.playbackPositionTicks == track.playbackPositionTicks &&
            existing.favorite == track.favorite
    ) {
        return
    }
    databaseRepository.insertUserData(
        AfinityUserDataDto(
            userId = session.userId,
            itemId = track.id,
            serverId = session.serverId,
            played = track.played,
            favorite = track.favorite,
            likes = existing?.likes ?: false,
            playbackPositionTicks = track.playbackPositionTicks,
            toBeSynced = false,
            playCount = existing?.playCount,
            unplayedItemCount = existing?.unplayedItemCount,
            lastPlayedAt = existing?.lastPlayedAt,
        ),
    )
}

internal fun overlayFreshPodcastTrackMetadata(
    local: AfinityTrack,
    fresh: AfinityTrack,
): AfinityTrack =
    local.copy(
        name = fresh.name.trim().takeIf { it.isNotEmpty() } ?: local.name,
        albumId = fresh.albumId ?: local.albumId,
        album = fresh.album?.trim()?.takeIf { it.isNotEmpty() } ?: local.album,
        artistId = fresh.artistId ?: local.artistId,
        artist = fresh.artist?.trim()?.takeIf { it.isNotEmpty() } ?: local.artist,
        artists = fresh.artists.ifEmpty { local.artists },
        indexNumber = fresh.indexNumber ?: local.indexNumber,
        discNumber = fresh.discNumber ?: local.discNumber,
        productionYear = fresh.productionYear ?: local.productionYear,
        runtimeTicks = if (fresh.runtimeTicks > 0L) fresh.runtimeTicks else local.runtimeTicks,
        overview = fresh.overview ?: local.overview,
        premiereDate = fresh.premiereDate ?: local.premiereDate,
        dateCreated = fresh.dateCreated ?: local.dateCreated,
    )

internal fun syncStorePodcastTrack(
    itemStore: ItemStore,
    fresh: AfinityTrack,
    publishContent: Boolean = false,
) {
    val existing = itemStore.getAs<AfinityTrack>(fresh.id)
    val merged =
        if (existing != null) {
            val overlaid = overlayFreshPodcastTrackMetadata(existing, fresh)
            if (fresh.localFilePath != null || fresh.localImagePath != null) {
                mergeLocalPodcastTrackAssets(overlaid, fresh)
            } else {
                overlaid
            }
        } else {
            fresh
        }
    if (publishContent) {
        if (existing == null || merged != existing || itemStore.isContentStale(fresh.id)) {
            itemStore.putContent(listOf(merged))
        }
    } else if (existing != null && (merged != existing || itemStore.isContentStale(fresh.id))) {
        itemStore.put(merged)
    }
}

internal fun syncStorePodcastTracks(itemStore: ItemStore, tracks: Collection<AfinityTrack>) {
    tracks.forEach { syncStorePodcastTrack(itemStore, it, publishContent = false) }
}

internal suspend fun syncLocalPodcastTrackMetadata(
    track: AfinityTrack,
    sessionManager: SessionManager,
    databaseRepository: DatabaseRepository,
) {
    val cleanName = track.name.trim()
    if (cleanName.isEmpty()) return
    val session = sessionManager.currentSession.value ?: return
    val albumName = track.album?.trim()?.takeIf { it.isNotEmpty() }
    val artistName = track.artist?.trim()?.takeIf { it.isNotEmpty() }
    val userIdText = session.userId.toString()
    databaseRepository.updateMusicTrackMetadata(
        id = track.id,
        serverId = session.serverId,
        userId = userIdText,
        name = cleanName,
        albumName = albumName,
        artist = artistName,
        indexNumber = track.indexNumber,
        discNumber = track.discNumber,
        productionYear = track.productionYear,
        runtimeTicks = track.runtimeTicks,
    )
    databaseRepository.updateDownloadMetadata(
        itemId = track.id,
        serverId = session.serverId,
        userId = session.userId,
        itemName = cleanName,
        seriesName = albumName,
    )
}

internal suspend fun syncLocalPodcastTracksMetadata(
    tracks: Collection<AfinityTrack>,
    sessionManager: SessionManager,
    databaseRepository: DatabaseRepository,
) {
    if (tracks.isEmpty() || sessionManager.currentSession.value == null) return
    for (track in tracks) {
        try {
            syncLocalPodcastTrackMetadata(track, sessionManager, databaseRepository)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.d(e, "Failed to sync local podcast metadata for ${track.id}")
        }
    }
}
