package com.makd.afinity.data.repository

import android.content.Context
import com.makd.afinity.R
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.AdminChangeKind
import com.makd.afinity.data.manager.BackgroundWorkQueue
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.MediaChangeEvent
import com.makd.afinity.data.manager.MediaChangeManager
import com.makd.afinity.data.manager.MediaRefreshBus
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.RefreshTrigger
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.manager.UserImageStore
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.common.SortBy
import com.makd.afinity.data.models.extensions.toAfinityAudiobook
import com.makd.afinity.data.models.extensions.toAfinityBook
import com.makd.afinity.data.models.extensions.toAfinityItem
import com.makd.afinity.data.models.extensions.toAfinityMusicVideo
import com.makd.afinity.data.models.extensions.toAfinityTrack
import com.makd.afinity.data.models.extensions.toAfinityVideo
import com.makd.afinity.data.models.livetv.AfinityChannel
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.AfinityBook
import com.makd.afinity.data.models.media.AfinityBoxSet
import com.makd.afinity.data.models.media.AfinityCollection
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.AfinityPersonDetail
import com.makd.afinity.data.models.media.AfinityPhoto
import com.makd.afinity.data.models.media.AfinityPhotoAlbum
import com.makd.afinity.data.models.media.AfinitySeason
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.data.models.media.AfinityVideo
import com.makd.afinity.data.models.media.ItemFilterCriteria
import com.makd.afinity.data.models.media.groupedIntoBooks
import com.makd.afinity.data.models.media.withPatchedImages
import com.makd.afinity.data.models.media.withUserData
import com.makd.afinity.data.models.music.AfinityAlbum
import com.makd.afinity.data.models.music.AfinityArtist
import com.makd.afinity.data.models.music.AfinityPlaylist
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.podcasts.LATEST_PODCASTS_LIMIT
import com.makd.afinity.data.podcasts.PODCAST_EPISODE_FIELDS
import com.makd.afinity.data.podcasts.isPodcastLibrary
import com.makd.afinity.data.podcasts.podcastLibraries
import com.makd.afinity.data.podcasts.sortedByRecency
import com.makd.afinity.data.podcasts.syncLocalPodcastTracksMetadata
import com.makd.afinity.data.podcasts.syncStorePodcastTracks
import com.makd.afinity.data.repository.home.HomeCacheRepository
import com.makd.afinity.data.repository.home.HomeShowSeasonCover
import com.makd.afinity.data.repository.home.HomeShowSeasonCoverController
import com.makd.afinity.data.repository.home.affectedHomeShowIds
import com.makd.afinity.data.repository.home.collectHomeShowIds
import com.makd.afinity.data.repository.livetv.LiveTvRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.di.ApplicationScope
import com.makd.afinity.util.ItemIds
import com.makd.afinity.util.JellyfinImageUrlBuilder
import com.makd.afinity.util.perfTraceAsync
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import timber.log.Timber

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Singleton
class AppDataRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val preferencesRepository: PreferencesRepository,
    private val sessionManager: SessionManager,
    private val offlineModeManager: OfflineModeManager,
    private val userImageStore: UserImageStore,
    private val jellyfinImageUrlBuilder: JellyfinImageUrlBuilder,
    private val liveTvRepository: LiveTvRepository,
    private val serverRepository: ServerRepository,
    private val mediaRefreshBus: MediaRefreshBus,
    private val mediaChangeManager: MediaChangeManager,
    private val musicRepository: MusicRepository,
    private val homeCacheRepository: HomeCacheRepository,
    private val itemStore: ItemStore,
    private val adminChangeBroadcaster: AdminChangeBroadcaster,
    private val deletedItemsRepository: DeletedItemsRepository,
    private val databaseRepository: DatabaseRepository,
    private val backgroundWorkQueue: BackgroundWorkQueue,
    @ApplicationScope private val scope: CoroutineScope,
) {

    val userDataOverlay: StateFlow<Map<UUID, AfinityUserDataDto>> =
        sessionManager.currentSession
            .flatMapLatest { session ->
                if (session == null) {
                    flowOf(emptyMap())
                } else {
                    databaseRepository.getAllUserDataFlow(session.userId).map { rows ->
                        rows.associateBy { it.itemId }
                    }
                }
            }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    private var liveDataJob: Job? = null
    private var lastReinsertRefreshAt = 0L
    private var initialLoadJob: Deferred<Unit>? = null
    private val initialLoadMutex = Mutex()
    private val playbackSectionsMutex = Mutex()
    private var playbackSectionsRefreshedAt = 0L
    @Volatile private var latestRowsItemTotal: Int? = null
    private val _lastUserDataChangedAt = MutableStateFlow(0L)
    val lastUserDataChangedAt: StateFlow<Long> = _lastUserDataChangedAt.asStateFlow()

    private val _lastResyncAt = MutableStateFlow(0L)
    val lastResyncAt: StateFlow<Long> = _lastResyncAt.asStateFlow()

    private val _sessionCleared = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionCleared: SharedFlow<Unit> = _sessionCleared.asSharedFlow()

    private val _initialLoadFailed = MutableStateFlow(false)
    val initialLoadFailed: StateFlow<Boolean> = _initialLoadFailed.asStateFlow()

    private val _heroCarouselItems = MutableStateFlow<List<AfinityItem>>(emptyList())
    val heroCarouselItems: StateFlow<List<AfinityItem>> = _heroCarouselItems.asStateFlow()

    private val _heroLoaded = MutableStateFlow(false)
    val heroLoaded: StateFlow<Boolean> = _heroLoaded.asStateFlow()

    private val _libraries = MutableStateFlow<List<AfinityCollection>>(emptyList())
    val libraries: StateFlow<List<AfinityCollection>> = _libraries.asStateFlow()

    private val _separateMovieLibrarySections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityMovie>>>>(emptyList())
    val separateMovieLibrarySections: StateFlow<List<Pair<AfinityCollection, List<AfinityMovie>>>> =
        _separateMovieLibrarySections.asStateFlow()

    private val _separateTvLibrarySections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityShow>>>>(emptyList())
    val separateTvLibrarySections: StateFlow<List<Pair<AfinityCollection, List<AfinityShow>>>> =
        _separateTvLibrarySections.asStateFlow()

    private val _separateMixedLibrarySections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityItem>>>>(emptyList())
    val separateMixedLibrarySections: StateFlow<List<Pair<AfinityCollection, List<AfinityItem>>>> =
        _separateMixedLibrarySections.asStateFlow()

    private val showSeasonCoverController =
        HomeShowSeasonCoverController(mediaRepository, homeCacheRepository)
    val showSeasonCovers: StateFlow<Map<UUID, HomeShowSeasonCover>> =
        showSeasonCoverController.covers

    val userProfileImageUrl: StateFlow<String?> =
        sessionManager.currentSession
            .map { session ->
                if (session?.user != null && !session.user.primaryImageTag.isNullOrBlank()) {
                    userImageStore.localAvatar(session.user.id, session.user.primaryImageTag)
                        ?: jellyfinImageUrlBuilder.buildUserPrimaryImageUrl(
                            imageBase = session.imageBase,
                            userId = session.user.id.toString(),
                            tag = session.user.primaryImageTag,
                        )
                } else {
                    null
                }
            }
            .stateIn(
                scope = scope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null,
            )

    val userName: StateFlow<String?> =
        sessionManager.currentSession
            .map { session -> session?.user?.name }
            .stateIn(
                scope = scope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null,
            )

    init {
        scope.launch {
            sessionManager.currentSession
                .map { it?.user?.id to (it?.user?.primaryImageTag to it?.serverUrl) }
                .distinctUntilChanged()
                .collect { (userId, tagAndUrl) ->
                    val (tag, serverUrl) = tagAndUrl
                    if (userId != null && !tag.isNullOrBlank() && !serverUrl.isNullOrBlank()) {
                        userImageStore.cacheAvatar(userId, serverUrl, tag)
                    }
                }
        }

        scope.launch {
            adminChangeBroadcaster.itemDeleted.collect { event -> onItemDeleted(event.itemId) }
        }

        scope.launch {
            adminChangeBroadcaster.changes.collect { change ->
                val changedId =
                    try {
                        UUID.fromString(change.itemId)
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                if (changedId != null && change.kind != AdminChangeKind.DELETED) {
                    applyAdminItemChange(changedId)
                }
                if (
                    change.kind != AdminChangeKind.IMAGES &&
                        change.kind != AdminChangeKind.MEMBERSHIP
                ) {
                    refreshPlaybackSections()
                }
            }
        }

        scope.launch {
            mediaChangeManager.itemsRemoved.collect { itemIds ->
                onItemsDeleted(itemIds, notifyLibraryChange = false)
            }
        }

        scope.launch {
            mediaChangeManager.itemsAdded.collect { itemIds ->
                deletedItemsRepository.unmark(itemIds)
            }
        }
    }

    fun onItemDeleted(itemId: String) {
        onItemsDeleted(listOf(itemId))
    }

    fun onItemsDeleted(rawItemIds: List<String>, notifyLibraryChange: Boolean = true) {
        val itemIds = rawItemIds.mapNotNull { ItemIds.canonical(it) }.distinct()
        if (itemIds.isEmpty()) return
        scope.launch {
            try {
                deletedItemsRepository.mark(
                    itemIds,
                    sessionManager.currentSession.value?.serverId.orEmpty(),
                )

                homeCacheRepository.invalidateAll()

                val normalized = itemIds.mapNotNull { ItemIds.normalize(it) }.toSet()
                val matches: (UUID) -> Boolean = { id ->
                    ItemIds.normalize(id.toString()) in normalized
                }

                itemIds.forEach { itemId ->
                    mediaRepository.removeItemFromCache(itemId)
                }

                mediaRepository.invalidateAllCaches()

                _latestMovies.update { list -> list.filterNot { matches(it.id) } }
                _latestTvSeries.update { list -> list.filterNot { matches(it.id) } }
                showSeasonCoverController.removeShows(matches)
                _heroCarouselItems.update { list -> list.filterNot { matches(it.id) } }
                _separateMovieLibrarySections.update { list ->
                    list.map { (col, movies) -> col to movies.filterNot { matches(it.id) } }
                }
                _separateTvLibrarySections.update { list ->
                    list.map { (col, shows) -> col to shows.filterNot { matches(it.id) } }
                }
                _separateMixedLibrarySections.update { list ->
                    list.map { (col, items) -> col to items.filterNot { matches(it.id) } }
                }
                _latestHomeVideoSections.update { list ->
                    list.mapNotNull { (col, items) ->
                        items
                            .filterNot { matches(it.id) }
                            .takeIf { it.isNotEmpty() }
                            ?.let { col to it }
                    }
                }

                if (notifyLibraryChange) {
                    mediaChangeManager.notifyLibraryContentChanged(
                        "item_deleted",
                        removalOnly = true,
                    )
                }

                reloadHomeData()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error handling deletion of ${itemIds.size} item(s)")
            }
        }
    }

    private val _latestMovies = MutableStateFlow<List<AfinityMovie>>(emptyList())
    val latestMovies: StateFlow<List<AfinityMovie>> = _latestMovies.asStateFlow()

    private val _latestTvSeries = MutableStateFlow<List<AfinityShow>>(emptyList())
    val latestTvSeries: StateFlow<List<AfinityShow>> = _latestTvSeries.asStateFlow()

    private val _latestBookSections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityBook>>>>(emptyList())
    val latestBookSections: StateFlow<List<Pair<AfinityCollection, List<AfinityBook>>>> =
        _latestBookSections.asStateFlow()

    private val _latestAudiobookSections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityAudiobook>>>>(emptyList())
    val latestAudiobookSections: StateFlow<List<Pair<AfinityCollection, List<AfinityAudiobook>>>> =
        _latestAudiobookSections.asStateFlow()

    private val _latestPodcastSections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityTrack>>>>(emptyList())
    val latestPodcastSections: StateFlow<List<Pair<AfinityCollection, List<AfinityTrack>>>> =
        _latestPodcastSections.asStateFlow()

    private val _latestHomeVideoSections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityItem>>>>(emptyList())
    val latestHomeVideoSections: StateFlow<List<Pair<AfinityCollection, List<AfinityItem>>>> =
        _latestHomeVideoSections.asStateFlow()

    private val _latestMusicVideoSections =
        MutableStateFlow<List<Pair<AfinityCollection, List<AfinityItem>>>>(emptyList())
    val latestMusicVideoSections: StateFlow<List<Pair<AfinityCollection, List<AfinityItem>>>> =
        _latestMusicVideoSections.asStateFlow()

    private val bookShelfJson = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val _favoritesData = MutableStateFlow(FavoritesData())
    val favoritesData: StateFlow<FavoritesData> = _favoritesData.asStateFlow()

    private val _favoritesLoadFailed = MutableStateFlow(false)
    val favoritesLoadFailed: StateFlow<Boolean> = _favoritesLoadFailed.asStateFlow()

    private val _favoritesLoaded = MutableStateFlow(false)
    val favoritesLoaded: StateFlow<Boolean> = _favoritesLoaded.asStateFlow()

    private val _favoritesProbeCount = MutableStateFlow(0)

    val favoritesCountFlow: Flow<Int> =
        combine(_favoritesLoaded, favoritesData, _favoritesProbeCount) { loaded, data, probe ->
                if (loaded) data.totalCount() else probe
            }
            .distinctUntilChanged()

    private var favoritesLoadJob: Deferred<Unit>? = null
    private var navCountsJob: Job? = null
    private var favoritesRecountJob: Job? = null
    @Volatile private var backgroundRefreshJob: Job? = null
    @Volatile private var isBackgroundRefreshComplete = false

    private val _isInitialDataLoaded = MutableStateFlow(false)
    val isInitialDataLoaded: StateFlow<Boolean> = _isInitialDataLoaded.asStateFlow()

    private val _loadedAccountKey = MutableStateFlow<String?>(null)
    val loadedAccountKey: StateFlow<String?> = _loadedAccountKey.asStateFlow()

    private val _loadedPlaybackRows = MutableStateFlow<Set<PlaybackRow>>(emptySet())
    val loadedPlaybackRows: StateFlow<Set<PlaybackRow>> = _loadedPlaybackRows.asStateFlow()

    private val _homeEssentialsReady = MutableStateFlow(false)
    val homeEssentialsReady: StateFlow<Boolean> = _homeEssentialsReady.asStateFlow()

    private val isInitialLoadSkipped = MutableStateFlow(false)

    private val _loadingProgress = MutableStateFlow(0f)
    val loadingProgress: StateFlow<Float> = _loadingProgress.asStateFlow()

    private val _loadingPhase = MutableStateFlow("")
    val loadingPhase: StateFlow<String> = _loadingPhase.asStateFlow()

    private var currentSessionId: String? = null

    private var sessionSwitchJob: Job? = null

    init {
        scope.launch {
            sessionManager.currentSession.collect { session ->
                val newSessionId = session?.let { "${it.serverId}_${it.userId}" }

                if (
                    currentSessionId != null &&
                        newSessionId != currentSessionId &&
                        newSessionId != null
                ) {
                    Timber.d(
                        "Session changed from $currentSessionId to $newSessionId - clearing and reloading data",
                    )
                    sessionSwitchJob?.cancel()
                    sessionSwitchJob = scope.launch {
                        clearAllData()
                        if (!sessionManager.isServerReachable.value) {
                            skipInitialDataLoad()
                            return@launch
                        }
                        try {
                            loadInitialData()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to reload data after session switch")
                            giveUpInitialDataLoad()
                        }
                    }
                }

                currentSessionId = newSessionId
            }
        }

        scope.launch {
            serverRepository.currentBaseUrl
                .filter { it.isNotBlank() }
                .distinctUntilChanged()
                .drop(1)
                .collect { newUrl ->
                    if (!_isInitialDataLoaded.value) return@collect
                    if (
                        sessionManager.isSwitchingSession.value ||
                            _loadedAccountKey.value != currentCacheKey()
                    ) {
                        Timber.d(
                            "Server base URL changed to $newUrl during a session switch — deferring to the session reload",
                        )
                        return@collect
                    }
                    Timber.d("Server base URL changed to $newUrl — refreshing in place")
                    try {
                        refreshAfterAddressChange()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to refresh data after base URL change")
                    }
                }
        }

        scope.launch {
            isInitialLoadSkipped
                .flatMapLatest { if (it) offlineModeManager.connectivity else emptyFlow() }
                .collectLatest { connectivity ->
                    if (connectivity != Connectivity.Online) return@collectLatest
                    while (offlineModeManager.isCurrentlyOffline()) {
                        delay(OFFLINE_RECHECK_MS.milliseconds)
                    }
                    serverRepository.awaitSettledAddress()
                    scope.launch { loadAfterSkippedStart() }
                }
        }
    }

    private suspend fun loadAfterSkippedStart() {
        if (!isInitialLoadSkipped.compareAndSet(expect = true, update = false)) return
        Timber.d("Back online after a start without the server, loading everything now")
        try {
            reloadHomeData()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to load after a start without the server")
            giveUpInitialDataLoad()
        }
    }

    private suspend fun refreshAfterAddressChange() {
        if (_libraries.value.isEmpty()) {
            reloadHomeData()
            return
        }
        val cacheKey = currentCacheKey() ?: return
        if (_heroCarouselItems.value.isEmpty()) reloadHeroCarousel()
        startBackgroundRefresh(cacheKey)
    }

    private fun startBackgroundRefresh(cacheKey: String) {
        backgroundRefreshJob?.cancel()
        isBackgroundRefreshComplete = false
        backgroundRefreshJob = scope.launch {
            val isComplete = performBackgroundNetworkRefresh(cacheKey)
            ensureActive()
            isBackgroundRefreshComplete = isComplete
            _homeEssentialsReady.value = true
            launchNavCountsRefresh()
        }
    }

    private suspend fun joinBackgroundRefresh(): Boolean {
        while (true) {
            val job = backgroundRefreshJob?.takeIf { it.isActive } ?: return false
            job.join()
            if (job === backgroundRefreshJob) return isBackgroundRefreshComplete
        }
    }

    suspend fun reloadAfterReconnect() {
        if (joinBackgroundRefresh()) return
        reloadHomeData()
    }

    private fun <T> Result<T>.orLogged(message: String): T? = getOrElse { e ->
        if (e !is NoActiveSessionException) Timber.e(e, message)
        null
    }

    private fun List<CachedBookShelf?>.loadedShelves(hasCurrent: Boolean): List<CachedBookShelf>? =
        if (hasCurrent && any { it == null }) null
        else filterNotNull().filter { it.items.isNotEmpty() }

    private fun CoroutineScope.persistHomeCache(
        cacheKey: String,
        movies: List<AfinityMovie>,
        shows: List<AfinityShow>,
    ) {
        launch {
            homeCacheRepository.putLatestMovies("latest_movies_$cacheKey", movies)
            homeCacheRepository.putLatestShows("latest_shows_$cacheKey", shows)
        }
    }

    private suspend fun loadBookShelves(
        libraries: List<AfinityCollection>,
    ): Pair<List<CachedBookShelf>?, List<CachedBookShelf>?> {
        val bookLibraries = libraries.filter { it.type == CollectionType.Books }
        suspend fun shelves(
            limit: Int,
            fields: List<ItemFields>,
            kind: BaseItemKind,
        ): List<CachedBookShelf?> = coroutineScope {
            bookLibraries
                .map { library ->
                    async {
                        mediaRepository
                            .getLatestDtosResult(
                                parentId = library.id,
                                limit = limit,
                                fields = fields,
                                groupItems = false,
                                includeItemTypes = listOf(kind),
                            )
                            .orLogged("Failed to get latest books")
                            ?.let { CachedBookShelf(library.id.toString(), library.name, it) }
                    }
                }
                .awaitAll()
        }
        return coroutineScope {
            val books = async {
                shelves(LATEST_BOOKS_LIMIT, FieldSets.BOOK_SHELF, BaseItemKind.BOOK)
                    .loadedShelves(hasCurrent = _latestBookSections.value.isNotEmpty())
            }
            val audiobooks = async {
                shelves(
                        LATEST_AUDIOBOOK_PARTS_LIMIT,
                        FieldSets.AUDIOBOOK_GRID,
                        BaseItemKind.AUDIO_BOOK,
                    )
                    .loadedShelves(hasCurrent = _latestAudiobookSections.value.isNotEmpty())
            }
            books.await() to audiobooks.await()
        }
    }

    private fun CachedBookShelf.library(
        fallbackType: CollectionType = CollectionType.Books,
    ): AfinityCollection {
        val id = UUID.fromString(libraryId)
        return _libraries.value.firstOrNull { it.id == id }
            ?: AfinityCollection(
                id = id,
                name = libraryName,
                type = fallbackType,
                images = AfinityImages(),
                providerIds = null,
                externalUrls = null,
            )
    }

    private fun applyBookShelves(
        books: List<CachedBookShelf>?,
        audiobooks: List<CachedBookShelf>?,
        cached: Boolean = false,
    ) {
        val baseUrl = mediaRepository.getBaseUrl()
        if (books != null) {
            val sections = books.mapNotNull { shelf ->
                shelf.items
                    .filter { it.type == BaseItemKind.BOOK }
                    .map { it.toAfinityBook(baseUrl) }
                    .takeIf { it.isNotEmpty() }
                    ?.let { shelf.library() to it }
            }
            if (cached) itemStore.putCached(sections.flatMap { it.second })
            _latestBookSections.value = sections
        }
        if (audiobooks != null) {
            val sections = audiobooks.mapNotNull { shelf ->
                shelf.items
                    .filter { it.type == BaseItemKind.AUDIO_BOOK }
                    .map { it.toAfinityAudiobook(baseUrl) }
                    .groupedIntoBooks()
                    .sortedByRecency()
                    .take(LATEST_BOOKS_LIMIT)
                    .takeIf { it.isNotEmpty() }
                    ?.let { shelf.library() to it }
            }
            if (cached) itemStore.putCached(sections.flatMap { it.second })
            _latestAudiobookSections.value = sections
        }
    }

    private suspend fun refreshBookShelves(libraries: List<AfinityCollection>, cacheKey: String?) {
        try {
            val (books, audiobooks) = loadBookShelves(libraries)
            applyBookShelves(books, audiobooks)
            if (cacheKey == null) return
            val serializer = ListSerializer(CachedBookShelf.serializer())
            if (!books.isNullOrEmpty()) {
                homeCacheRepository.putRaw(
                    "latest_books_$cacheKey",
                    bookShelfJson.encodeToString(serializer, books),
                )
            }
            if (!audiobooks.isNullOrEmpty()) {
                homeCacheRepository.putRaw(
                    "latest_audiobooks_$cacheKey",
                    bookShelfJson.encodeToString(serializer, audiobooks),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to refresh latest book rows")
        }
    }

    private fun decodeCachedShelf(raw: String?): List<CachedBookShelf>? = raw?.let {
        try {
            bookShelfJson.decodeFromString(ListSerializer(CachedBookShelf.serializer()), it)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Unreadable cached shelf row")
            null
        }
    }

    private suspend fun restoreBookShelves(cacheKey: String) {
        val (books, audiobooks) =
            coroutineScope {
                val booksDeferred = async {
                    decodeCachedShelf(homeCacheRepository.getRaw("latest_books_$cacheKey"))
                }
                val audiobooksDeferred = async {
                    decodeCachedShelf(homeCacheRepository.getRaw("latest_audiobooks_$cacheKey"))
                }
                booksDeferred.await() to audiobooksDeferred.await()
            }
        applyBookShelves(books, audiobooks, cached = true)
    }

    private suspend fun loadPodcastShelves(
        libraries: List<AfinityCollection>,
    ): List<CachedBookShelf>? {
        val podcastLibs = libraries.podcastLibraries()
        if (podcastLibs.isEmpty()) return emptyList()
        return coroutineScope {
            podcastLibs
                .map { library ->
                    async {
                        val items =
                            mediaRepository
                                .getItemsResult(
                                    parentId = library.id,
                                    sortBy = SortBy.DATE_ADDED,
                                    sortDescending = true,
                                    limit = LATEST_PODCASTS_LIMIT,
                                    includeItemTypes = listOf("AUDIO"),
                                    fields = PODCAST_EPISODE_FIELDS,
                                    recursive = true,
                                    criteria = ItemFilterCriteria(isPlayed = false),
                                    enableImages = true,
                                    enableImageTypes = listOf("PRIMARY"),
                                    enableUserData = true,
                                )
                                .getOrNull()
                                ?.items
                                .orEmpty()
                        CachedBookShelf(
                            libraryId = library.id.toString(),
                            libraryName = library.name,
                            items = items,
                        )
                    }
                }
                .awaitAll()
                .filter { it.items.isNotEmpty() }
        }
    }

    private fun applyPodcastShelves(
        podcasts: List<CachedBookShelf>?,
        cached: Boolean = false,
    ) {
        if (podcasts == null) return
        val baseUrl = mediaRepository.getBaseUrl()
        val sections = podcasts.mapNotNull { shelf ->
            shelf.items
                .filter { it.type == BaseItemKind.AUDIO }
                .map { it.toAfinityTrack(baseUrl) }
                .filter { !it.played }
                .sortedByRecency()
                .take(LATEST_PODCASTS_LIMIT)
                .takeIf { it.isNotEmpty() }
                ?.let { shelf.library(CollectionType.Music) to it }
        }
        val tracks = sections.flatMap { it.second }
        if (cached) itemStore.putCached(tracks) else syncStorePodcastTracks(itemStore, tracks)
        _latestPodcastSections.value = sections
    }

    private suspend fun refreshPodcastShelves(
        libraries: List<AfinityCollection>,
        cacheKey: String?,
    ) {
        try {
            val podcasts = loadPodcastShelves(libraries)
            applyPodcastShelves(podcasts)
            if (podcasts != null) {
                syncLocalPodcastTracksMetadata(
                    _latestPodcastSections.value.flatMap { it.second },
                    sessionManager,
                    databaseRepository,
                )
            }
            if (cacheKey == null || podcasts == null) return
            val serializer = ListSerializer(CachedBookShelf.serializer())
            homeCacheRepository.putRaw(
                "latest_podcasts_$cacheKey",
                bookShelfJson.encodeToString(serializer, podcasts),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to refresh latest podcast rows")
        }
    }

    private suspend fun restorePodcastShelves(cacheKey: String) {
        val podcasts = decodeCachedShelf(homeCacheRepository.getRaw("latest_podcasts_$cacheKey"))
        applyPodcastShelves(podcasts, cached = true)
    }

    private suspend fun loadShelfDtos(
        libraries: List<AfinityCollection>,
        type: CollectionType,
        fields: List<ItemFields>,
        includeItemTypes: List<BaseItemKind>,
        hasCurrent: Boolean,
    ): List<CachedBookShelf>? = coroutineScope {
        libraries
            .filter { it.type == type }
            .map { library ->
                async {
                    mediaRepository
                        .getLatestDtosResult(
                            parentId = library.id,
                            limit = LATEST_VIDEOS_LIMIT,
                            fields = fields,
                            groupItems = false,
                            includeItemTypes = includeItemTypes,
                        )
                        .orLogged("Failed to get latest videos")
                        ?.let { CachedBookShelf(library.id.toString(), library.name, it) }
                }
            }
            .awaitAll()
            .loadedShelves(hasCurrent = hasCurrent)
    }

    private suspend fun loadHomeVideoShelves(
        libraries: List<AfinityCollection>,
    ): List<CachedBookShelf>? =
        loadShelfDtos(
                libraries = libraries,
                type = CollectionType.HomeVideos,
                fields = FieldSets.PHOTO_GRID,
                includeItemTypes = listOf(BaseItemKind.VIDEO),
                hasCurrent = _latestHomeVideoSections.value.isNotEmpty(),
            )
            ?.mapNotNull { shelf ->
                shelf.items
                    .filter { it.type == BaseItemKind.VIDEO && it.userData?.played != true }
                    .takeIf { it.isNotEmpty() }
                    ?.let { shelf.copy(items = it) }
            }

    private suspend fun loadMusicVideoShelves(
        libraries: List<AfinityCollection>,
    ): List<CachedBookShelf>? =
        loadShelfDtos(
            libraries = libraries,
            type = CollectionType.MusicVideos,
            fields = FieldSets.MUSIC_VIDEO_GRID,
            includeItemTypes = listOf(BaseItemKind.MUSIC_VIDEO),
            hasCurrent = _latestMusicVideoSections.value.isNotEmpty(),
        )

    private fun applyHomeVideoShelves(
        home: List<CachedBookShelf>?,
        cached: Boolean = false,
    ) {
        if (home == null) return
        val baseUrl = mediaRepository.getBaseUrl()
        val sections = home.mapNotNull { shelf ->
            shelf.items
                .filter { it.type == BaseItemKind.VIDEO }
                .map { it.toAfinityVideo(baseUrl) }
                .filter { !it.played }
                .takeIf { it.isNotEmpty() }
                ?.let { shelf.library(CollectionType.HomeVideos) to it }
        }
        if (cached) itemStore.putCached(sections.flatMap { it.second })
        _latestHomeVideoSections.value = sections
    }

    private fun applyMusicVideoShelves(
        music: List<CachedBookShelf>?,
        cached: Boolean = false,
    ) {
        if (music == null) return
        val baseUrl = mediaRepository.getBaseUrl()
        val sections = music.mapNotNull { shelf ->
            shelf.items
                .filter { it.type == BaseItemKind.MUSIC_VIDEO }
                .map { it.toAfinityMusicVideo(baseUrl) }
                .takeIf { it.isNotEmpty() }
                ?.let { shelf.library(CollectionType.MusicVideos) to it }
        }
        if (cached) itemStore.putCached(sections.flatMap { it.second })
        _latestMusicVideoSections.value = sections
    }

    private suspend fun refreshHomeVideoShelves(
        libraries: List<AfinityCollection>,
        cacheKey: String?,
    ) {
        try {
            val home = loadHomeVideoShelves(libraries)
            applyHomeVideoShelves(home)
            if (cacheKey == null || home == null) return
            val serializer = ListSerializer(CachedBookShelf.serializer())
            homeCacheRepository.putRaw(
                "latest_home_videos_$cacheKey",
                bookShelfJson.encodeToString(serializer, home),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to refresh latest home video rows")
        }
    }

    private suspend fun refreshMusicVideoShelves(
        libraries: List<AfinityCollection>,
        cacheKey: String?,
    ) {
        try {
            val music = loadMusicVideoShelves(libraries)
            applyMusicVideoShelves(music)
            if (cacheKey == null || music.isNullOrEmpty()) return
            val serializer = ListSerializer(CachedBookShelf.serializer())
            homeCacheRepository.putRaw(
                "latest_music_videos_$cacheKey",
                bookShelfJson.encodeToString(serializer, music),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to refresh latest music video rows")
        }
    }

    private suspend fun refreshVideoShelves(libraries: List<AfinityCollection>, cacheKey: String?) {
        coroutineScope {
            launch { refreshHomeVideoShelves(libraries, cacheKey) }
            launch { refreshMusicVideoShelves(libraries, cacheKey) }
        }
    }

    private suspend fun restoreVideoShelves(cacheKey: String) {
        val (home, music) =
            coroutineScope {
                val homeDeferred = async {
                    decodeCachedShelf(homeCacheRepository.getRaw("latest_home_videos_$cacheKey"))
                }
                val musicDeferred = async {
                    decodeCachedShelf(homeCacheRepository.getRaw("latest_music_videos_$cacheKey"))
                }
                homeDeferred.await() to musicDeferred.await()
            }
        applyHomeVideoShelves(home, cached = true)
        applyMusicVideoShelves(music, cached = true)
    }

    private suspend fun refreshContinueBookRows() {
        coroutineScope {
            launch {
                refreshPlaybackRow(PlaybackRow.CONTINUE_READING) {
                    mediaRepository.invalidateContinueReadingCache()
                }
            }
            launch {
                refreshPlaybackRow(PlaybackRow.CONTINUE_LISTENING) {
                    mediaRepository.invalidateContinueListeningCache()
                }
            }
        }
    }

    private suspend fun refreshPlaybackRow(row: PlaybackRow, refresh: suspend () -> Unit) {
        refresh()
        _loadedPlaybackRows.update { it + row }
    }

    private fun currentCacheKey(): String? =
        sessionManager.currentSession.value?.let { "${it.serverId}_${it.userId}" }

    private fun homeShowIds(): List<UUID> =
        collectHomeShowIds(
            latestTvSeries = _latestTvSeries.value,
            separateTvSections = _separateTvLibrarySections.value,
            separateMixedSections = _separateMixedLibrarySections.value,
        )

    fun skipInitialDataLoad() {
        Timber.d("Skipping initial data load for offline mode")
        finishWithoutLoading()
        isInitialLoadSkipped.value = true
    }

    fun giveUpInitialDataLoad() {
        _heroLoaded.value = true
        finishWithoutLoading()
        isInitialLoadSkipped.value = !sessionManager.isServerReachable.value
    }

    private fun finishWithoutLoading() {
        _loadingProgress.value = 1f
        _loadingPhase.value = context.getString(R.string.loading_phase_offline)
        _loadedPlaybackRows.value = PLAYBACK_ROWS
        markInitialDataLoaded(currentCacheKey())
        _homeEssentialsReady.value = true
    }

    private fun markInitialDataLoaded(accountKey: String?) {
        _isInitialDataLoaded.value = true
        _loadedAccountKey.value = accountKey
    }

    suspend fun loadInitialData() {
        if (_isInitialDataLoaded.value) {
            Timber.d("Initial data already loaded, skipping...")
            _loadedAccountKey.value = currentCacheKey()
            return
        }

        val job = initialLoadMutex.withLock {
            initialLoadJob?.takeIf { it.isActive }
                ?: scope.async { performInitialDataLoad() }.also { initialLoadJob = it }
        }
        job.await()
    }

    fun retryInitialLoad() {
        scope.launch {
            Timber.d("Retrying initial data load")
            _initialLoadFailed.value = false
            _isInitialDataLoaded.value = false
            _homeEssentialsReady.value = false
            try {
                loadInitialData()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Retry of initial data load failed")
            }
        }
    }

    private suspend fun performInitialDataLoad() =
        perfTraceAsync("AppData.initialLoad") {
            if (_isInitialDataLoaded.value) return@perfTraceAsync
            isInitialLoadSkipped.value = false
            _initialLoadFailed.value = false

            val session = sessionManager.currentSession.value
            val cacheKey = "${session?.serverId}_${session?.userId}"
            val hasSession = session != null && session.serverId.isNotBlank()

            if (hasSession) {
                val cachedMovies = coroutineScope {
                    launch { seedNavCounts(session.serverId, session.userId.toString()) }
                    launch { mediaRepository.seedHasLiveTvLibrary() }
                    homeCacheRepository.getLatestMovies("latest_movies_$cacheKey")
                }
                if (cachedMovies != null) {
                    Timber.d("Cache hit — rendering immediately, refreshing in the background")
                    _latestMovies.value = cachedMovies
                    val cachedHero = coroutineScope {
                        val showsDeferred = async {
                            homeCacheRepository.getLatestShows("latest_shows_$cacheKey")
                                ?: emptyList()
                        }
                        val libsDeferred = async { mediaRepository.restoreCachedLibraries() }
                        val heroDeferred = async {
                            homeCacheRepository.getItems(heroCacheKey(cacheKey))
                        }
                        launch { restoreBookShelves(cacheKey) }
                        launch { restorePodcastShelves(cacheKey) }
                        launch { restoreVideoShelves(cacheKey) }
                        launch { showSeasonCoverController.restore(cacheKey) }
                        _latestTvSeries.value = showsDeferred.await()
                        libsDeferred.await()?.let { _libraries.value = it }
                        heroDeferred.await()
                    }
                    if (!cachedHero.isNullOrEmpty()) {
                        _heroCarouselItems.value = cachedHero
                        _heroLoaded.value = true
                    }

                    startLiveDataCollectors()
                    updateProgress(1f, context.getString(R.string.loading_phase_ready))
                    markInitialDataLoaded(cacheKey)

                    startBackgroundRefresh(cacheKey)

                    scope.launch {
                        try {
                            val fresh = loadHeroCarousel()
                            when {
                                cachedHero.isNullOrEmpty() -> _heroCarouselItems.value = fresh
                                _heroCarouselItems.value !== cachedHero -> Unit
                                else -> {
                                    val refreshed = refreshedHero(cachedHero)
                                    if (_heroCarouselItems.value === cachedHero) {
                                        _heroCarouselItems.value = refreshed
                                    }
                                }
                            }
                            homeCacheRepository.putItems(heroCacheKey(cacheKey), fresh)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.e(e, "Carousel fetch failed on cache-hit path")
                        } finally {
                            _heroLoaded.value = true
                        }
                    }
                    return@perfTraceAsync
                }
            }

            try {
                coroutineScope {
                    updateProgress(0.1f, context.getString(R.string.loading_phase_connecting))

                    val continueWatchingDeferred = async {
                        refreshPlaybackRow(PlaybackRow.CONTINUE_WATCHING) {
                            mediaRepository.invalidateContinueWatchingCache()
                        }
                    }
                    val nextUpDeferred = async {
                        refreshPlaybackRow(PlaybackRow.NEXT_UP) {
                            mediaRepository.invalidateNextUpCache()
                        }
                    }
                    val continueBookRowsDeferred = async { refreshContinueBookRows() }
                    val heroCarouselDeferred = async { loadHeroCarousel() }
                    val librariesDeferred = async { loadLibraries(reportFailure = true) }

                    updateProgress(0.3f, context.getString(R.string.loading_phase_fetching))

                    continueWatchingDeferred.await()
                    nextUpDeferred.await()
                    continueBookRowsDeferred.await()

                    startLiveDataCollectors()
                    updateProgress(1f, context.getString(R.string.loading_phase_ready))
                    markInitialDataLoaded(cacheKey)

                    launch {
                        try {
                            val hero = heroCarouselDeferred.await()
                            _heroCarouselItems.value = hero
                            if (hasSession) {
                                homeCacheRepository.putItems(heroCacheKey(cacheKey), hero)
                            }
                        } finally {
                            _heroLoaded.value = true
                        }
                    }

                    val libraries = librariesDeferred.await()
                    _libraries.value = libraries

                    val latest = loadHomeSpecificData(libraries)
                    _latestMovies.value = latest.movies
                    _latestTvSeries.value = latest.shows
                    _homeEssentialsReady.value = true

                    if (hasSession && latest.isWorthCaching) {
                        persistHomeCache(cacheKey, latest.movies, latest.shows)
                    }
                    launch { refreshBookShelves(libraries, cacheKey.takeIf { hasSession }) }
                    launch { refreshPodcastShelves(libraries, cacheKey.takeIf { hasSession }) }
                    launch { refreshVideoShelves(libraries, cacheKey.takeIf { hasSession }) }
                    launch {
                        showSeasonCoverController.refresh(
                            homeShowIds(),
                            cacheKey.takeIf { hasSession },
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to load initial app data")
                throw e
            } finally {
                _homeEssentialsReady.value = true
            }
            launchNavCountsRefresh()
        }

    private suspend fun performBackgroundNetworkRefresh(
        cacheKey: String,
        reportProgress: Boolean = false,
    ): Boolean {
        fun tick(progress: Float, phase: String) {
            if (reportProgress) updateProgress(progress, phase)
        }
        return try {
            Timber.d("Background network refresh starting")
            val isComplete = coroutineScope {
                val continueWatchingDeferred = async {
                    refreshPlaybackRow(PlaybackRow.CONTINUE_WATCHING) {
                        mediaRepository.invalidateContinueWatchingCache()
                    }
                }
                val nextUpDeferred = async {
                    refreshPlaybackRow(PlaybackRow.NEXT_UP) {
                        mediaRepository.invalidateNextUpCache()
                    }
                }
                val earlyTargets =
                    try {
                        _libraries.value.takeIf { it.isNotEmpty() }?.let { latestTargets(it) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                val earlyLatestDeferred = earlyTargets?.let { targets ->
                    async { prefetchLatestOrNull(targets) }
                }
                val librariesDeferred = async { mediaRepository.getLibrariesResult() }
                val continueBookRowsDeferred = async { refreshContinueBookRows() }

                val librariesResult = librariesDeferred.await()
                val libraries = librariesResult.getOrElse { e ->
                    if (e is CancellationException) throw e
                    if (e !is NoActiveSessionException) {
                        Timber.e(e, "Failed to refresh libraries — keeping the cached list")
                    }
                    _libraries.value
                }
                _libraries.value = libraries
                tick(0.65f, context.getString(R.string.loading_phase_processing))

                val latest = loadHomeSpecificData(libraries, earlyTargets, earlyLatestDeferred)
                _latestMovies.value = latest.movies
                _latestTvSeries.value = latest.shows
                _homeEssentialsReady.value = true
                tick(0.85f, context.getString(R.string.loading_phase_finalizing))

                val bookShelvesDeferred = async { refreshBookShelves(libraries, cacheKey) }
                val podcastShelvesDeferred = async { refreshPodcastShelves(libraries, cacheKey) }
                val videoShelvesDeferred = async { refreshVideoShelves(libraries, cacheKey) }
                val seasonCoversDeferred = async {
                    showSeasonCoverController.refresh(homeShowIds(), cacheKey)
                }

                continueWatchingDeferred.await()
                nextUpDeferred.await()
                continueBookRowsDeferred.await()
                bookShelvesDeferred.await()
                podcastShelvesDeferred.await()
                videoShelvesDeferred.await()
                seasonCoversDeferred.await()
                if (latest.isWorthCaching) {
                    persistHomeCache(cacheKey, latest.movies, latest.shows)
                }
                librariesResult.isSuccess && latest.isComplete
            }
            Timber.d("Background network refresh finished (complete=$isComplete)")
            isComplete
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Background network refresh failed")
            false
        }
    }

    private fun startLiveDataCollectors() {
        liveDataJob?.cancel()

        liveDataJob = scope.launch {
            launch {
                mediaRefreshBus.events
                    .filter { it == RefreshTrigger.USER_DATA_CHANGED }
                    .collect { _lastUserDataChangedAt.value = System.currentTimeMillis() }
            }

            launch {
                liveTvRepository.channelFavoriteChanges.collect { change ->
                    updateFavoriteStatus(change.channel, change.favorite)
                }
            }

            launch {
                mediaRefreshBus.events
                    .filter { it == RefreshTrigger.USER_DATA_CHANGED }
                    .debounce(1500.milliseconds)
                    .collect {
                        Timber.d("Bus: user data changed — refreshing playback sections")
                        refreshPlaybackSections()
                    }
            }

            launch {
                mediaRefreshBus.events
                    .filter { it == RefreshTrigger.LIBRARY_CHANGED }
                    .debounce(1500.milliseconds)
                    .collect {
                        if (!_isInitialDataLoaded.value) return@collect
                        Timber.d("Bus: library changed — refreshing library sections")
                        itemStore.markAllStale()
                        refreshLibrarySections()
                    }
            }

            launch {
                mediaChangeManager.libraryMetadataChanges.debounce(1500.milliseconds).collect {
                    refreshLibrarySectionsIfTotalChanged()
                }
            }

            launch {
                mediaRefreshBus.events
                    .filter { it == RefreshTrigger.CONTENT_RESYNC }
                    .debounce(1500.milliseconds)
                    .collect {
                        if (!_isInitialDataLoaded.value) return@collect
                        Timber.d("Bus: content resync — refreshing library sections")
                        itemStore.markAllStale()
                        if (_libraries.value.isEmpty() && _initialLoadFailed.value) {
                            scope.launch {
                                try {
                                    reloadHomeData()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Timber.e(e, "Full reload after content resync failed")
                                    giveUpInitialDataLoad()
                                }
                            }
                        } else {
                            refreshLibrarySections()
                        }
                        _lastResyncAt.value = System.currentTimeMillis()
                    }
            }

            launch {
                mediaChangeManager.batches.collect { batch ->
                    if (!batch.changes.any { it.mayReenterLatest() }) return@collect
                    val now = System.currentTimeMillis()
                    if (now - lastReinsertRefreshAt < REINSERT_REFRESH_COOLDOWN_MS) return@collect
                    lastReinsertRefreshAt = now
                    Timber.d("Item marked unplayed — refreshing library sections for re-insert")
                    refreshLibrarySections()
                }
            }

            launch {
                mediaChangeManager.batches.collect { batch ->
                    val candidateIds =
                        (homeShowIds() + showSeasonCoverController.covers.value.keys).distinct()
                    val affected = affectedHomeShowIds(batch, candidateIds)
                    if (affected.isNotEmpty()) {
                        launch {
                            showSeasonCoverController.refreshShows(affected, currentCacheKey())
                        }
                    }
                }
            }

            launch mediaChanges@{
                mediaChangeManager.mediaChanges.collect { event ->
                    val userData = event.userData
                    val previous = heldItemById(event.itemId)
                    val changedItem =
                        userData?.let { data -> previous?.withUserData(data) } ?: event.updatedItem

                    changedItem?.let { updateItemInCaches(it) }
                    event.parentItem?.let { updateItemInCaches(it) }
                    event.seasonItem?.let { updateItemInCaches(it) }

                    if (userData == null) {
                        event.updatedItem?.let { item ->
                            mediaRepository.patchItemImages(item)
                            _heroCarouselItems.update { it.withPatchedImages(item) }
                        }
                        return@collect
                    }
                    val favoriteMayHaveChanged =
                        event.patch?.let { it.favorite != null }
                            ?: (userData.isFavorite || previous?.favorite == true)

                    if (!_favoritesLoaded.value && favoriteMayHaveChanged) {
                        scheduleFavoritesRecount()
                    }

                    val item = changedItem ?: return@collect
                    if (item.id != userData.itemId) return@collect

                    if (_favoritesLoaded.value) {
                        updateFavoriteStatus(item, userData.isFavorite)
                    }
                }
            }
        }
    }

    suspend fun reloadHomeData() {
        if (_isInitialDataLoaded.value && _libraries.value.isEmpty()) {
            Timber.d("Libraries empty (offline start detected), forcing full initial load...")
            val job = initialLoadMutex.withLock {
                initialLoadJob?.takeIf { it.isActive }
                    ?: run {
                        _isInitialDataLoaded.value = false
                        _homeEssentialsReady.value = false
                        scope.async { performInitialDataLoad() }.also { initialLoadJob = it }
                    }
            }
            job.await()
            return
        }

        if (!_isInitialDataLoaded.value) return

        try {
            val libraries = _libraries.value
            if (libraries.isNotEmpty()) {
                Timber.d("Reloading home data...")
                val cacheKeyAtStart = currentCacheKey()
                val latest = loadHomeSpecificData(libraries)
                if (currentCacheKey() != cacheKeyAtStart) {
                    Timber.d("Session changed during home reload, discarding result")
                    return
                }
                _latestMovies.value = latest.movies
                _latestTvSeries.value = latest.shows
                showSeasonCoverController.refresh(homeShowIds(), currentCacheKey())
                Timber.d("Home data reloaded (complete=${latest.isComplete})")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to reload home data")
        }
    }

    private suspend fun getLatestShowsForLibrary(libraryId: UUID, limit: Int): List<AfinityShow>? =
        mediaRepository
            .getLatestMediaResult(
                parentId = libraryId,
                limit = limit,
                groupItems = true,
            )
            .orLogged("Failed to get latest shows")
            ?.let { resolveLatestShows(it) }

    private suspend fun resolveLatestShows(raw: List<AfinityItem>): List<AfinityShow>? {
        val rankedSeriesIds = mutableListOf<UUID>()
        val seenIds = mutableSetOf<UUID>()
        val directShows = mutableMapOf<UUID, AfinityShow>()

        for (item in raw) {
            val seriesId =
                when (item) {
                    is AfinityShow -> item.id
                    is AfinityEpisode -> item.seriesId
                    is AfinitySeason -> item.seriesId
                    else -> null
                } ?: continue
            if (item is AfinityShow) directShows[seriesId] = item
            if (seenIds.add(seriesId)) rankedSeriesIds.add(seriesId)
        }

        val missingSeriesIds = rankedSeriesIds.filterNot { it in directShows }
        val fetchedShows =
            if (missingSeriesIds.isNotEmpty()) {
                val baseUrl = mediaRepository.getBaseUrl()
                val dtos =
                    mediaRepository
                        .getItemsByIdsResult(
                            ids = missingSeriesIds,
                            fields = FieldSets.MEDIA_ITEM_CARDS,
                            enableUserData = true,
                        )
                        .orLogged("Failed to get the shows of latest episodes") ?: return null
                dtos
                    .mapNotNull { it.toAfinityItem(baseUrl) }
                    .filterIsInstance<AfinityShow>()
                    .associateBy { it.id }
            } else emptyMap()

        return rankedSeriesIds.mapNotNull { directShows[it] ?: fetchedShows[it] }
    }

    private suspend fun loadLatestMixed(libraryId: UUID): List<AfinityItem>? {
        val items =
            mediaRepository.getLatestMediaResult(
                parentId = libraryId,
                limit = 30,
                groupItems = true,
                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
            )
        return items
            .orLogged("Failed to get latest items")
            ?.filter { it is AfinityMovie || it is AfinityShow }
            ?.distinctBy { it.id }
    }

    private fun <T> mergeByRank(lists: List<List<T>>): List<T> {
        if (lists.size <= 1) return lists.firstOrNull().orEmpty()
        val merged = mutableListOf<T>()
        val deepest = lists.maxOf { it.size }
        for (rank in 0 until deepest) {
            for (list in lists) {
                list.getOrNull(rank)?.let { merged.add(it) }
            }
        }
        return merged
    }

    private fun heroCacheKey(cacheKey: String) = "hero_carousel_$cacheKey"

    private suspend fun refreshedHero(cached: List<AfinityItem>): List<AfinityItem> {
        val byId =
            mediaRepository
                .getItemsByIds(cached.map { it.id }, FieldSets.HERO_CAROUSEL)
                .associateBy { it.id }
        if (byId.isEmpty()) return cached
        return cached.map { byId[it.id] ?: it }
    }

    fun reloadHeroCarousel() {
        val session = sessionManager.currentSession.value
        scope.launch {
            try {
                val hero = loadHeroCarousel()
                _heroCarouselItems.value = hero
                if (session != null) {
                    homeCacheRepository.putItems(
                        heroCacheKey("${session.serverId}_${session.userId}"),
                        hero,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Hero carousel reload failed")
            }
        }
    }

    private suspend fun loadHeroCarousel(): List<AfinityItem> {
        return try {
            val baseUrl = mediaRepository.getBaseUrl()
            mediaRepository
                .getItems(
                    includeItemTypes = listOf("MOVIE", "SERIES"),
                    sortBy = SortBy.RANDOM,
                    limit = DEFAULT_HERO_SLIDE_COUNT,
                    fields = FieldSets.HERO_CAROUSEL,
                    imageTypes = listOf("Logo", "Backdrop"),
                    criteria = ItemFilterCriteria(isPlayed = false, hasOverview = true),
                )
                .items
                .mapNotNull { it.toAfinityItem(baseUrl) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to load hero carousel items")
            emptyList()
        }
    }

    private suspend fun loadLibraries(reportFailure: Boolean = false): List<AfinityCollection> {
        return mediaRepository.getLibrariesResult().getOrElse { e ->
            Timber.e(e, "Failed to load libraries")
            if (reportFailure) {
                _initialLoadFailed.value = true
            }
            emptyList()
        }
    }

    private data class LatestTargets(
        val movieLibraries: List<AfinityCollection>,
        val tvLibraries: List<AfinityCollection>,
        val mixedLibraries: List<AfinityCollection>,
    ) {
        private val keys: Set<Pair<UUID, CollectionType>> =
            (movieLibraries + tvLibraries + mixedLibraries).map { it.id to it.type }.toSet()

        fun covers(other: LatestTargets): Boolean = keys.containsAll(other.keys)
    }

    private data class LatestFetch(
        val movies: List<Pair<AfinityCollection, List<AfinityMovie>?>>,
        val shows: List<Pair<AfinityCollection, List<AfinityShow>?>>,
        val mixed: List<Pair<AfinityCollection, List<AfinityItem>?>>,
    ) {
        val isComplete: Boolean
            get() = (movies + shows + mixed).none { (_, items) -> items == null }
    }

    private data class LatestRows(
        val movies: List<AfinityMovie>,
        val shows: List<AfinityShow>,
        val isComplete: Boolean,
    ) {
        val isWorthCaching: Boolean
            get() = isComplete || movies.isNotEmpty() || shows.isNotEmpty()
    }

    private suspend fun loadHomeSpecificData(
        libraries: List<AfinityCollection>,
        prefetchedTargets: LatestTargets? = null,
        prefetched: Deferred<LatestFetch?>? = null,
    ): LatestRows {
        latestRowsItemTotal = null
        return try {
            val targets = latestTargets(libraries)
            val reused =
                if (
                    prefetchedTargets != null &&
                        prefetched != null &&
                        prefetchedTargets.covers(targets)
                ) {
                    prefetched.await()
                } else {
                    prefetched?.cancel()
                    null
                }
            applyLatest(reused ?: fetchLatest(targets), targets)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to load home specific data")
            LatestRows(_latestMovies.value, _latestTvSeries.value, isComplete = false)
        }
    }

    private suspend fun prefetchLatestOrNull(targets: LatestTargets): LatestFetch? =
        try {
            fetchLatest(targets)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Early latest fetch failed")
            null
        }

    private fun latestTargets(libraries: List<AfinityCollection>): LatestTargets {
        val latestExcludes =
            sessionManager.currentSession.value
                ?.userConfiguration
                ?.latestItemsExcludes
                .orEmpty()
                .toSet()
        val latestLibraries = libraries.filterNot { it.id in latestExcludes }

        return LatestTargets(
            movieLibraries = latestLibraries.filter { it.type == CollectionType.Movies },
            tvLibraries = latestLibraries.filter { it.type == CollectionType.TvShows },
            mixedLibraries = latestLibraries.filter { it.type == CollectionType.Mixed },
        )
    }

    private suspend fun fetchLatest(targets: LatestTargets): LatestFetch {
        return coroutineScope {
            val mixedDeferred = async {
                targets.mixedLibraries
                    .map { library ->
                        async {
                            try {
                                library to loadLatestMixed(library.id)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                library to null
                            }
                        }
                    }
                    .awaitAll()
            }
            val moviesDeferred = async {
                targets.movieLibraries
                    .map { library ->
                        async {
                            try {
                                val items =
                                    mediaRepository
                                        .getLatestMediaResult(
                                            parentId = library.id,
                                            limit = 30,
                                        )
                                        .orLogged("Failed to get latest movies")
                                        ?.filterIsInstance<AfinityMovie>()
                                library to items
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                library to null
                            }
                        }
                    }
                    .awaitAll()
            }
            val showsDeferred = async {
                targets.tvLibraries
                    .map { library ->
                        async {
                            try {
                                val items = getLatestShowsForLibrary(library.id, limit = 30)
                                library to items
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                library to null
                            }
                        }
                    }
                    .awaitAll()
            }

            LatestFetch(
                movies = moviesDeferred.await(),
                shows = showsDeferred.await(),
                mixed = mixedDeferred.await(),
            )
        }
    }

    private fun <T> List<Pair<AfinityCollection, T>>.restrictTo(
        libraries: List<AfinityCollection>,
    ): List<Pair<AfinityCollection, T>> {
        val byId = associateBy { it.first.id }
        return libraries.mapNotNull { library -> byId[library.id]?.let { library to it.second } }
    }

    private fun <T> List<Pair<AfinityCollection, List<T>?>>.hasGap(
        current: List<Pair<AfinityCollection, List<T>>>,
    ): Boolean = any { (library, items) ->
        items == null && current.none { it.first.id == library.id }
    }

    private fun <T> List<Pair<AfinityCollection, List<T>?>>.orCurrent(
        current: List<Pair<AfinityCollection, List<T>>>,
    ): List<Pair<AfinityCollection, List<T>>> {
        val currentById = current.associate { it.first.id to it.second }
        return map { (library, items) -> library to (items ?: currentById[library.id].orEmpty()) }
    }

    private fun applyLatest(fetch: LatestFetch, targets: LatestTargets): LatestRows {
        val fetchedMovies = fetch.movies.restrictTo(targets.movieLibraries)
        val fetchedShows = fetch.shows.restrictTo(targets.tvLibraries)
        val fetchedMixed = fetch.mixed.restrictTo(targets.mixedLibraries)
        val hasMixedGap = fetchedMixed.hasGap(_separateMixedLibrarySections.value)
        val hasMovieGap = hasMixedGap || fetchedMovies.hasGap(_separateMovieLibrarySections.value)
        val hasShowGap = hasMixedGap || fetchedShows.hasGap(_separateTvLibrarySections.value)
        val movieResults = fetchedMovies.orCurrent(_separateMovieLibrarySections.value)
        val showResults = fetchedShows.orCurrent(_separateTvLibrarySections.value)
        val mixedResults = fetchedMixed.orCurrent(_separateMixedLibrarySections.value)
        val shownMovies = _latestMovies.value.takeIf { hasMovieGap && it.isNotEmpty() }
        val shownShows = _latestTvSeries.value.takeIf { hasShowGap && it.isNotEmpty() }

        _separateMixedLibrarySections.value =
            mixedResults
                .filter { it.second.isNotEmpty() }
                .map { (library, items) ->
                    library to mergeStoreUserData(items.take(LATEST_RETAINED))
                }

        _separateMovieLibrarySections.value =
            movieResults
                .filter { it.second.isNotEmpty() }
                .map { (library, movies) ->
                    library to mergeStoreUserData(movies.take(LATEST_RETAINED))
                }

        _separateTvLibrarySections.value =
            showResults
                .filter { it.second.isNotEmpty() }
                .map { (library, shows) ->
                    library to mergeStoreUserData(shows.take(LATEST_RETAINED))
                }

        val mixedItems = mixedResults.flatMap { it.second }
        val mixedShows = mixedItems.filterIsInstance<AfinityShow>()
        val allLatestMovies =
            movieResults.flatMap { it.second } + mixedItems.filterIsInstance<AfinityMovie>()

        val latestMovies =
            allLatestMovies.sortedByDescending { it.dateCreated }.take(LATEST_RETAINED)

        val latestTvSeries =
            mergeByRank(showResults.map { it.second } + listOf(mixedShows)).take(LATEST_RETAINED)

        return LatestRows(
            movies = shownMovies ?: mergeStoreUserData(latestMovies),
            shows = shownShows ?: mergeStoreUserData(latestTvSeries),
            isComplete = fetch.isComplete,
        )
    }

    private fun updateProgress(progress: Float, phase: String) {
        _loadingProgress.value = progress
        _loadingPhase.value = phase
    }

    suspend fun refreshPlaybackSections() {
        if (!_isInitialDataLoaded.value) return
        playbackSectionsMutex.withLock {
            val sinceLastRefresh = System.currentTimeMillis() - playbackSectionsRefreshedAt
            if (sinceLastRefresh < PLAYBACK_SECTIONS_COALESCE_MS) {
                Timber.d("Playback sections refreshed ${sinceLastRefresh}ms ago — coalescing")
                return
            }
            try {
                coroutineScope {
                    launch {
                        refreshPlaybackRow(PlaybackRow.CONTINUE_WATCHING) {
                            mediaRepository.invalidateContinueWatchingCache()
                        }
                    }
                    launch {
                        refreshPlaybackRow(PlaybackRow.NEXT_UP) {
                            mediaRepository.invalidateNextUpCache()
                        }
                    }
                    if (_libraries.value.any { it.type == CollectionType.Books }) {
                        launch {
                            refreshPlaybackRow(PlaybackRow.CONTINUE_READING) {
                                mediaRepository.invalidateContinueReadingCache()
                            }
                        }
                    }
                    if (
                        _libraries.value.any {
                            it.type == CollectionType.Books || it.isPodcastLibrary()
                        }
                    ) {
                        launch {
                            refreshPlaybackRow(PlaybackRow.CONTINUE_LISTENING) {
                                mediaRepository.invalidateContinueListeningCache()
                            }
                        }
                    }
                    if (_libraries.value.any { it.isPodcastLibrary() }) {
                        launch { refreshPodcastShelves(_libraries.value, currentCacheKey()) }
                    }
                    if (_libraries.value.any { it.type == CollectionType.HomeVideos }) {
                        launch { refreshHomeVideoShelves(_libraries.value, currentCacheKey()) }
                    }
                }
                Timber.d("Refreshed playback sections (continue watching + next up)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to refresh playback sections")
            }
            playbackSectionsRefreshedAt = System.currentTimeMillis()
        }
    }

    suspend fun reloadLibraries() {
        if (!_isInitialDataLoaded.value) return
        val libraries = loadLibraries()
        if (libraries.isNotEmpty()) _libraries.value = libraries
    }

    suspend fun refreshLibrarySections() {
        if (!_isInitialDataLoaded.value) return
        val libs = _libraries.value
        if (libs.isEmpty()) return
        try {
            coroutineScope {
                launch { refreshBookShelves(libs, currentCacheKey()) }
                launch { refreshPodcastShelves(libs, currentCacheKey()) }
                launch { refreshVideoShelves(libs, currentCacheKey()) }
                val latest = loadHomeSpecificData(libs)
                if (latest.movies.isNotEmpty()) _latestMovies.value = latest.movies
                if (latest.shows.isNotEmpty()) _latestTvSeries.value = latest.shows
                launch { showSeasonCoverController.refresh(homeShowIds(), currentCacheKey()) }
            }
            Timber.d("Refreshed library sections (latest movies, shows, books)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to refresh library sections")
        }
    }

    private suspend fun refreshLibrarySectionsIfTotalChanged() {
        if (!_isInitialDataLoaded.value) return
        val total =
            mediaRepository
                .getItemsResult(
                    limit = 0,
                    includeItemTypes = VERSIONED_ITEM_TYPES,
                    recursive = true,
                    fields = emptyList(),
                    enableTotalRecordCount = true,
                    enableImages = false,
                    enableUserData = false,
                )
                .getOrElse { e ->
                    Timber.w(e, "Could not check the item total, keeping the library sections")
                    return
                }
                .totalRecordCount
        if (total == latestRowsItemTotal) return
        Timber.d("Item total changed ($latestRowsItemTotal -> $total), refreshing library sections")
        refreshLibrarySections()
        latestRowsItemTotal = total
    }

    suspend fun applyAdminItemChange(itemId: UUID) {
        val updatedItem =
            try {
                mediaRepository.getItemById(itemId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to fetch item $itemId after admin change")
                null
            }
                ?: run {
                    refreshMusicContent(itemId)
                    return
                }

        updateItemInCaches(updatedItem)
        mediaRepository.patchItemImages(updatedItem)
        _heroCarouselItems.update { it.withPatchedImages(updatedItem) }
        mediaChangeManager.publishKnownChange(updatedItem, isContentChange = true)
    }

    private suspend fun refreshMusicContent(itemId: UUID) {
        val music =
            try {
                mediaRepository.getOwnersByIds(listOf(itemId), FieldSets.ITEM_DETAIL).filterNot {
                    it is AfinityItem
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to refresh music item $itemId after admin change")
                emptyList()
            }
        itemStore.putContent(music)
    }

    suspend fun updateItemInCaches(updatedItem: AfinityItem) {
        when (updatedItem) {
            is AfinityMovie -> {
                _latestMovies.update { it.replacedWith(updatedItem) }
                _separateMovieLibrarySections.update { sections ->
                    if (sections.none { (_, movies) -> movies.any { it.id == updatedItem.id } }) {
                        sections
                    } else {
                        sections.map { (lib, movies) -> lib to movies.replacedWith(updatedItem) }
                    }
                }
            }
            is AfinityShow -> {
                _latestTvSeries.update { it.replacedWith(updatedItem) }
                _separateTvLibrarySections.update { sections ->
                    if (sections.none { (_, shows) -> shows.any { it.id == updatedItem.id } }) {
                        sections
                    } else {
                        sections.map { (lib, shows) -> lib to shows.replacedWith(updatedItem) }
                    }
                }
            }
            is AfinityVideo -> {
                _latestHomeVideoSections.update { sections ->
                    if (sections.none { (_, items) -> items.any { it.id == updatedItem.id } }) {
                        sections
                    } else {
                        sections.map { (lib, items) -> lib to items.replacedWith(updatedItem) }
                    }
                }
            }
            else -> Unit
        }
        if (updatedItem is AfinityMovie || updatedItem is AfinityShow) {
            _separateMixedLibrarySections.update { sections ->
                if (sections.none { (_, items) -> items.any { it.id == updatedItem.id } }) {
                    sections
                } else {
                    sections.map { (lib, items) -> lib to items.replacedWith(updatedItem) }
                }
            }
        }
        _favoritesData.update { data ->
            when (updatedItem) {
                is AfinityMovie -> data.copy(movies = data.movies.replacedWith(updatedItem))
                is AfinityShow -> data.copy(shows = data.shows.replacedWith(updatedItem))
                is AfinitySeason -> data.copy(seasons = data.seasons.replacedWith(updatedItem))
                is AfinityEpisode -> data.copy(episodes = data.episodes.replacedWith(updatedItem))
                is AfinityBoxSet -> data.copy(boxSets = data.boxSets.replacedWith(updatedItem))
                is AfinityBook -> data.copy(books = data.books.replacedWith(updatedItem))
                is AfinityAudiobook ->
                    if (updatedItem.isGrouped) data
                    else data.copy(audiobookParts = data.audiobookParts.replacedWith(updatedItem))
                is AfinityVideo,
                is AfinityMusicVideo -> data.copy(videos = data.videos.replacedWith(updatedItem))
                is AfinityPhoto,
                is AfinityPhotoAlbum -> data.copy(photos = data.photos.replacedWith(updatedItem))
                else -> data
            }
        }

        val session = sessionManager.currentSession.value ?: return
        if (session.serverId.isBlank()) return
        try {
            homeCacheRepository.patchItem("${session.serverId}_${session.userId}", updatedItem)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to patch persisted home cache for ${updatedItem.id}")
        }
    }

    private suspend fun loadFavoritesData() {
        _favoritesLoadFailed.value = false
        try {
            coroutineScope {
                val mediaDeferred = async { mediaRepository.getFavoriteMediaResult() }
                val peopleDeferred = async { mediaRepository.getFavoritePeople() }
                val channelsDeferred = async {
                    if (sessionManager.currentSession.value?.canAccessLiveTv == false) {
                        emptyList()
                    } else {
                        liveTvRepository.getChannels(isFavorite = true)
                    }
                }
                val albumsDeferred = async {
                    try {
                        musicRepository.getFavoriteAlbums()
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                val artistsDeferred = async {
                    try {
                        musicRepository.getFavoriteArtists()
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                val tracksDeferred = async {
                    try {
                        musicRepository.getFavoriteTracks()
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                val playlistsDeferred = async {
                    try {
                        musicRepository.getFavoritePlaylists()
                    } catch (_: Exception) {
                        emptyList()
                    }
                }

                val media =
                    mediaDeferred.await().getOrElse { e ->
                        if (e is CancellationException) throw e
                        Timber.e(e, "Failed to load favorite media")
                        _favoritesLoadFailed.value = true
                        return@coroutineScope
                    }
                _favoritesLoadFailed.value = false

                val data =
                    FavoritesData(
                        movies = media.filterIsInstance<AfinityMovie>().sortedBy { it.name },
                        shows = media.filterIsInstance<AfinityShow>().sortedBy { it.name },
                        seasons = media.filterIsInstance<AfinitySeason>().sortedBy { it.name },
                        episodes = media.filterIsInstance<AfinityEpisode>().sortedBy { it.name },
                        boxSets = media.filterIsInstance<AfinityBoxSet>().sortedBy { it.name },
                        books = media.filterIsInstance<AfinityBook>().sortedBy { it.name },
                        audiobookParts = media.filterIsInstance<AfinityAudiobook>(),
                        videos =
                            media
                                .filter { it is AfinityVideo || it is AfinityMusicVideo }
                                .sortedBy { it.name },
                        photos =
                            media
                                .filter { it is AfinityPhoto || it is AfinityPhotoAlbum }
                                .sortedBy { it.name },
                        people = peopleDeferred.await().sortedBy { it.name },
                        channels =
                            channelsDeferred.await().sortedBy { it.channelNumber ?: it.name },
                        favoriteAlbums = albumsDeferred.await().sortedBy { it.name },
                        favoriteArtists = artistsDeferred.await().sortedBy { it.name },
                        favoriteTracks = tracksDeferred.await().sortedBy { it.name },
                        favoritePlaylists = playlistsDeferred.await().sortedBy { it.name },
                    )
                _favoritesLoaded.value = true
                _favoritesData.value = data
                favoritesRecountJob?.cancel()
                persistNavCount(data.totalCount(), preferencesRepository::setNavFavoritesCount)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to load favorites data")
            _favoritesLoadFailed.value = true
        }
    }

    private fun <T : AfinityItem> List<T>.upserted(item: T, present: Boolean): List<T> =
        if (present) (filterNot { it.id == item.id } + item).sortedBy { it.name }
        else filterNot { it.id == item.id }

    private fun <T : AfinityItem> List<T>.replacedWith(item: T): List<T> =
        if (none { it.id == item.id }) this else map { if (it.id == item.id) item else it }

    private fun <T : AfinityItem> mergeStoreUserData(items: List<T>): List<T> =
        itemStore.merge(items)

    private fun MediaChangeEvent.mayReenterLatest(): Boolean {
        if (userData == null && patch?.played != false) return false
        val item = updatedItem ?: return false
        if (item !is AfinityMovie && item !is AfinityShow) return false
        val data = userData
        val played: Boolean
        val position: Long
        if (data != null) {
            played = data.played
            position = data.playbackPositionTicks
        } else {
            played = item.played
            position = item.playbackPositionTicks
        }
        if (played || position != 0L) return false
        return _latestMovies.value.none { it.id == itemId } &&
            _latestTvSeries.value.none { it.id == itemId }
    }

    private fun heldItemById(id: UUID): AfinityItem? {
        _latestMovies.value
            .firstOrNull { it.id == id }
            ?.let {
                return it
            }
        _latestTvSeries.value
            .firstOrNull { it.id == id }
            ?.let {
                return it
            }
        _heroCarouselItems.value
            .firstOrNull { it.id == id }
            ?.let {
                return it
            }
        _separateMovieLibrarySections.value
            .firstNotNullOfOrNull { (_, movies) -> movies.firstOrNull { it.id == id } }
            ?.let {
                return it
            }
        _separateTvLibrarySections.value
            .firstNotNullOfOrNull { (_, shows) -> shows.firstOrNull { it.id == id } }
            ?.let {
                return it
            }
        _separateMixedLibrarySections.value
            .firstNotNullOfOrNull { (_, items) -> items.firstOrNull { it.id == id } }
            ?.let {
                return it
            }
        return _favoritesData.value.itemById(id)
    }

    fun updateFavoriteStatus(item: AfinityItem, isFavorite: Boolean) {
        if (!_favoritesLoaded.value) {
            scheduleFavoritesRecount()
            return
        }
        _favoritesData.update { current ->
            when (item) {
                is AfinityMovie -> current.copy(movies = current.movies.upserted(item, isFavorite))
                is AfinityShow -> current.copy(shows = current.shows.upserted(item, isFavorite))
                is AfinitySeason ->
                    current.copy(seasons = current.seasons.upserted(item, isFavorite))
                is AfinityEpisode ->
                    current.copy(episodes = current.episodes.upserted(item, isFavorite))
                is AfinityBoxSet ->
                    current.copy(boxSets = current.boxSets.upserted(item, isFavorite))
                is AfinityBook -> current.copy(books = current.books.upserted(item, isFavorite))
                is AfinityAudiobook ->
                    if (item.isGrouped) {
                        current
                    } else {
                        current.copy(
                            audiobookParts = current.audiobookParts.upserted(item, isFavorite),
                        )
                    }
                is AfinityVideo,
                is AfinityMusicVideo ->
                    current.copy(videos = current.videos.upserted(item, isFavorite))
                is AfinityPhoto,
                is AfinityPhotoAlbum ->
                    current.copy(photos = current.photos.upserted(item, isFavorite))
                is AfinityChannel ->
                    current.copy(
                        channels =
                            current.channels
                                .filterNot { it.id == item.id }
                                .let { if (isFavorite) it + item.copy(favorite = true) else it }
                                .sortedBy { it.channelNumber ?: it.name },
                    )
                else -> current
            }
        }
    }

    fun updateAlbumFavoriteStatus(album: AfinityAlbum, isFavorite: Boolean) {
        if (!_favoritesLoaded.value) {
            scheduleFavoritesRecount()
            return
        }
        _favoritesData.update { current ->
            val without = current.favoriteAlbums.filterNot { it.id == album.id }
            current.copy(
                favoriteAlbums =
                    if (isFavorite) (without + album.copy(favorite = true)).sortedBy { it.name }
                    else without,
            )
        }
    }

    fun updateArtistFavoriteStatus(artist: AfinityArtist, isFavorite: Boolean) {
        if (!_favoritesLoaded.value) {
            scheduleFavoritesRecount()
            return
        }
        _favoritesData.update { current ->
            val without = current.favoriteArtists.filterNot { it.id == artist.id }
            current.copy(
                favoriteArtists =
                    if (isFavorite) (without + artist.copy(favorite = true)).sortedBy { it.name }
                    else without,
            )
        }
    }

    fun updateTrackFavoriteStatus(track: AfinityTrack, isFavorite: Boolean) {
        if (!_favoritesLoaded.value) {
            scheduleFavoritesRecount()
            return
        }
        _favoritesData.update { current ->
            val without = current.favoriteTracks.filterNot { it.id == track.id }
            current.copy(
                favoriteTracks =
                    if (isFavorite) (without + track.copy(favorite = true)).sortedBy { it.name }
                    else without,
            )
        }
    }

    fun updatePlaylistFavoriteStatus(playlist: AfinityPlaylist, isFavorite: Boolean) {
        if (!_favoritesLoaded.value) {
            scheduleFavoritesRecount()
            return
        }
        _favoritesData.update { current ->
            val without = current.favoritePlaylists.filterNot { it.id == playlist.id }
            current.copy(
                favoritePlaylists =
                    if (isFavorite) (without + playlist.copy(favorite = true)).sortedBy { it.name }
                    else without,
            )
        }
    }

    suspend fun reloadFavorites() {
        val job =
            synchronized(this) {
                favoritesLoadJob?.takeIf { it.isActive }
                    ?: scope.async { loadFavoritesData() }.also { favoritesLoadJob = it }
            }
        job.await()
    }

    suspend fun onFavoritesChanged() {
        if (_favoritesLoaded.value) reloadFavorites() else scheduleFavoritesRecount()
    }

    private suspend fun seedNavCounts(serverId: String, userId: String) {
        try {
            if (!_favoritesLoaded.value) {
                preferencesRepository.getNavFavoritesCount(serverId, userId)?.let {
                    _favoritesProbeCount.value = it
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to read persisted nav counts")
        }
    }

    private fun launchNavCountsRefresh() {
        navCountsJob?.cancel()
        navCountsJob = scope.launch { refreshNavCounts() }
    }

    private suspend fun refreshNavCounts() {
        backgroundWorkQueue.run("nav counts") {
            if (!_favoritesLoaded.value) refreshFavoritesProbe()
        }
    }

    private suspend fun refreshFavoritesProbe() {
        val itemCount =
            mediaRepository.getFavoritesCountResult().getOrElse { e ->
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to probe favorites count")
                return
            }
        val channelCount =
            if (sessionManager.currentSession.value?.canAccessLiveTv == false) {
                0
            } else {
                liveTvRepository.getChannels(isFavorite = true).size
            }
        if (_favoritesLoaded.value) return
        val total = itemCount + channelCount
        _favoritesProbeCount.value = total
        persistNavCount(total, preferencesRepository::setNavFavoritesCount)
    }

    private fun scheduleFavoritesRecount() {
        favoritesRecountJob?.cancel()
        favoritesRecountJob = scope.launch {
            delay(FAVORITES_RECOUNT_DEBOUNCE_MS.milliseconds)
            backgroundWorkQueue.run("favorites recount") { refreshFavoritesProbe() }
        }
    }

    private suspend fun persistNavCount(
        count: Int,
        write: suspend (serverId: String, userId: String, count: Int) -> Unit,
    ) {
        val session = sessionManager.currentSession.value ?: return
        if (session.serverId.isBlank()) return
        try {
            write(session.serverId, session.userId.toString(), count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to persist nav count")
        }
    }

    suspend fun clearAllData() {
        Timber.d("Clearing all cached app data")
        _sessionCleared.tryEmit(Unit)
        initialLoadMutex.withLock {
            initialLoadJob?.cancelAndJoin()
            initialLoadJob = null
        }
        liveDataJob?.cancel()
        backgroundRefreshJob?.cancel()
        navCountsJob?.cancel()
        favoritesRecountJob?.cancel()
        favoritesLoadJob?.cancel()
        mediaRepository.clearPlaybackCaches()
        itemStore.clear()
        _heroCarouselItems.value = emptyList()
        _heroLoaded.value = false
        _libraries.value = emptyList()
        _latestMovies.value = emptyList()
        _latestTvSeries.value = emptyList()
        showSeasonCoverController.clear()
        _latestBookSections.value = emptyList()
        _latestAudiobookSections.value = emptyList()
        _latestPodcastSections.value = emptyList()
        _latestHomeVideoSections.value = emptyList()
        _latestMusicVideoSections.value = emptyList()
        _loadedPlaybackRows.value = emptySet()
        _isInitialDataLoaded.value = false
        _loadedAccountKey.value = null
        isInitialLoadSkipped.value = false
        _homeEssentialsReady.value = false
        _initialLoadFailed.value = false
        _loadingProgress.value = 0f
        _loadingPhase.value = ""
        _separateMovieLibrarySections.value = emptyList()
        _separateTvLibrarySections.value = emptyList()
        _separateMixedLibrarySections.value = emptyList()
        _favoritesLoaded.value = false
        _favoritesLoadFailed.value = false
        _favoritesProbeCount.value = 0
        _favoritesData.value = FavoritesData()
        homeCacheRepository.invalidateAll()

        try {
            deletedItemsRepository.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Failed to clear database caches")
        }
    }

    companion object {
        const val LATEST_RETAINED = 25
        const val LATEST_DISPLAYED = 15
        const val COMBINED_LATEST_FETCH = 60
        private const val DEFAULT_HERO_SLIDE_COUNT = 15
        private const val REINSERT_REFRESH_COOLDOWN_MS = 5_000L
        private const val OFFLINE_RECHECK_MS = 1_000L
        private const val PLAYBACK_SECTIONS_COALESCE_MS = 5_000L
        private const val FAVORITES_RECOUNT_DEBOUNCE_MS = 2_000L
        private val VERSIONED_ITEM_TYPES = listOf("MOVIE", "EPISODE", "VIDEO", "MUSIC_VIDEO")
        private val PLAYBACK_ROWS = PlaybackRow.entries.toSet()
        private const val LATEST_BOOKS_LIMIT = 16
        private const val LATEST_AUDIOBOOK_PARTS_LIMIT = 100
        private const val LATEST_VIDEOS_LIMIT = 16
    }
}

enum class PlaybackRow {
    CONTINUE_WATCHING,
    NEXT_UP,
    CONTINUE_READING,
    CONTINUE_LISTENING,
}

@Serializable
private data class CachedBookShelf(
    val libraryId: String,
    val libraryName: String,
    val items: List<BaseItemDto>,
)

data class FavoritesData(
    val movies: List<AfinityMovie> = emptyList(),
    val shows: List<AfinityShow> = emptyList(),
    val seasons: List<AfinitySeason> = emptyList(),
    val episodes: List<AfinityEpisode> = emptyList(),
    val boxSets: List<AfinityBoxSet> = emptyList(),
    val books: List<AfinityBook> = emptyList(),
    val audiobookParts: List<AfinityAudiobook> = emptyList(),
    val videos: List<AfinityItem> = emptyList(),
    val photos: List<AfinityItem> = emptyList(),
    val people: List<AfinityPersonDetail> = emptyList(),
    val channels: List<AfinityChannel> = emptyList(),
    val favoriteAlbums: List<AfinityAlbum> = emptyList(),
    val favoriteArtists: List<AfinityArtist> = emptyList(),
    val favoriteTracks: List<AfinityTrack> = emptyList(),
    val favoritePlaylists: List<AfinityPlaylist> = emptyList(),
) {
    val audiobooks: List<AfinityAudiobook> by lazy {
        audiobookParts.groupedIntoBooks().sortedBy { it.name.lowercase() }
    }
}

fun FavoritesData.totalCount(): Int =
    movies.size +
        shows.size +
        seasons.size +
        episodes.size +
        boxSets.size +
        books.size +
        audiobooks.size +
        videos.size +
        photos.size +
        people.size +
        channels.size +
        favoriteAlbums.size +
        favoriteArtists.size +
        favoriteTracks.size +
        favoritePlaylists.size

fun FavoritesData.itemById(id: UUID): AfinityItem? =
    movies.firstOrNull { it.id == id }
        ?: shows.firstOrNull { it.id == id }
        ?: seasons.firstOrNull { it.id == id }
        ?: episodes.firstOrNull { it.id == id }
        ?: boxSets.firstOrNull { it.id == id }
        ?: books.firstOrNull { it.id == id }
        ?: audiobookParts.firstOrNull { it.id == id }
        ?: audiobooks.firstOrNull { it.id == id }
        ?: videos.firstOrNull { it.id == id }
        ?: photos.firstOrNull { it.id == id }
        ?: channels.firstOrNull { it.id == id }
