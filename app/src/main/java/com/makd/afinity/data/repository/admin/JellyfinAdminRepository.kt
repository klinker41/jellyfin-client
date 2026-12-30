package com.makd.afinity.data.repository.admin

import android.net.Uri
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.MediaRefreshBus
import com.makd.afinity.data.manager.RefreshTrigger
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.admin.AdminPermissionDeniedException
import com.makd.afinity.data.models.admin.AdminRequestStillRunningException
import com.makd.afinity.data.models.admin.CollectionChoice
import com.makd.afinity.data.models.admin.DeleteSummary
import com.makd.afinity.data.store.QueryInvalidator
import com.makd.afinity.data.store.QueryKey
import com.makd.afinity.di.DownloadClient
import com.makd.afinity.util.redactSecrets
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.exception.TimeoutException
import org.jellyfin.sdk.api.operations.CollectionApi
import org.jellyfin.sdk.api.operations.LibraryApi
import org.jellyfin.sdk.api.operations.SystemApi
import org.jellyfin.sdk.api.operations.VideoApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MetadataRefreshMode
import timber.log.Timber

private const val COLLECTION_THUMB_WIDTH = 120
private val APPLY_ACCEPTED_AFTER = 20.seconds
private const val FFMPEG_LOG_PREFIX = "FFmpeg."
private const val FAILURE_LOG_MAX_BYTES = 256 * 1024L
private const val FAILURE_REASON_MAX_CHARS = 200
private val FFMPEG_ERROR_LINE =
    Regex("(?i)error|failed|invalid|denied|refused|not found|unable|forbidden")
private val FFMPEG_CONTEXT_PREFIX = Regex("^\\[[^\\]]+\\]\\s*")
private val FFMPEG_GENERIC_LINES = setOf("Conversion failed!")

private fun ffmpegFailureLine(log: String): String? =
    log.lineSequence()
        .map { it.trim() }
        .filter {
            it.isNotEmpty() && it !in FFMPEG_GENERIC_LINES && FFMPEG_ERROR_LINE.containsMatchIn(it)
        }
        .lastOrNull()
        ?.replace(FFMPEG_CONTEXT_PREFIX, "")
        ?.take(FAILURE_REASON_MAX_CHARS)

@Singleton
class JellyfinAdminRepository
@Inject
constructor(
    private val sessionManager: SessionManager,
    private val adminChangeBroadcaster: AdminChangeBroadcaster,
    private val queryInvalidator: QueryInvalidator,
    @param:DownloadClient private val downloadClient: OkHttpClient,
    private val mediaRefreshBus: MediaRefreshBus,
) : AdminRepository {

    private fun getApiClient() = sessionManager.getCurrentApiClient()

    private fun getUserId(): UUID? = sessionManager.currentSession.value?.userId

    override suspend fun refreshItem(
        itemId: String,
        metadataRefreshMode: String,
        imageRefreshMode: String,
        replaceAllMetadata: Boolean,
        replaceAllImages: Boolean,
        regenerateTrickplay: Boolean,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val api =
                    LibraryApi(
                        getApiClient()
                            ?: return@withContext Result.failure(
                                IllegalStateException("No API client"),
                            ),
                    )
                api.refreshItem(
                    itemId = UUID.fromString(itemId),
                    metadataRefreshMode =
                        MetadataRefreshMode.fromNameOrNull(metadataRefreshMode)
                            ?: MetadataRefreshMode.DEFAULT,
                    imageRefreshMode =
                        MetadataRefreshMode.fromNameOrNull(imageRefreshMode)
                            ?: MetadataRefreshMode.DEFAULT,
                    replaceAllMetadata = replaceAllMetadata,
                    replaceAllImages = replaceAllImages,
                    regenerateTrickplay = regenerateTrickplay,
                )
                Result.success(Unit)
            } catch (e: ApiClientException) {
                Timber.e(e, "Failed to refresh item $itemId")
                Result.failure(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Unexpected error refreshing item $itemId")
                Result.failure(e)
            }
        }

    override suspend fun canDeleteItem(itemId: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val apiClient = getApiClient() ?: return@withContext false
                val userId = getUserId() ?: return@withContext false
                LibraryApi(apiClient)
                    .getItem(userId = userId, itemId = UUID.fromString(itemId))
                    .content
                    .canDelete == true
            } catch (e: ApiClientException) {
                Timber.e(e, "Failed to check delete permission for $itemId")
                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Unexpected error checking delete permission for $itemId")
                false
            }
        }

    override suspend fun getDeleteSummary(itemId: String): DeleteSummary? =
        withContext(Dispatchers.IO) {
            try {
                val apiClient = getApiClient() ?: return@withContext null
                val userId = getUserId() ?: return@withContext null
                val dto =
                    LibraryApi(apiClient)
                        .getItems(
                            userId = userId,
                            ids = listOf(UUID.fromString(itemId)),
                            fields =
                                listOf(
                                    ItemFields.PATH,
                                    ItemFields.CHILD_COUNT,
                                    ItemFields.RECURSIVE_ITEM_COUNT,
                                ),
                        )
                        .content
                        .items
                        .firstOrNull() ?: return@withContext null
                DeleteSummary(
                    path = dto.path,
                    childCount = dto.childCount ?: 0,
                    recursiveItemCount = dto.recursiveItemCount ?: 0,
                )
            } catch (e: ApiClientException) {
                Timber.e(e, "Failed to load delete summary for $itemId")
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Unexpected error loading delete summary for $itemId")
                null
            }
        }

    override suspend fun deleteItem(
        itemId: String,
        tmdbId: Int?,
        isMovie: Boolean?,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            val started = TimeSource.Monotonic.markNow()
            try {
                val apiClient =
                    sessionManager.getBackgroundApiClient()
                        ?: return@withContext Result.failure(IllegalStateException("No API client"))
                LibraryApi(apiClient).deleteItem(itemId = UUID.fromString(itemId))
                adminChangeBroadcaster.notifyItemDeleted(itemId, tmdbId, isMovie)
                Result.success(Unit)
            } catch (e: TimeoutException) {
                Timber.e(e, "Timed out deleting item $itemId")
                if (started.elapsedNow() >= APPLY_ACCEPTED_AFTER) {
                    Result.failure(AdminRequestStillRunningException(e))
                } else {
                    Result.failure(e)
                }
            } catch (e: InvalidStatusException) {
                Timber.e(e, "Failed to delete item $itemId")
                if (e.status == 401 || e.status == 403) {
                    Result.failure(AdminPermissionDeniedException(e))
                } else {
                    Result.failure(e)
                }
            } catch (e: ApiClientException) {
                Timber.e(e, "Failed to delete item $itemId")
                Result.failure(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Unexpected error deleting item $itemId")
                Result.failure(e)
            }
        }

    override suspend fun mergeVersions(itemIds: List<String>): Result<Unit> =
        collectionResult("Failed to group ${itemIds.size} versions") { apiClient ->
            VideoApi(apiClient).mergeVersions(ids = itemIds.map(UUID::fromString))
            itemIds.forEach(adminChangeBroadcaster::notifyItemChanged)
            mediaRefreshBus.emit(RefreshTrigger.LIBRARY_CHANGED)
        }

    override suspend fun splitVersions(itemId: String): Result<Unit> =
        collectionResult("Failed to split the versions of $itemId") { apiClient ->
            VideoApi(apiClient).deleteAlternateSources(itemId = UUID.fromString(itemId))
            adminChangeBroadcaster.notifyItemChanged(itemId)
            mediaRefreshBus.emit(RefreshTrigger.LIBRARY_CHANGED)
        }

    override suspend fun getCollections(): Result<List<CollectionChoice>> =
        collectionResult("Failed to load collections") { apiClient ->
            val imageBase = sessionManager.currentSession.value?.imageBase.orEmpty().trimEnd('/')
            LibraryApi(apiClient)
                .getItems(
                    userId = getUserId(),
                    recursive = true,
                    includeItemTypes = listOf(BaseItemKind.BOX_SET),
                    sortBy = listOf(ItemSortBy.SORT_NAME),
                    fields = listOf(ItemFields.CHILD_COUNT),
                    enableTotalRecordCount = false,
                )
                .content
                .items
                .map { dto ->
                    val tag = dto.imageTags?.get(ImageType.PRIMARY)
                    CollectionChoice(
                        id = dto.id.toString(),
                        name = dto.name.orEmpty(),
                        itemCount = dto.childCount,
                        imageUrl =
                            if (imageBase.isNotEmpty() && tag != null) {
                                "$imageBase/Items/${dto.id}/Images/Primary" +
                                    "?maxWidth=$COLLECTION_THUMB_WIDTH&quality=90&format=webp&tag=$tag"
                            } else null,
                    )
                }
        }

    override suspend fun createCollection(
        name: String,
        itemIds: List<String>,
        searchMetadata: Boolean,
    ): Result<String> =
        collectionResult("Failed to create collection") { apiClient ->
            val created =
                CollectionApi(apiClient)
                    .createCollection(name = name, ids = itemIds, isLocked = !searchMetadata)
                    .content
            announceMembership(created.id, itemIds)
            created.id.toString()
        }

    override suspend fun addToCollection(
        collectionId: String,
        itemIds: List<String>,
    ): Result<Unit> =
        collectionResult("Failed to add to collection $collectionId") { apiClient ->
            CollectionApi(apiClient)
                .addToCollection(
                    collectionId = UUID.fromString(collectionId),
                    ids = itemIds.map(UUID::fromString),
                )
            announceMembership(UUID.fromString(collectionId), itemIds)
        }

    override suspend fun removeFromCollection(
        collectionId: String,
        itemIds: List<String>,
    ): Result<Unit> =
        collectionResult("Failed to remove from collection $collectionId") { apiClient ->
            CollectionApi(apiClient)
                .removeFromCollection(
                    collectionId = UUID.fromString(collectionId),
                    ids = itemIds.map(UUID::fromString),
                )
            announceMembership(UUID.fromString(collectionId), itemIds)
        }

    override suspend fun getTranscodeFailureReason(
        mediaSourceId: String,
        since: LocalDateTime,
    ): String? =
        withContext(Dispatchers.IO) {
            val apiClient = getApiClient() ?: return@withContext null
            val key = "_${mediaSourceId.replace("-", "").lowercase()}_"
            val logs =
                try {
                    SystemApi(apiClient).getServerLogs().content
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Failed to list server logs for transcode failure")
                    return@withContext null
                }
            val log =
                logs
                    .filter {
                        it.name.startsWith(FFMPEG_LOG_PREFIX) &&
                            key in it.name.lowercase() &&
                            it.dateModified >= since &&
                            it.size <= FAILURE_LOG_MAX_BYTES
                    }
                    .maxByOrNull { it.dateModified } ?: return@withContext null
            val text = readLogText(apiClient, log.name) ?: return@withContext null
            ffmpegFailureLine(text)?.let(::redactSecrets)
        }

    private fun readLogText(apiClient: ApiClient, name: String): String? {
        val baseUrl = apiClient.baseUrl ?: return null
        return try {
            val request =
                Request.Builder()
                    .url("$baseUrl/System/Logs/Log?name=${Uri.encode(name)}")
                    .header(
                        "Authorization",
                        "MediaBrowser Token=\"${apiClient.accessToken ?: ""}\"",
                    )
                    .build()
            downloadClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to read server log $name")
            null
        }
    }

    private fun announceMembership(collectionId: UUID, itemIds: List<String>) {
        adminChangeBroadcaster.notifyMembershipChanged(collectionId.toString())
        queryInvalidator.invalidate(
            buildSet {
                add(QueryKey.BoxSetChildren(collectionId))
                itemIds.forEach { raw ->
                    runCatching { UUID.fromString(raw) }
                        .getOrNull()
                        ?.let { add(QueryKey.ContainingBoxSets(it)) }
                }
            },
        )
    }

    private suspend fun <T> collectionResult(
        failure: String,
        block: suspend (ApiClient) -> T,
    ): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                val apiClient =
                    getApiClient()
                        ?: return@withContext Result.failure(IllegalStateException("No API client"))
                Result.success(block(apiClient))
            } catch (e: InvalidStatusException) {
                Timber.e(e, failure)
                if (e.status == 401 || e.status == 403) {
                    Result.failure(AdminPermissionDeniedException(e))
                } else {
                    Result.failure(e)
                }
            } catch (e: ApiClientException) {
                Timber.e(e, failure)
                Result.failure(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, failure)
                Result.failure(e)
            }
        }
}
