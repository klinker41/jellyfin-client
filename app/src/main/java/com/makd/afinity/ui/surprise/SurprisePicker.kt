package com.makd.afinity.ui.surprise

import com.makd.afinity.data.manager.DeviceFeatures
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.common.SortBy
import com.makd.afinity.data.models.extensions.primaryBlurHash
import com.makd.afinity.data.models.extensions.primaryImageUrl
import com.makd.afinity.data.models.extensions.toAfinityAlbum
import com.makd.afinity.data.models.extensions.toAfinityItem
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.AfinityBook
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.data.models.media.AfinityVideo
import com.makd.afinity.data.models.media.ItemFilterCriteria
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.FieldSets
import com.makd.afinity.data.repository.media.MediaRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind

const val SURPRISE_COUNT = 3

class SurprisePicker
@Inject
constructor(
    private val mediaRepository: MediaRepository,
    private val appDataRepository: AppDataRepository,
    private val deviceFeatures: DeviceFeatures,
) {

    suspend fun sources(): SurpriseSources {
        val jellyfinTypes = appDataRepository.libraries.value.map { it.type }.toSet()
        val hasMixed = CollectionType.Mixed in jellyfinTypes
        val hasBooks = CollectionType.Books in jellyfinTypes
        val types = buildList {
            if (hasMixed || CollectionType.Movies in jellyfinTypes) add(SurpriseType.MOVIE)
            if (hasMixed || CollectionType.TvShows in jellyfinTypes) add(SurpriseType.SHOW)
            if (hasBooks && deviceFeatures.books) add(SurpriseType.BOOK)
            if (jellyfinTypes.any { it in VIDEO_LIBRARIES }) add(SurpriseType.VIDEO)
            if (CollectionType.Music in jellyfinTypes) add(SurpriseType.ALBUM)
        }
        return SurpriseSources(types, hasBooks)
    }

    suspend fun hasJellyfinAudiobooks(): Boolean =
        fromJellyfin(setOf(SurpriseType.AUDIOBOOK), libraryId = null, limit = 1)
            .getOrDefault(emptyList())
            .isNotEmpty()

    suspend fun pick(
        scope: SurpriseScope,
        sources: SurpriseSources?,
        type: SurpriseType?,
    ): Result<List<SurprisePick>> =
        when (scope) {
            is SurpriseScope.JellyfinLibrary -> fromJellyfin(scope.types, scope.id, SURPRISE_COUNT)
            SurpriseScope.Everything ->
                when {
                    sources == null -> Result.success(emptyList())
                    type == null -> pickAnything(sources)
                    else -> pickType(type)
                }
        }

    private suspend fun pickAnything(sources: SurpriseSources): Result<List<SurprisePick>> =
        coroutineScope {
            val tall = sources.types.filter { it in SurpriseType.TALL }.randomOrNull()
            val queue = ArrayDeque(listOfNotNull(tall) + (sources.types - tall).shuffled())
            val found = mutableListOf<List<SurprisePick>>()
            var error: Throwable? = null
            while (found.size < SURPRISE_COUNT && queue.isNotEmpty()) {
                val batch =
                    List(minOf(SURPRISE_COUNT - found.size, queue.size)) { queue.removeFirst() }
                batch
                    .map { type -> async { pickType(requireNotNull(type)) } }
                    .awaitAll()
                    .forEach { answer ->
                        answer
                            .onSuccess { picks -> if (picks.isNotEmpty()) found += picks }
                            .onFailure { error = it }
                    }
            }
            val picks =
                (0 until SURPRISE_COUNT)
                    .flatMap { round -> found.mapNotNull { it.getOrNull(round) } }
                    .take(SURPRISE_COUNT)
                    .shuffled()
            error?.takeIf { picks.isEmpty() }?.let { Result.failure(it) } ?: Result.success(picks)
        }

    private suspend fun pickType(
        type: SurpriseType,
    ): Result<List<SurprisePick>> =
        fromJellyfin(setOf(type), libraryId = null, limit = SURPRISE_COUNT)

    private suspend fun fromJellyfin(
        types: Set<SurpriseType>,
        libraryId: UUID?,
        limit: Int,
    ): Result<List<SurprisePick>> =
        mediaRepository
            .getItemsResult(
                parentId = libraryId,
                includeItemTypes = types.flatMap { it.itemTypes },
                sortBy = SortBy.RANDOM,
                limit = limit,
                recursive = true,
                fields = FieldSets.SURPRISE_PICKS,
                criteria =
                    ItemFilterCriteria(isPlayed = if (SurpriseType.ALBUM in types) null else false),
            )
            .map { page ->
                val baseUrl = mediaRepository.getBaseUrl()
                page.items.mapNotNull { it.toPick(baseUrl) }.distinctBy { it.key }
            }

    private fun BaseItemDto.toPick(baseUrl: String): SurprisePick? {
        if (type != BaseItemKind.MUSIC_ALBUM) return toAfinityItem(baseUrl)?.toPick()
        val album = toAfinityAlbum(baseUrl)
        return SurprisePick(
            key = album.id.toString(),
            type = SurpriseType.ALBUM,
            title = album.name,
            target = SurpriseTarget.Album(album.id.toString()),
            imageUrl = album.images.primaryImageUrl,
            blurHash = album.images.primaryBlurHash,
            year = album.productionYear,
            creator = album.artist ?: album.artists.firstOrNull(),
        )
    }

    private fun AfinityItem.toPick(): SurprisePick? {
        val pick =
            SurprisePick(
                key = id.toString(),
                type = SurpriseType.MOVIE,
                title = name,
                target = SurpriseTarget.Item(this),
                imageUrl = images.primaryImageUrl,
                blurHash = images.primaryBlurHash,
            )
        return when (this) {
            is AfinityMovie ->
                pick.copy(
                    year = productionYear,
                    communityRating = communityRating,
                    criticRating = criticRating,
                )
            is AfinityShow ->
                pick.copy(
                    type = SurpriseType.SHOW,
                    year = productionYear,
                    communityRating = communityRating,
                )
            is AfinityBook ->
                pick.copy(
                    type = SurpriseType.BOOK,
                    year = productionYear,
                    creator = authorLine,
                )
            is AfinityVideo ->
                pick.copy(
                    type = SurpriseType.VIDEO,
                    year = productionYear,
                    communityRating = communityRating,
                    criticRating = criticRating,
                )
            is AfinityMusicVideo ->
                pick.copy(
                    type = SurpriseType.VIDEO,
                    year = productionYear,
                    creator = artists.firstOrNull(),
                    communityRating = communityRating,
                    criticRating = criticRating,
                )
            is AfinityAudiobook -> {
                val book = album?.trim()?.takeIf { it.isNotEmpty() }
                pick.copy(
                    key = book?.let { "$parentId/${it.lowercase()}" } ?: pick.key,
                    type = SurpriseType.AUDIOBOOK,
                    title = book ?: name,
                    year = productionYear,
                    creator = authorLine,
                )
            }
            else -> null
        }
    }

    private companion object {
        val VIDEO_LIBRARIES =
            setOf(CollectionType.HomeVideos, CollectionType.Photos, CollectionType.MusicVideos)
    }
}
