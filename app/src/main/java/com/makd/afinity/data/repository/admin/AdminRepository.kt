package com.makd.afinity.data.repository.admin

import com.makd.afinity.data.models.admin.CollectionChoice
import com.makd.afinity.data.models.admin.DeleteSummary
import java.time.LocalDateTime

interface AdminRepository {

    suspend fun refreshItem(
        itemId: String,
        metadataRefreshMode: String,
        imageRefreshMode: String,
        replaceAllMetadata: Boolean,
        replaceAllImages: Boolean,
        regenerateTrickplay: Boolean,
    ): Result<Unit>

    suspend fun canDeleteItem(itemId: String): Boolean

    suspend fun getDeleteSummary(itemId: String): DeleteSummary?

    suspend fun deleteItem(
        itemId: String,
        tmdbId: Int? = null,
        isMovie: Boolean? = null,
    ): Result<Unit>

    suspend fun mergeVersions(itemIds: List<String>): Result<Unit>

    suspend fun splitVersions(itemId: String): Result<Unit>

    suspend fun getCollections(): Result<List<CollectionChoice>>

    suspend fun createCollection(
        name: String,
        itemIds: List<String>,
        searchMetadata: Boolean,
    ): Result<String>

    suspend fun addToCollection(collectionId: String, itemIds: List<String>): Result<Unit>

    suspend fun removeFromCollection(collectionId: String, itemIds: List<String>): Result<Unit>

    suspend fun getTranscodeFailureReason(mediaSourceId: String, since: LocalDateTime): String?
}
