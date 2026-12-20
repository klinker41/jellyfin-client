package com.makd.afinity.data.repository.home

import androidx.compose.runtime.Immutable
import com.makd.afinity.data.manager.MediaChangeBatch
import com.makd.afinity.data.models.extensions.primaryBlurHash
import com.makd.afinity.data.models.extensions.primaryImageUrl
import com.makd.afinity.data.models.media.AfinityCollection
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinitySeason
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.data.repository.FieldSets
import com.makd.afinity.data.repository.media.MediaRepository
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import timber.log.Timber

@Immutable
@Serializable
data class HomeShowSeasonCover(val imageUrl: String, val blurHash: String? = null)

fun resolveHomeShowSeasonCover(
    seasons: List<AfinitySeason>,
    includedEpisodeIds: Set<UUID>? = null,
): HomeShowSeasonCover? {
    val unwatchedSeasons = seasons.filter { season ->
        if (season.missing) return@filter false
        when {
            includedEpisodeIds != null ->
                season.episodes.any { ep ->
                    !ep.missing && !ep.played && ep.id in includedEpisodeIds
                }
            season.episodes.isNotEmpty() -> season.episodes.any { ep -> !ep.missing && !ep.played }
            else -> !season.played && (season.unplayedItemCount ?: 0) > 0
        }
    }
    val singleSeason = unwatchedSeasons.singleOrNull() ?: return null
    val imageUrl = singleSeason.images.primaryImageUrl?.takeIf { it.isNotBlank() } ?: return null
    return HomeShowSeasonCover(
        imageUrl = imageUrl,
        blurHash = singleSeason.images.primaryBlurHash,
    )
}

fun resolveOfflineShowSeasonCovers(
    shows: List<AfinityShow>,
    downloadedItemIds: Set<UUID>,
): Map<UUID, HomeShowSeasonCover> {
    if (shows.isEmpty() || downloadedItemIds.isEmpty()) return emptyMap()
    val covers = HashMap<UUID, HomeShowSeasonCover>()
    for (show in shows) {
        val cover = resolveHomeShowSeasonCover(show.seasons, includedEpisodeIds = downloadedItemIds)
        if (cover != null) covers[show.id] = cover
    }
    return covers
}

fun collectHomeShowIds(
    latestTvSeries: List<AfinityShow>,
    separateTvSections: List<Pair<AfinityCollection, List<AfinityShow>>>,
    separateMixedSections: List<Pair<AfinityCollection, List<AfinityItem>>>,
): List<UUID> {
    val ids = LinkedHashSet<UUID>()
    for (show in latestTvSeries) {
        if (!show.played) ids.add(show.id)
    }
    for ((_, shows) in separateTvSections) {
        for (show in shows) {
            if (!show.played) ids.add(show.id)
        }
    }
    for ((_, items) in separateMixedSections) {
        for (item in items) {
            if (item is AfinityShow && !item.played) ids.add(item.id)
        }
    }
    return ids.toList()
}

fun affectedHomeShowIds(batch: MediaChangeBatch, homeShowIds: Collection<UUID>): List<UUID> {
    if (homeShowIds.isEmpty()) return emptyList()
    val hasRelevantChange =
        batch.changes.any { change ->
            change.isContentChange || change.userData != null || change.patch?.played != null
        }
    if (!hasRelevantChange) return emptyList()
    return homeShowIds.filter { showId ->
        batch.affects(showId) ||
            batch.changes.any { change ->
                change.parentItem?.id == showId ||
                    (change.updatedItem as? AfinityEpisode)?.seriesId == showId ||
                    (change.updatedItem as? AfinitySeason)?.seriesId == showId
            }
    }
}

internal class HomeShowSeasonCoverController(
    private val mediaRepository: MediaRepository,
    private val homeCacheRepository: HomeCacheRepository,
) {
    private val _covers = MutableStateFlow<Map<UUID, HomeShowSeasonCover>>(emptyMap())
    val covers: StateFlow<Map<UUID, HomeShowSeasonCover>> = _covers.asStateFlow()

    private val lock = Any()
    private val persistMutex = Mutex()
    private val perShowSeq = HashMap<UUID, Long>()
    private var sequence = 0L
    private val generation = AtomicLong(0L)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val mapSerializer = MapSerializer(String.serializer(), HomeShowSeasonCover.serializer())

    suspend fun restore(cacheKey: String) {
        val gen = generation.get()
        try {
            val raw = homeCacheRepository.getRaw(storageKey(cacheKey)) ?: return
            val decoded =
                json
                    .decodeFromString(mapSerializer, raw)
                    .mapNotNull { (key, value) ->
                        try {
                            UUID.fromString(key) to value
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                    }
                    .toMap()
            synchronized(lock) {
                if (generation.get() == gen && _covers.value.isEmpty()) {
                    _covers.value = decoded
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to restore home season covers")
        }
    }

    suspend fun refresh(showIds: Collection<UUID>, cacheKey: String?) {
        val gen: Long
        val callSeq: Long
        synchronized(lock) {
            gen = generation.get()
            callSeq = ++sequence
        }
        val distinctIds = showIds.distinct()
        if (distinctIds.isEmpty()) {
            val shouldPersist =
                synchronized(lock) {
                    if (generation.get() != gen) {
                        false
                    } else {
                        _covers.value =
                            _covers.value.filterKeys { (perShowSeq[it] ?: 0L) > callSeq }
                        true
                    }
                }
            if (shouldPersist) persistLatest(cacheKey, gen)
            return
        }
        val fetched = fetchSeasons(distinctIds)
        val shouldPersist =
            synchronized(lock) {
                if (generation.get() != gen) {
                    false
                } else {
                    val current = _covers.value
                    val updated = HashMap<UUID, HomeShowSeasonCover>()
                    // Preserve any entries updated/added by newer concurrent calls.
                    for ((id, cover) in current) {
                        if ((perShowSeq[id] ?: 0L) > callSeq) {
                            updated[id] = cover
                        }
                    }
                    for (id in distinctIds) {
                        if ((perShowSeq[id] ?: 0L) > callSeq) continue
                        perShowSeq[id] = callSeq
                        val seasons = fetched[id].orEmpty()
                        if (seasons.isNotEmpty()) {
                            val resolved = resolveHomeShowSeasonCover(seasons)
                            if (resolved != null) updated[id] = resolved
                        } else {
                            current[id]?.let { updated[id] = it }
                        }
                    }
                    _covers.value = updated
                    true
                }
            }
        if (shouldPersist) persistLatest(cacheKey, gen)
    }

    suspend fun refreshShows(showIds: Collection<UUID>, cacheKey: String?) {
        val distinctIds = showIds.distinct()
        if (distinctIds.isEmpty()) return
        val gen: Long
        val callSeq: Long
        synchronized(lock) {
            gen = generation.get()
            callSeq = ++sequence
        }
        val fetched = fetchSeasons(distinctIds)
        val changed =
            synchronized(lock) {
                if (generation.get() != gen) {
                    false
                } else {
                    val current = _covers.value
                    var modified = false
                    val next = current.toMutableMap()
                    for (id in distinctIds) {
                        if ((perShowSeq[id] ?: 0L) > callSeq) continue
                        val seasons = fetched[id].orEmpty()
                        if (seasons.isNotEmpty()) {
                            perShowSeq[id] = callSeq
                            val resolved = resolveHomeShowSeasonCover(seasons)
                            if (resolved != null) {
                                if (next[id] != resolved) {
                                    next[id] = resolved
                                    modified = true
                                }
                            } else if (next.remove(id) != null) {
                                modified = true
                            }
                        }
                    }
                    if (modified) _covers.value = next
                    modified
                }
            }
        if (changed) persistLatest(cacheKey, gen)
    }

    fun removeShows(predicate: (UUID) -> Boolean) {
        synchronized(lock) {
            val current = _covers.value
            val removedIds = current.keys.filter(predicate)
            if (removedIds.isEmpty()) return
            val seq = ++sequence
            for (id in removedIds) {
                perShowSeq[id] = seq
            }
            _covers.value = current.filterKeys { !predicate(it) }
        }
    }

    fun clear() {
        synchronized(lock) {
            generation.incrementAndGet()
            perShowSeq.clear()
            _covers.value = emptyMap()
        }
    }

    private suspend fun fetchSeasons(showIds: List<UUID>): Map<UUID, List<AfinitySeason>> {
        val semaphore = Semaphore(MAX_CONCURRENT_REQUESTS)
        return coroutineScope {
            showIds
                .map { id ->
                    async {
                        semaphore.withPermit {
                            val seasons =
                                try {
                                    mediaRepository.getSeasons(id, FieldSets.SEASON_CARDS)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Timber.w(e, "Failed to fetch seasons for home cover: $id")
                                    emptyList()
                                }
                            id to seasons
                        }
                    }
                }
                .awaitAll()
                .toMap()
        }
    }

    private suspend fun persistLatest(cacheKey: String?, gen: Long) {
        if (cacheKey == null) return
        persistMutex.withLock {
            val snapshot =
                synchronized(lock) { if (generation.get() != gen) null else _covers.value }
                    ?: return
            try {
                val encoded =
                    json.encodeToString(
                        mapSerializer,
                        snapshot.mapKeys { (id, _) -> id.toString() },
                    )
                homeCacheRepository.putRaw(storageKey(cacheKey), encoded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed to persist home season covers")
            }
        }
    }

    companion object {
        const val MAX_CONCURRENT_REQUESTS = 6

        fun storageKey(cacheKey: String): String = "home_season_covers_$cacheKey"
    }
}
