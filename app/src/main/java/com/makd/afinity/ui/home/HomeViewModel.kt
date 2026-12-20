package com.makd.afinity.ui.home

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.makd.afinity.R
import com.makd.afinity.data.audiobooks.AudiobookDownloadStore
import com.makd.afinity.data.books.BookMetadataStore
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.MediaChangeManager
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.UnreachableReason
import com.makd.afinity.data.manager.resolveTargetItem
import com.makd.afinity.data.models.common.SortBy
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.extensions.toAfinityItem
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.AfinityBook
import com.makd.afinity.data.models.media.AfinityCollection
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.AfinitySeason
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.data.models.media.AfinityVideo
import com.makd.afinity.data.models.media.ItemFilterCriteria
import com.makd.afinity.data.models.media.groupedIntoBooks
import com.makd.afinity.data.models.music.AfinityAlbum
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.podcasts.ContinueListeningEntry
import com.makd.afinity.data.podcasts.syncStorePodcastTracks
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.PlaybackRow
import com.makd.afinity.data.repository.auth.AuthRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.download.JellyfinDownloadRepository
import com.makd.afinity.data.repository.home.HomeShowSeasonCover
import com.makd.afinity.data.repository.home.resolveOfflineShowSeasonCovers
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.userdata.UserDataRepository
import com.makd.afinity.data.storage.StorageLocationProvider
import com.makd.afinity.data.store.ItemProjection
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.data.workers.HomeDataReloadWorker
import com.makd.afinity.player.ContinueListeningQueue
import com.makd.afinity.ui.components.EpisodeSelection
import com.makd.afinity.ui.item.delegates.ItemUserDataDelegate
import com.makd.afinity.ui.player.PlayerLauncher
import com.makd.afinity.ui.utils.IntentUtils
import com.makd.afinity.util.requireServerNetwork
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HomeViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val appDataRepository: AppDataRepository,
    private val userDataRepository: UserDataRepository,
    private val databaseRepository: DatabaseRepository,
    private val downloadRepository: DownloadRepository,
    private val storageLocationProvider: StorageLocationProvider,
    private val offlineModeManager: OfflineModeManager,
    private val authRepository: AuthRepository,
    private val mediaRepository: MediaRepository,
    private val mediaChangeManager: MediaChangeManager,
    private val itemUserDataDelegate: ItemUserDataDelegate,
    private val downloadPermissions: DownloadPermissions,
    private val itemStore: ItemStore,
    private val bookMetadataStore: BookMetadataStore,
    private val audiobookDownloadStore: AudiobookDownloadStore,
    private val continueListeningQueue: ContinueListeningQueue,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())

    val isDownloadAllowedByServer: StateFlow<Boolean> = downloadPermissions.isAllowedByServer

    val canDownloadOnNetwork: StateFlow<Boolean> = downloadPermissions.isAllowedOnNetwork

    val uiState: StateFlow<HomeUiState> =
        itemStore.project(viewModelScope, _uiState) { state -> projectHome(state) }
    private val _isFetchingRandomItem = MutableStateFlow(false)
    val isFetchingRandomItem: StateFlow<Boolean> = _isFetchingRandomItem.asStateFlow()

    private var libraryContentReloadJob: Job? = null
    private var trailerJob: Job? = null

    private var lastHomeRefreshedAt = 0L

    init {
        viewModelScope.launch {
            var hasEverLoaded = false
            appDataRepository.isInitialDataLoaded.collect { isLoaded ->
                if (!isLoaded) {
                    if (!hasEverLoaded) return@collect
                    Timber.d(
                        "Data cleared detected (Session Switch/Clear), resetting HomeViewModel UI state",
                    )
                    _uiState.update { HomeUiState() }
                } else {
                    hasEverLoaded = true
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }

        viewModelScope.launch {
            appDataRepository.heroCarouselItems.collect { heroItems ->
                _uiState.update { it.copy(heroCarouselItems = heroItems) }
            }
        }

        viewModelScope.launch {
            appDataRepository.heroLoaded.collect { loaded ->
                _uiState.update { it.copy(heroLoaded = loaded) }
            }
        }

        viewModelScope.launch {
            mediaRepository.getContinueWatchingFlow().collect { items ->
                lastHomeRefreshedAt = System.currentTimeMillis()
                _uiState.update { it.copy(continueWatching = items.distinctItems()) }
            }
        }

        viewModelScope.launch {
            mediaRepository.continueReading.collect { books ->
                _uiState.update { it.copy(continueReading = books.distinctItems()) }
            }
        }

        viewModelScope.launch {
            mediaRepository.continueListening.collect { books ->
                _uiState.update { it.copy(continueListening = books.distinctItems()) }
            }
        }

        viewModelScope.launch {
            mediaRepository.continueListeningPodcasts.collect { tracks ->
                val distinct = tracks.distinctBy { t -> t.id }
                syncStorePodcastTracks(itemStore, distinct.filter { it.localFilePath == null })
                _uiState.update { it.copy(continueListeningPodcasts = distinct) }
            }
        }

        viewModelScope.launch {
            appDataRepository.loadedPlaybackRows.collect { rows ->
                _uiState.update { it.copy(loadedPlaybackRows = rows) }
            }
        }

        viewModelScope.launch {
            appDataRepository.latestBookSections.collect { sections ->
                _uiState.update {
                    it.copy(
                        latestBookSections = sections.distinctSections(),
                        bookLibraryIds = sections.mapTo(HashSet()) { (library, _) -> library.id },
                    )
                }
            }
        }

        viewModelScope.launch {
            appDataRepository.latestAudiobookSections.collect { sections ->
                _uiState.update { it.copy(latestAudiobookSections = sections.distinctSections()) }
            }
        }

        viewModelScope.launch {
            appDataRepository.latestPodcastSections.collect { sections ->
                _uiState.update {
                    it.copy(
                        latestPodcastSections =
                            sections.map { (library, tracks) ->
                                library to tracks.distinctBy { t -> t.id }
                            },
                    )
                }
            }
        }

        viewModelScope.launch {
            appDataRepository.latestHomeVideoSections.collect { sections ->
                _uiState.update { it.copy(latestHomeVideoSections = sectionsForDisplay(sections)) }
            }
        }

        viewModelScope.launch {
            appDataRepository.latestMusicVideoSections.collect { sections ->
                val musicVideoSections = sections.mapNotNull { (library, items) ->
                    items
                        .filterIsInstance<AfinityMusicVideo>()
                        .distinctItems()
                        .takeIf { it.isNotEmpty() }
                        ?.let { library to it }
                }
                _uiState.update { it.copy(latestMusicVideoSections = musicVideoSections) }
            }
        }

        viewModelScope.launch {
            mediaRepository.getNextUpFlow().collect { items ->
                _uiState.update { it.copy(nextUp = items.distinctItems(), nextUpLoaded = true) }
            }
        }

        viewModelScope.launch {
            appDataRepository.latestMovies.collect { latestMovies ->
                _uiState.update { it.copy(latestMovies = latestMovies.unplayedForDisplay()) }
            }
        }

        viewModelScope.launch {
            appDataRepository.latestTvSeries.collect { latestTvSeries ->
                _uiState.update { it.copy(latestTvSeries = latestTvSeries.unplayedForDisplay()) }
            }
        }

        viewModelScope.launch {
            appDataRepository.showSeasonCovers.collect { covers ->
                _uiState.update { it.copy(showSeasonCovers = covers) }
            }
        }

        viewModelScope.launch {
            appDataRepository.separateMovieLibrarySections.collect { sections ->
                _uiState.update {
                    it.copy(separateMovieLibrarySections = sectionsForDisplay(sections))
                }
            }
        }

        viewModelScope.launch {
            appDataRepository.libraries.collect { libs ->
                _uiState.update { it.copy(libraries = libs) }
            }
        }

        viewModelScope.launch {
            appDataRepository.separateTvLibrarySections.collect { sections ->
                _uiState.update {
                    it.copy(separateTvLibrarySections = sectionsForDisplay(sections))
                }
            }
        }

        viewModelScope.launch {
            appDataRepository.separateMixedLibrarySections.collect { sections ->
                _uiState.update {
                    it.copy(separateMixedLibrarySections = sectionsForDisplay(sections))
                }
            }
        }

        viewModelScope.launch {
            combine(
                    appDataRepository.initialLoadFailed,
                    appDataRepository.libraries,
                    offlineModeManager.isOffline,
                ) { failed, libs, offline ->
                    failed && libs.isEmpty() && !offline
                }
                .distinctUntilChanged()
                .collect { showError ->
                    _uiState.update {
                        it.copy(
                            error =
                                if (showError) context.getString(R.string.home_load_failed)
                                else null,
                            isLoading = if (showError) false else it.isLoading,
                        )
                    }
                }
        }

        viewModelScope.launch {
            var previousIsOffline: Boolean? = null
            offlineModeManager.connectivity.collect { connectivity ->
                val isOffline = connectivity != Connectivity.Online
                Timber.d("Offline mode changed: $isOffline")
                _uiState.update {
                    it.copy(
                        isOffline = isOffline,
                        offlineReason = (connectivity as? Connectivity.ServerUnreachable)?.reason,
                        offlineContentLoaded = if (isOffline) it.offlineContentLoaded else false,
                    )
                }

                if (previousIsOffline == true && !isOffline) {
                    scheduleHomeDataReload()
                }
                previousIsOffline = isOffline
            }
        }
        viewModelScope.launch {
            combine(offlineModeManager.isOffline, authRepository.currentUser) { isOffline, user ->
                    isOffline to user?.id
                }
                .distinctUntilChanged()
                .flatMapLatest { (isOffline, userId) ->
                    if (isOffline && userId != null) {
                        combine(
                                downloadRepository.getCompletedDownloadsFlow(),
                                databaseRepository.getAllMusicTracksFlowByUser(userId),
                                databaseRepository.getAllUserDataFlow(userId),
                            ) { _, _, _ ->
                                userId
                            }
                            .debounce(300.milliseconds)
                    } else {
                        flowOf()
                    }
                }
                .collect { userId -> loadDownloadedContent(userId) }
        }

        viewModelScope.launch {
            mediaChangeManager.mediaChanges.collect { event ->
                val targetItem =
                    event.resolveTargetItem(
                        mediaRepository = mediaRepository,
                        heldItem = { id ->
                            uiState.value.heldItemById(id) ?: itemStore.get(id) as? AfinityItem
                        },
                    )

                var parentShowItem: AfinityItem? = null
                val trueSeriesId =
                    event.seriesId
                        ?: (targetItem as? AfinityEpisode)?.seriesId
                        ?: (targetItem as? AfinitySeason)?.seriesId
                if (
                    !event.isContentChange && trueSeriesId != null && trueSeriesId != targetItem?.id
                ) {
                    parentShowItem = event.parentItem?.takeIf { it.id == trueSeriesId }
                    if (parentShowItem == null) {
                        try {
                            parentShowItem = mediaRepository.getItemById(trueSeriesId)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.e(
                                e,
                                "Failed to resolve parent show for home patch: $trueSeriesId",
                            )
                        }
                    }
                }

                val isPlayed = (targetItem?.played == true) || (event.userData?.played == true)
                val idToRemove = targetItem?.id ?: event.itemId
                if (isPlayed) {
                    _uiState.update { state ->
                        state.copy(
                            continueWatching = state.continueWatching.removingItem(idToRemove),
                            continueReading = state.continueReading.removingItem(idToRemove),
                            continueListening =
                                state.continueListening.filterNot {
                                    it.id == idToRemove && !it.isGrouped
                                },
                            continueListeningPodcasts =
                                state.continueListeningPodcasts.filterNot { it.id == idToRemove },
                            latestPodcastSections =
                                state.latestPodcastSections.mapNotNull { (library, tracks) ->
                                    tracks
                                        .filterNot { it.id == idToRemove }
                                        .takeIf { it.isNotEmpty() }
                                        ?.let { library to it }
                                },
                            latestHomeVideoSections =
                                state.latestHomeVideoSections.mapNotNull { (library, items) ->
                                    items
                                        .filterNot { it.id == idToRemove }
                                        .takeIf { it.isNotEmpty() }
                                        ?.let { library to it }
                                },
                            nextUp = state.nextUp.removingItem(idToRemove),
                            latestMovies = state.latestMovies.removingItem(idToRemove),
                        )
                    }
                }

                parentShowItem?.let { show -> itemStore.put(show) }
            }
        }
    }

    private fun <T : AfinityItem> List<T>.unplayedForDisplay(): List<T> = filter {
        !it.played
    }
        .distinctItems()
        .take(AppDataRepository.LATEST_DISPLAYED)

    private fun <T : AfinityItem> List<T>.distinctItems(): List<T> {
        val seen = HashSet<UUID>(size)
        return if (all { seen.add(it.id) }) this else distinctBy { it.id }
    }

    private fun <T : AfinityItem> List<Pair<AfinityCollection, List<T>>>.distinctSections():
        List<Pair<AfinityCollection, List<T>>> = map { (library, items) ->
        library to items.distinctItems()
    }

    private fun <T : AfinityItem> sectionsForDisplay(
        sections: List<Pair<AfinityCollection, List<T>>>,
    ): List<Pair<AfinityCollection, List<T>>> = sections.mapNotNull { (library, items) ->
        val visible = items.unplayedForDisplay()
        if (visible.isEmpty()) null else library to visible
    }

    private fun <T : AfinityItem> List<T>.removingItem(id: UUID): List<T> =
        if (none { it.id == id }) this else filter { it.id != id }

    fun retryInitialLoad() {
        appDataRepository.retryInitialLoad()
    }

    private suspend fun loadDownloadedContent(userId: UUID) {
        try {
            Timber.d("Loading downloaded content for user: $userId")

            val completedDownloads = downloadRepository.getCompletedDownloadsFlow().first()
            val downloadedItemIds = completedDownloads.map { it.itemId }.toSet()
            val mountedVolumeIds = storageLocationProvider.mountedVolumeIds()
            val volumeByItemId = completedDownloads.associate { it.itemId to it.storageVolumeId }
            fun isItemUnavailable(itemId: UUID): Boolean {
                val volumeId = volumeByItemId[itemId] ?: return false
                return volumeId !in mountedVolumeIds
            }

            val downloadedMovies =
                databaseRepository.getAllMovies(userId).filter { movie ->
                    movie.id in downloadedItemIds
                }

            val allShows = databaseRepository.getAllShows(userId)
            val downloadedShows = allShows.filter { show ->
                show.seasons.any { season ->
                    season.episodes.any { episode -> episode.id in downloadedItemIds }
                }
            }

            val downloadedVideos: List<AfinityItem> =
                (databaseRepository.getAllVideos(userId) +
                        databaseRepository.getAllMusicVideos(userId))
                    .filter { video -> video.id in downloadedItemIds }
                    .sortedBy { it.name.lowercase() }

            Timber.d(
                "Found ${downloadedMovies.size} movies, ${downloadedShows.size} shows and ${downloadedVideos.size} videos with downloads",
            )

            val offlineContinueWatching = mutableListOf<AfinityItem>()

            downloadedMovies.forEach { movie ->
                if (movie.playbackPositionTicks > 0 && !movie.played) {
                    offlineContinueWatching.add(movie)
                }
            }

            downloadedVideos.forEach { video ->
                if (video.playbackPositionTicks > 0 && !video.played) {
                    offlineContinueWatching.add(video)
                }
            }

            allShows.forEach { show ->
                show.seasons.forEach { season ->
                    season.episodes.forEach { episode ->
                        if (
                            episode.playbackPositionTicks > 0 &&
                                !episode.played &&
                                episode.id in downloadedItemIds
                        ) {
                            offlineContinueWatching.add(episode)
                        }
                    }
                }
            }

            val sortedOfflineContinueWatching = offlineContinueWatching.sortedByDescending { item ->
                item.playbackPositionTicks
            }

            Timber.d(
                "Found ${sortedOfflineContinueWatching.size} items to continue watching offline",
            )

            val offlineNextUp = mutableListOf<AfinityEpisode>()
            downloadedShows.forEach { show ->
                val downloadedEpisodes =
                    show.seasons
                        .flatMap { season -> season.episodes }
                        .filter { it.id in downloadedItemIds && !isItemUnavailable(it.id) }
                        .sortedWith(compareBy({ it.parentIndexNumber }, { it.indexNumber }))
                val hasInProgress = downloadedEpisodes.any {
                    it.playbackPositionTicks > 0 && !it.played
                }
                if (!hasInProgress) {
                    downloadedEpisodes
                        .firstOrNull { !it.played && it.playbackPositionTicks == 0L }
                        ?.let { offlineNextUp.add(it) }
                }
            }

            Timber.d("Found ${offlineNextUp.size} next up episodes offline")

            val unavailableMovieIds =
                downloadedMovies.map { it.id }.filter { isItemUnavailable(it) }.toSet()
            val unavailableShowIds =
                downloadedShows
                    .filter { show ->
                        val downloadedEpisodeIds =
                            show.seasons
                                .flatMap { season -> season.episodes }
                                .map { it.id }
                                .filter { it in downloadedItemIds }
                        downloadedEpisodeIds.isNotEmpty() &&
                            downloadedEpisodeIds.all { isItemUnavailable(it) }
                    }
                    .map { it.id }
                    .toSet()
            val unavailableVideoIds =
                downloadedVideos.map { it.id }.filter { isItemUnavailable(it) }.toSet()
            val unavailableDownloadIds =
                unavailableMovieIds + unavailableShowIds + unavailableVideoIds

            val downloadedMusicTracks =
                databaseRepository.getAllMusicTracksByUser(userId).filter {
                    it.localFilePath != null
                }
            val downloadedTrackAlbumIds = downloadedMusicTracks.mapNotNull { it.albumId }.toSet()
            val downloadedMusicAlbums =
                databaseRepository.getAllMusicAlbumsByUser(userId).filter {
                    it.id in downloadedTrackAlbumIds
                }

            val downloadedBooks =
                completedDownloads
                    .filter { it.itemType == JellyfinDownloadRepository.BOOK_ITEM_TYPE }
                    .sortedByDescending { it.updatedAt }
                    .mapNotNull { bookMetadataStore.downloaded(it.itemId, userId)?.book }

            val downloadedJellyfinAudiobooks =
                audiobookDownloadStore.downloadedParts().groupedIntoBooks().sortedBy {
                    it.name.lowercase()
                }

            val offlineContinueReading =
                downloadedBooks
                    .filter { !it.played && it.playbackPositionTicks > 0 }
                    .sortedByDescending { it.lastPlayedDate }
            val offlineContinueListening =
                downloadedJellyfinAudiobooks
                    .filter { !it.played && it.playbackPositionTicks > 0 }
                    .sortedByDescending { it.lastPlayedDate }
            val offlineShowSeasonCovers =
                resolveOfflineShowSeasonCovers(downloadedShows, downloadedItemIds)

            _uiState.update {
                it.copy(
                    downloadedMovies = downloadedMovies.distinctItems(),
                    downloadedShows = downloadedShows.distinctItems(),
                    offlineShowSeasonCovers = offlineShowSeasonCovers,
                    downloadedVideos = downloadedVideos.distinctItems(),
                    downloadedBooks = downloadedBooks.distinctItems(),
                    downloadedJellyfinAudiobooks = downloadedJellyfinAudiobooks.distinctItems(),
                    offlineContinueWatching = sortedOfflineContinueWatching.distinctItems(),
                    offlineNextUp = offlineNextUp.distinctItems(),
                    offlineContinueReading = offlineContinueReading.distinctItems(),
                    offlineContinueListening = offlineContinueListening.distinctItems(),
                    downloadedMusicAlbums = downloadedMusicAlbums,
                    downloadedMusicTracks = downloadedMusicTracks,
                    unavailableDownloadIds = unavailableDownloadIds,
                    offlineContentLoaded = true,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to load downloaded content")
        }
    }

    private val episodeSelection =
        EpisodeSelection(
            scope = viewModelScope,
            mediaRepository = mediaRepository,
            userDataRepository = userDataRepository,
            itemUserDataDelegate = itemUserDataDelegate,
            downloadRepository = downloadRepository,
            isOffline = { offlineModeManager.isOffline.first() },
        )

    val selectedEpisode: StateFlow<AfinityEpisode?> = episodeSelection.selected

    val selectedEpisodeDownloadInfo: StateFlow<DownloadInfo?> = episodeSelection.downloadInfo

    fun selectEpisode(episode: AfinityEpisode) = episodeSelection.select(episode)

    fun clearSelectedEpisode() = episodeSelection.clear()

    suspend fun getRandomUnwatchedItem(): AfinityItem? {
        if (!_isFetchingRandomItem.compareAndSet(expect = false, update = true)) return null

        return try {
            mediaRepository
                .getItems(
                    includeItemTypes = listOf("Movie", "Series"),
                    sortBy = SortBy.RANDOM,
                    limit = 1,
                    criteria = ItemFilterCriteria(isPlayed = false),
                )
                .items
                .firstOrNull()
                ?.toAfinityItem(mediaRepository.getBaseUrl())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch random unwatched item")
            null
        } finally {
            _isFetchingRandomItem.value = false
        }
    }

    fun toggleEpisodeFavorite(episode: AfinityEpisode) = episodeSelection.toggleFavorite(episode)

    fun toggleEpisodeWatched(episode: AfinityEpisode) = episodeSelection.toggleWatched(episode)

    fun onPlayTrailerClick(context: Context, item: AfinityItem, onError: (Int) -> Unit) {
        Timber.d("Play trailer clicked: ${item.name}")
        if (trailerJob?.isActive == true) return
        val trailerUrl =
            when (item) {
                is AfinityMovie -> item.trailer
                is AfinityShow -> item.trailer
                is AfinityVideo -> item.trailer
                else -> null
            }
        trailerJob = viewModelScope.launch {
            val localTrailer =
                if (offlineModeManager.isCurrentlyOffline()) {
                    null
                } else {
                    withTimeoutOrNull(LOCAL_TRAILER_LOOKUP_TIMEOUT_MS.milliseconds) {
                        mediaRepository.getLocalTrailers(item.id).firstOrNull()
                    }
                }
            if (localTrailer != null && PlayerLauncher.launchTrailer(context, localTrailer)) {
                return@launch
            }
            IntentUtils.openYouTubeUrl(context, trailerUrl, onError)
        }
    }

    fun startContinueListening(entries: List<ContinueListeningEntry>, clickedIndex: Int) {
        continueListeningQueue.startFrom(entries, clickedIndex)
    }

    fun startContinueListeningAudiobooks(books: List<AfinityAudiobook>, clickedIndex: Int) {
        continueListeningQueue.startFromAudiobooks(books, clickedIndex)
    }

    fun onScreenResumed() {
        if (appDataRepository.lastUserDataChangedAt.value > lastHomeRefreshedAt) {
            viewModelScope.launch {
                appDataRepository.refreshPlaybackSections()
                lastHomeRefreshedAt = System.currentTimeMillis()
            }
        }
    }

    private fun scheduleHomeDataReload() {
        val request =
            OneTimeWorkRequestBuilder<HomeDataReloadWorker>()
                .setConstraints(Constraints.Builder().requireServerNetwork().build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_HOME_RELOAD, ExistingWorkPolicy.REPLACE, request)

        Timber.d("HomeDataReloadWorker scheduled")
    }

    companion object {
        private const val WORK_HOME_RELOAD = "home_data_reload"
        private const val LOCAL_TRAILER_LOOKUP_TIMEOUT_MS = 3_000L
    }
}

@Immutable
data class HomeUiState(
    val heroCarouselItems: List<AfinityItem> = emptyList(),
    val heroLoaded: Boolean = false,
    val continueWatching: List<AfinityItem> = emptyList(),
    val continueReading: List<AfinityBook> = emptyList(),
    val latestBookSections: List<Pair<AfinityCollection, List<AfinityBook>>> = emptyList(),
    val bookLibraryIds: Set<UUID> = emptySet(),
    val continueListening: List<AfinityAudiobook> = emptyList(),
    val continueListeningPodcasts: List<AfinityTrack> = emptyList(),
    val latestAudiobookSections: List<Pair<AfinityCollection, List<AfinityAudiobook>>> =
        emptyList(),
    val latestPodcastSections: List<Pair<AfinityCollection, List<AfinityTrack>>> = emptyList(),
    val latestHomeVideoSections: List<Pair<AfinityCollection, List<AfinityItem>>> = emptyList(),
    val latestMusicVideoSections: List<Pair<AfinityCollection, List<AfinityMusicVideo>>> =
        emptyList(),
    val offlineContinueWatching: List<AfinityItem> = emptyList(),
    val nextUp: List<AfinityEpisode> = emptyList(),
    val offlineNextUp: List<AfinityEpisode> = emptyList(),
    val offlineContinueReading: List<AfinityBook> = emptyList(),
    val offlineContinueListening: List<AfinityAudiobook> = emptyList(),
    val latestMovies: List<AfinityMovie> = emptyList(),
    val latestTvSeries: List<AfinityShow> = emptyList(),
    val showSeasonCovers: Map<UUID, HomeShowSeasonCover> = emptyMap(),
    val offlineShowSeasonCovers: Map<UUID, HomeShowSeasonCover> = emptyMap(),
    val nextUpLoaded: Boolean = false,
    val loadedPlaybackRows: Set<PlaybackRow> = emptySet(),
    val downloadedMovies: List<AfinityMovie> = emptyList(),
    val downloadedShows: List<AfinityShow> = emptyList(),
    val downloadedVideos: List<AfinityItem> = emptyList(),
    val downloadedBooks: List<AfinityBook> = emptyList(),
    val downloadedJellyfinAudiobooks: List<AfinityAudiobook> = emptyList(),
    val downloadedMusicAlbums: List<AfinityAlbum> = emptyList(),
    val downloadedMusicTracks: List<AfinityTrack> = emptyList(),
    val unavailableDownloadIds: Set<UUID> = emptySet(),
    val offlineContentLoaded: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null,
    val libraries: List<AfinityCollection> = emptyList(),
    val separateMovieLibrarySections: List<Pair<AfinityCollection, List<AfinityMovie>>> =
        emptyList(),
    val separateTvLibrarySections: List<Pair<AfinityCollection, List<AfinityShow>>> = emptyList(),
    val separateMixedLibrarySections: List<Pair<AfinityCollection, List<AfinityItem>>> =
        emptyList(),
    val isOffline: Boolean = false,
    val offlineReason: UnreachableReason? = null,
)

fun ItemProjection.projectHome(state: HomeUiState): HomeUiState {
    val hero = live(state.heroCarouselItems)
    val continueW = live(state.continueWatching)
    val continueR = live(state.continueReading)
    val bookSections = liveNested(state.latestBookSections, { it.second }, { p, l -> p.first to l })
    val continueL = live(state.continueListening)
    val continueLPodcasts = liveOwners(state.continueListeningPodcasts)
    val audiobookSections =
        liveNested(state.latestAudiobookSections, { it.second }, { p, l -> p.first to l })
    val podcastSections =
        liveNestedOwners(state.latestPodcastSections, { it.second }, { p, l -> p.first to l })
    val homeVideoSections =
        liveNested(state.latestHomeVideoSections, { it.second }, { p, l -> p.first to l })
    val musicVideoSections =
        liveNested(state.latestMusicVideoSections, { it.second }, { p, l -> p.first to l })
    val next = live(state.nextUp)
    val movies = live(state.latestMovies)
    val shows = live(state.latestTvSeries)
    val movieSections =
        liveNested(state.separateMovieLibrarySections, { it.second }, { p, l -> p.first to l })
    val showSections =
        liveNested(state.separateTvLibrarySections, { it.second }, { p, l -> p.first to l })
    val mixedSections =
        liveNested(state.separateMixedLibrarySections, { it.second }, { p, l -> p.first to l })

    val unchanged =
        hero === state.heroCarouselItems &&
            continueW === state.continueWatching &&
            continueR === state.continueReading &&
            bookSections === state.latestBookSections &&
            continueL === state.continueListening &&
            continueLPodcasts === state.continueListeningPodcasts &&
            audiobookSections === state.latestAudiobookSections &&
            podcastSections === state.latestPodcastSections &&
            homeVideoSections === state.latestHomeVideoSections &&
            musicVideoSections === state.latestMusicVideoSections &&
            next === state.nextUp &&
            movies === state.latestMovies &&
            shows === state.latestTvSeries &&
            movieSections === state.separateMovieLibrarySections &&
            showSections === state.separateTvLibrarySections &&
            mixedSections === state.separateMixedLibrarySections
    if (unchanged) return state

    return state.copy(
        heroCarouselItems = hero,
        continueWatching = continueW,
        continueReading = continueR,
        latestBookSections = bookSections,
        continueListening = continueL,
        continueListeningPodcasts = continueLPodcasts,
        latestAudiobookSections = audiobookSections,
        latestPodcastSections = podcastSections,
        latestHomeVideoSections = homeVideoSections,
        latestMusicVideoSections = musicVideoSections,
        nextUp = next,
        latestMovies = movies,
        latestTvSeries = shows,
        separateMovieLibrarySections = movieSections,
        separateTvLibrarySections = showSections,
        separateMixedLibrarySections = mixedSections,
    )
}

fun HomeUiState.heldItemById(id: UUID): AfinityItem? =
    continueWatching.firstOrNull { it.id == id }
        ?: nextUp.firstOrNull { it.id == id }
        ?: latestMovies.firstOrNull { it.id == id }
        ?: latestTvSeries.firstOrNull { it.id == id }
        ?: heroCarouselItems.firstOrNull { it.id == id }
        ?: separateMovieLibrarySections.firstNotNullOfOrNull { (_, movies) ->
            movies.firstOrNull { it.id == id }
        }
        ?: separateTvLibrarySections.firstNotNullOfOrNull { (_, shows) ->
            shows.firstOrNull { it.id == id }
        }
        ?: separateMixedLibrarySections.firstNotNullOfOrNull { (_, items) ->
            items.firstOrNull { it.id == id }
        }
        ?: latestHomeVideoSections.firstNotNullOfOrNull { (_, items) ->
            items.firstOrNull { it.id == id }
        }
