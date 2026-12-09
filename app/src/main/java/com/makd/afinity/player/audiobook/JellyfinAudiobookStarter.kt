package com.makd.afinity.player.audiobook

import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.data.audiobooks.AudiobookDownloadStore
import com.makd.afinity.data.audiobooks.JellyfinAudiobookLoader
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.models.audiobook.AudioTrack
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.timeline
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.player.LibraryPlaybackSpeedStore
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.audiobookshelf.JellyfinAudiobookSession
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import timber.log.Timber

private const val TICKS_PER_SECOND = 10_000_000.0
private val MP4_CONTAINERS = setOf("mp4", "m4a", "m4b", "mov")

class AudiobookNotFoundException : IllegalStateException("Audiobook not found")

@Singleton
class JellyfinAudiobookStarter
@Inject
constructor(
    private val loader: JellyfinAudiobookLoader,
    private val downloadStore: AudiobookDownloadStore,
    private val mediaRepository: MediaRepository,
    private val audiobookshelfPlayer: AudiobookshelfPlayer,
    private val libraryPlaybackSpeedStore: LibraryPlaybackSpeedStore,
    private val offlineModeManager: OfflineModeManager,
) {

    @OptIn(UnstableApi::class)
    suspend fun start(itemId: UUID, startPosition: Double?): Result<Unit> {
        val offline = offlineModeManager.isCurrentlyOffline()
        val book =
            loader.loadBook(itemId, offline = offline, preferDownloaded = true).getOrElse {
                return Result.failure(it)
            } ?: return Result.failure(AudiobookNotFoundException())
        val session = sessionFor(book, itemId, offline = offline)
        audiobookshelfPlayer.loadJellyfinSession(session, startPosition ?: resumePosition(book))
        return Result.success(Unit)
    }

    @OptIn(UnstableApi::class)
    suspend fun prepareForResumption(itemId: String): AudiobookshelfPlayer.PreparedSession? {
        val id =
            try {
                UUID.fromString(itemId)
            } catch (_: IllegalArgumentException) {
                return null
            }
        val offline = offlineModeManager.isCurrentlyOffline()
        val book =
            try {
                loader.loadBook(id, offline = offline, preferDownloaded = true).getOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Audiobook resumption: failed to load $itemId")
                null
            } ?: return null
        val prepared =
            audiobookshelfPlayer.prepareJellyfinSession(
                sessionFor(book, id, offline = offline),
                resumePosition(book),
            )
        audiobookshelfPlayer.connectController()
        return prepared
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

    private fun resumePosition(book: AfinityAudiobook): Double =
        if (book.played) 0.0 else book.playbackPositionTicks / TICKS_PER_SECOND

    private suspend fun resolveLibraryId(
        book: AfinityAudiobook,
        offline: Boolean,
        hasAllLocalFiles: Boolean,
    ): UUID? {
        val bookLibraries =
            mediaRepository.libraries.first().filter { it.type == CollectionType.Books }
        val parentId = book.parentId
        if (parentId != null && bookLibraries.any { it.id == parentId }) {
            libraryPlaybackSpeedStore.cacheJellyfinItemLibrary(book.id, parentId)
            return parentId
        }
        if (bookLibraries.size == 1) {
            val onlyLibId = bookLibraries.first().id
            libraryPlaybackSpeedStore.cacheJellyfinItemLibrary(book.id, onlyLibId)
            return onlyLibId
        }
        libraryPlaybackSpeedStore.getCachedJellyfinItemLibrary(book.id)?.let {
            return it
        }
        if (!offline && !hasAllLocalFiles && bookLibraries.size > 1) {
            val probeId = book.playableParts.firstOrNull()?.id ?: book.id
            val resolved =
                mediaRepository.getItemLibraryId(
                    itemId = probeId,
                    candidateLibraryIds = bookLibraries.map { it.id }.toSet(),
                )
            if (resolved != null) {
                libraryPlaybackSpeedStore.cacheJellyfinItemLibrary(book.id, resolved)
                return resolved
            }
        }
        return null
    }

    private suspend fun sessionFor(
        book: AfinityAudiobook,
        routeId: UUID,
        offline: Boolean,
    ): JellyfinAudiobookSession {
        val baseUrl = mediaRepository.getBaseUrl().trimEnd('/')
        val parts = book.playableParts
        val localFiles = downloadStore.localFiles(parts.map { it.id })
        val localUris = parts.map { localFiles[it.id]?.toUri()?.toString() }
        val hasAllLocalFiles = parts.isNotEmpty() && localUris.all { it != null }
        val libraryId =
            resolveLibraryId(book, offline = offline, hasAllLocalFiles = hasAllLocalFiles)
        var offset = 0.0
        val tracks = parts.mapIndexed { index, part ->
            val duration = part.runtimeTicks / TICKS_PER_SECOND
            AudioTrack(
                    index = index,
                    startOffset = offset,
                    duration = duration,
                    title = part.name,
                    contentUrl = "$baseUrl/Audio/${part.id}/stream?static=true",
                    mimeType = mimeTypeFor(part.container),
                )
                .also { offset += duration }
        }
        return JellyfinAudiobookSession(
            sessionId = UUID.randomUUID().toString(),
            bookId = routeId.toString(),
            title = book.name,
            author = book.authorLine.ifEmpty { null },
            coverUrl = book.images.primary?.toString(),
            tracks = tracks,
            chapters = book.timeline(),
            partIds = parts.map { it.id },
            partRuntimeTicks = parts.map { it.runtimeTicks },
            localUris = localUris,
            libraryId = libraryId,
        )
    }
}
