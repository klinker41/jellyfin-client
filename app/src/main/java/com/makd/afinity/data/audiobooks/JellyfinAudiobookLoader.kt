package com.makd.afinity.data.audiobooks

import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.extensions.toAfinityAudiobook
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.asBook
import com.makd.afinity.data.models.media.inPartOrder
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.FieldSets
import com.makd.afinity.data.repository.media.MediaRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber

internal fun List<AfinityAudiobook>.isCompleteDownload(): Boolean {
    if (isEmpty()) return false
    val expected = mapNotNull { it.bookPartCount }.maxOrNull() ?: return true
    return size >= expected
}

@Singleton
class JellyfinAudiobookLoader
@Inject
constructor(
    private val mediaRepository: MediaRepository,
    private val downloadStore: AudiobookDownloadStore,
    private val sessionManager: SessionManager,
    private val databaseRepository: DatabaseRepository,
) {

    suspend fun loadDownloadedParts(itemId: UUID): List<AfinityAudiobook>? =
        downloadStore.downloadedBookParts(itemId)

    suspend fun loadParts(
        itemId: UUID,
        offline: Boolean = false,
        preferDownloaded: Boolean = false,
    ): Result<List<AfinityAudiobook>?> {
        if (offline) return Result.success(downloadStore.downloadedBookParts(itemId))
        if (preferDownloaded) {
            val local = downloadStore.downloadedBookParts(itemId)
            if (local != null && local.isCompleteDownload()) {
                return Result.success(local)
            }
        }
        val baseUrl = mediaRepository.getBaseUrl()
        val online =
            mediaRepository.getItemResult(itemId, fields = FieldSets.AUDIOBOOK_DETAIL).map { dto ->
                val lead =
                    dto?.takeIf { it.type == BaseItemKind.AUDIO_BOOK }?.toAfinityAudiobook(baseUrl)
                lead?.let { applyPendingLocalProgress(partsOf(it, baseUrl)) }
            }
        if (online.isSuccess) {
            val parts = online.getOrNull() ?: return online
            val local = downloadStore.downloadedBookParts(itemId)
            if (!local.isNullOrEmpty()) {
                syncLocalUserData(parts)
                return Result.success(mergeLocalAssets(parts, local))
            }
            return online
        }
        val fallback = downloadStore.downloadedBookParts(itemId) ?: return online
        return Result.success(fallback)
    }

    private suspend fun syncLocalUserData(parts: List<AfinityAudiobook>) {
        val session = sessionManager.currentSession.value ?: return
        for (part in parts) {
            val existing = databaseRepository.getUserData(session.userId, part.id)
            if (existing?.toBeSynced == true) continue
            if (
                existing != null &&
                    existing.played == part.played &&
                    existing.playbackPositionTicks == part.playbackPositionTicks &&
                    existing.favorite == part.favorite
            ) {
                continue
            }
            databaseRepository.insertUserData(
                AfinityUserDataDto(
                    userId = session.userId,
                    itemId = part.id,
                    serverId = session.serverId,
                    played = part.played,
                    favorite = part.favorite,
                    likes = existing?.likes ?: false,
                    playbackPositionTicks = part.playbackPositionTicks,
                    toBeSynced = false,
                    playCount = existing?.playCount,
                    unplayedItemCount = existing?.unplayedItemCount,
                    lastPlayedAt = existing?.lastPlayedAt,
                ),
            )
        }
    }

    private fun mergeLocalAssets(
        parts: List<AfinityAudiobook>,
        local: List<AfinityAudiobook>,
    ): List<AfinityAudiobook> {
        val localById = local.associateBy { it.id }
        return parts.map { part ->
            val stored = localById[part.id] ?: return@map part
            val localPrimary = stored.images.primary?.takeIf { it.scheme == "file" }
            val mergedImages =
                if (localPrimary != null) part.images.copy(primary = localPrimary) else part.images
            val localPeopleById =
                stored.people
                    .filter { it.image.uri?.scheme == "file" }
                    .associateBy { it.id to it.type }
            val mergedPeople =
                if (localPeopleById.isEmpty()) {
                    part.people
                } else {
                    part.people.map { person ->
                        val localPerson = localPeopleById[person.id to person.type]
                        if (localPerson != null) {
                            person.copy(image = localPerson.image)
                        } else {
                            person
                        }
                    }
                }
            part.copy(images = mergedImages, people = mergedPeople)
        }
    }

    private suspend fun applyPendingLocalProgress(
        parts: List<AfinityAudiobook>,
    ): List<AfinityAudiobook> {
        val userId = sessionManager.currentSession.value?.userId ?: return parts
        return parts.map { part ->
            val local =
                try {
                    databaseRepository.getUserData(userId, part.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Could not read local progress for ${part.id}")
                    null
                }
            if (local != null && local.toBeSynced) {
                part.copy(
                    played = local.played,
                    playbackPositionTicks = local.playbackPositionTicks,
                )
            } else {
                part
            }
        }
    }

    suspend fun loadBook(
        itemId: UUID,
        offline: Boolean = false,
        preferDownloaded: Boolean = false,
    ): Result<AfinityAudiobook?> =
        loadParts(itemId, offline = offline, preferDownloaded = preferDownloaded).map {
            it?.asBook()
        }

    private suspend fun partsOf(lead: AfinityAudiobook, baseUrl: String): List<AfinityAudiobook> {
        val album = lead.album?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val parentId = lead.parentId
        if (album == null || parentId == null) return listOf(lead)
        val siblings =
            mediaRepository
                .getItemsResult(
                    parentId = parentId,
                    includeItemTypes = listOf("AUDIO_BOOK"),
                    fields = FieldSets.AUDIOBOOK_DETAIL,
                    recursive = false,
                )
                .getOrElse { e ->
                    if (e is CancellationException) throw e
                    Timber.w(e, "Could not load the other parts of ${lead.id}")
                    return listOf(lead)
                }
                .items
                .filter { it.type == BaseItemKind.AUDIO_BOOK }
                .map { it.toAfinityAudiobook(baseUrl) }
                .filter { it.album?.trim()?.lowercase() == album }
        val withLead = if (siblings.any { it.id == lead.id }) siblings else siblings + lead
        return withLead.inPartOrder()
    }
}
