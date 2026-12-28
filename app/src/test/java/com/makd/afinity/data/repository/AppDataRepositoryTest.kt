package com.makd.afinity.data.repository

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.makd.afinity.data.database.dao.DeletedItemDao
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.BackgroundWorkQueue
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.MediaChangeManager
import com.makd.afinity.data.manager.MediaRefreshBus
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.manager.UserImageStore
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.repository.home.HomeCacheRepository
import com.makd.afinity.data.repository.home.HomeShowSeasonCover
import com.makd.afinity.data.repository.home.HomeShowSeasonCoverController
import com.makd.afinity.data.repository.livetv.LiveTvRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testEpisode
import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testSeason
import com.makd.afinity.testutil.TestMediaFixtures.testShow
import com.makd.afinity.testutil.TestMediaFixtures.testTrack
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.testutil.TestMediaFixtures.testVideo
import com.makd.afinity.util.JellyfinImageUrlBuilder
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemDtoQueryResult
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AppDataRepositoryTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private inner class Harness {
        val context: Context = ApplicationProvider.getApplicationContext()
        val userId = testUuid(1)
        val serverId = "srv-1"
        val baseUrl = "https://jf.example.com"
        val sessionFlow = MutableStateFlow<Session?>(Session(serverId, userId, baseUrl))
        val isServerReachableFlow = MutableStateFlow(true)
        val sessionManager: SessionManager =
            mockk(relaxed = true) {
                every { currentSession } returns sessionFlow
                every { isServerReachable } returns isServerReachableFlow
            }
        val connectivityFlow = MutableStateFlow<Connectivity>(Connectivity.Online)
        val offlineModeManager: OfflineModeManager =
            mockk(relaxed = true) {
                every { connectivity } returns connectivityFlow
                coEvery { isCurrentlyOffline() } returns false
            }

        val mediaRepository: MediaRepository =
            mockk(relaxed = true) {
                every { getBaseUrl() } returns baseUrl
                every { getContinueWatchingFlow() } returns MutableStateFlow(emptyList())
                every { getNextUpFlow() } returns MutableStateFlow(emptyList())
                every { getLibrariesFlow() } returns MutableStateFlow(emptyList())
                every { continueReading } returns MutableStateFlow(emptyList())
                every { continueListening } returns MutableStateFlow(emptyList())
                every { continueListeningPodcasts } returns MutableStateFlow(emptyList())
                every { libraries } returns MutableStateFlow(emptyList())
                coEvery { getFavoritesCountResult() } returns Result.success(0)
                coEvery { getLatestDtosResult(any(), any(), any(), any(), any()) } returns
                    Result.success(emptyList())
                coEvery { getLatestMediaResult(any(), any(), any(), any(), any()) } returns
                    Result.success(emptyList())
                coEvery { getUserDataByIds(any()) } returns emptyList()
            }
        val preferencesRepository: PreferencesRepository = mockk(relaxed = true)
        val userImageStore: UserImageStore = mockk(relaxed = true)
        val imageUrlBuilder: JellyfinImageUrlBuilder = mockk(relaxed = true)
        val liveTvRepository: LiveTvRepository =
            mockk(relaxed = true) { every { channelFavoriteChanges } returns MutableSharedFlow() }
        val serverRepository: ServerRepository =
            mockk(relaxed = true) { every { currentBaseUrl } returns MutableStateFlow(baseUrl) }
        val mediaRefreshBus = MediaRefreshBus()
        val itemStore = ItemStore()
        val scope = CoroutineScope(SupervisorJob() + mainDispatcherRule.testDispatcher)
        val databaseRepository: DatabaseRepository =
            mockk(relaxed = true) {
                every { getAllUserDataFlow(any()) } returns MutableStateFlow(emptyList())
            }
        val mediaChangeManager =
            MediaChangeManager(
                mediaRepository = mediaRepository,
                databaseRepository = databaseRepository,
                sessionManager = sessionManager,
                mediaRefreshBus = mediaRefreshBus,
                itemStore = itemStore,
                scope = scope,
            )
        val musicRepository: MusicRepository = mockk(relaxed = true)
        val homeCacheRepository: HomeCacheRepository = mockk(relaxed = true)
        val adminChangeBroadcaster = AdminChangeBroadcaster()
        val persistedDeletedIds = mutableSetOf<String>()
        val deletedItemDao: DeletedItemDao =
            mockk(relaxed = true) {
                coEvery { getAllIds() } answers { persistedDeletedIds.toList() }
                coEvery { insertAll(any()) } answers
                    {
                        firstArg<List<com.makd.afinity.data.database.entities.DeletedItemEntity>>()
                            .forEach { persistedDeletedIds.add(it.itemId) }
                    }
            }
        val deletedItemsRepository = DeletedItemsRepository(deletedItemDao)
        val backgroundWorkQueue = BackgroundWorkQueue()

        fun createRepository(): AppDataRepository =
            AppDataRepository(
                context = context,
                mediaRepository = mediaRepository,
                preferencesRepository = preferencesRepository,
                sessionManager = sessionManager,
                offlineModeManager = offlineModeManager,
                userImageStore = userImageStore,
                jellyfinImageUrlBuilder = imageUrlBuilder,
                liveTvRepository = liveTvRepository,
                serverRepository = serverRepository,
                mediaRefreshBus = mediaRefreshBus,
                mediaChangeManager = mediaChangeManager,
                musicRepository = musicRepository,
                homeCacheRepository = homeCacheRepository,
                itemStore = itemStore,
                adminChangeBroadcaster = adminChangeBroadcaster,
                deletedItemsRepository = deletedItemsRepository,
                databaseRepository = databaseRepository,
                backgroundWorkQueue = backgroundWorkQueue,
                scope = scope,
            )

        fun dispose() {
            scope.cancel()
        }
    }

    @Test
    fun `loadInitialData handles cold load, populates flows, and clears cleanly`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val libMovies = testCollection(testUuid(10), "Movies", CollectionType.Movies)
                val libShows = testCollection(testUuid(11), "Shows", CollectionType.TvShows)
                val movie1 = testMovie(testUuid(20), "Inception")
                val show1 = testShow(testUuid(21), "Severance")
                val ep1 = testEpisode(id = testUuid(22), seriesId = show1.id, name = "Pilot")

                coEvery { h.homeCacheRepository.getLatestMovies(any()) } returns null
                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(libMovies, libShows))
                coEvery {
                    h.mediaRepository.getLatestMediaResult(
                        parentId = any(),
                        limit = any(),
                        fields = any(),
                        groupItems = any(),
                        includeItemTypes = any(),
                    )
                } answers
                    {
                        val parentId = firstArg<UUID?>()
                        Result.success(
                            if (parentId == libMovies.id) listOf(movie1) else listOf(show1),
                        )
                    }
                coEvery { h.mediaRepository.getContinueWatching(any()) } returns listOf(ep1)
                coEvery {
                    h.mediaRepository.getNextUp(
                        seriesId = null,
                        limit = any(),
                        fields = any(),
                        enableResumable = any(),
                    )
                } returns listOf(ep1)
                coEvery {
                    h.mediaRepository.getMovies(
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                    )
                } returns listOf(movie1)

                val repo = h.createRepository()
                runCurrent()

                repo.loadInitialData()
                runCurrent()

                assertTrue(repo.isInitialDataLoaded.value)
                assertTrue(repo.homeEssentialsReady.value)
                assertEquals(2, repo.libraries.value.size)
                assertEquals(listOf(movie1), repo.latestMovies.value)
                assertEquals(listOf(show1), repo.latestTvSeries.value)

                repo.clearAllData()
                runCurrent()

                assertFalse(repo.isInitialDataLoaded.value)
                assertEquals(0, repo.libraries.value.size)
                assertEquals(0, repo.latestMovies.value.size)
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `cache-hit boot, admin metadata update, and deletion update state and tombstones`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val cachedMovie = testMovie(testUuid(30), "Cached Old Title")
                val updatedMovie = cachedMovie.copy(name = "Fresh New Title")
                val libMovies = testCollection(testUuid(10), "Movies", CollectionType.Movies)

                coEvery { h.homeCacheRepository.getLatestMovies(any()) } returns listOf(cachedMovie)
                coEvery { h.homeCacheRepository.getLatestShows(any()) } returns emptyList()
                coEvery { h.mediaRepository.restoreCachedLibraries() } returns listOf(libMovies)
                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(libMovies))
                coEvery { h.mediaRepository.getItemById(cachedMovie.id) } returns updatedMovie
                coEvery {
                    h.mediaRepository.getLatestMediaResult(
                        parentId = any(),
                        limit = any(),
                        fields = any(),
                        groupItems = any(),
                        includeItemTypes = any(),
                    )
                } returns Result.success(listOf(cachedMovie))

                val repo = h.createRepository()
                runCurrent()

                repo.loadInitialData()
                runCurrent()
                assertTrue(repo.isInitialDataLoaded.value)
                assertEquals("Cached Old Title", repo.latestMovies.value.firstOrNull()?.name)

                h.adminChangeBroadcaster.notifyItemChanged(cachedMovie.id.toString())
                runCurrent()
                assertEquals("Fresh New Title", repo.latestMovies.value.firstOrNull()?.name)

                coEvery {
                    h.mediaRepository.getLatestMediaResult(
                        parentId = any(),
                        limit = any(),
                        fields = any(),
                        groupItems = any(),
                        includeItemTypes = any(),
                    )
                } returns Result.success(emptyList())
                repo.onItemDeleted(cachedMovie.id.toString())
                runCurrent()
                withContext(Dispatchers.Default) {
                    withTimeout(2_000L) { repo.latestMovies.first { it.isEmpty() } }
                }
                assertEquals(0, repo.latestMovies.value.size)
                assertTrue(
                    com.makd.afinity.util.ItemIds.normalize(cachedMovie.id.toString()) in
                        h.deletedItemsRepository.deletedIds(),
                )
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `latestPodcastSections loads unplayed episodes only from podcast libraries and updates continue listening filled state`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val podcastLib = testCollection(testUuid(80), "Podcasts", CollectionType.Music)
                val musicLib = testCollection(testUuid(81), "Music", CollectionType.Music)
                val episodeId = testUuid(82)
                val podcastDto =
                    BaseItemDto(
                        id = episodeId,
                        type = BaseItemKind.AUDIO,
                        name = "Unplayed Episode",
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = episodeId.toString(),
                                itemId = episodeId,
                            ),
                    )
                val resumedPodcast =
                    testTrack(
                        id = testUuid(83),
                        name = "In Progress",
                        playbackPositionTicks = 500_000L,
                    )

                every { h.mediaRepository.continueListeningPodcasts } returns
                    MutableStateFlow(listOf(resumedPodcast))
                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(podcastLib, musicLib))
                coEvery {
                    h.mediaRepository.getItemsResult(
                        parentId = podcastLib.id,
                        sortBy = any(),
                        sortDescending = any(),
                        limit = any(),
                        includeItemTypes = listOf("AUDIO"),
                        fields = any(),
                        recursive = true,
                        criteria = match { it.isPlayed == false },
                        enableImages = true,
                        enableImageTypes = listOf("PRIMARY"),
                        enableUserData = true,
                    )
                } returns
                    Result.success(
                        BaseItemDtoQueryResult(
                            items = listOf(podcastDto),
                            startIndex = 0,
                            totalRecordCount = 1,
                        ),
                    )

                val repo = h.createRepository()
                runCurrent()
                repo.loadInitialData()
                runCurrent()

                val sections = repo.latestPodcastSections.value
                assertEquals(1, sections.size)
                assertEquals(podcastLib.id, sections.single().first.id)
                assertEquals(listOf(episodeId), sections.single().second.map { it.id })
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `latestPodcastSections and latestAudiobookSections sort newest first and oldest last`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val podcastLib = testCollection(testUuid(85), "Podcasts", CollectionType.Music)
                val bookLib = testCollection(testUuid(86), "Audiobooks", CollectionType.Books)

                val podOld =
                    BaseItemDto(
                        id = testUuid(87),
                        type = BaseItemKind.AUDIO,
                        name = "Old Pod",
                        dateCreated = java.time.LocalDateTime.of(2026, 10, 1, 10, 0),
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = testUuid(87).toString(),
                                itemId = testUuid(87),
                            ),
                    )
                val podNew =
                    BaseItemDto(
                        id = testUuid(88),
                        type = BaseItemKind.AUDIO,
                        name = "New Pod",
                        dateCreated = java.time.LocalDateTime.of(2026, 11, 20, 10, 0),
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = testUuid(88).toString(),
                                itemId = testUuid(88),
                            ),
                    )
                val podMid =
                    BaseItemDto(
                        id = testUuid(89),
                        type = BaseItemKind.AUDIO,
                        name = "Mid Pod",
                        dateCreated = java.time.LocalDateTime.of(2026, 11, 5, 10, 0),
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = testUuid(89).toString(),
                                itemId = testUuid(89),
                            ),
                    )

                val abOld =
                    BaseItemDto(
                        id = testUuid(90),
                        type = BaseItemKind.AUDIO_BOOK,
                        name = "Old Audiobook",
                        parentId = bookLib.id,
                        dateCreated = java.time.LocalDateTime.of(2026, 9, 1, 10, 0),
                    )
                val abNewPart1 =
                    BaseItemDto(
                        id = testUuid(91),
                        type = BaseItemKind.AUDIO_BOOK,
                        name = "Part 1",
                        album = "Multi-Part Book",
                        indexNumber = 1,
                        parentId = bookLib.id,
                        dateCreated = java.time.LocalDateTime.of(2026, 11, 22, 10, 0),
                    )
                val abNewPart2 =
                    BaseItemDto(
                        id = testUuid(92),
                        type = BaseItemKind.AUDIO_BOOK,
                        name = "Part 2",
                        album = "Multi-Part Book",
                        indexNumber = 2,
                        parentId = bookLib.id,
                        dateCreated = java.time.LocalDateTime.of(2026, 11, 23, 10, 0),
                    )

                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(podcastLib, bookLib))
                coEvery {
                    h.mediaRepository.getItemsResult(
                        parentId = podcastLib.id,
                        sortBy = any(),
                        sortDescending = any(),
                        limit = any(),
                        includeItemTypes = listOf("AUDIO"),
                        fields = any(),
                        recursive = true,
                        criteria = match { it.isPlayed == false },
                        enableImages = true,
                        enableImageTypes = listOf("PRIMARY"),
                        enableUserData = true,
                    )
                } returns
                    Result.success(
                        BaseItemDtoQueryResult(
                            items = listOf(podOld, podNew, podMid),
                            startIndex = 0,
                            totalRecordCount = 3,
                        ),
                    )
                coEvery {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = bookLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.AUDIO_BOOK),
                    )
                } returns Result.success(listOf(abOld, abNewPart1, abNewPart2))

                val repo = h.createRepository()
                runCurrent()
                repo.loadInitialData()
                runCurrent()

                assertEquals(
                    listOf(testUuid(88), testUuid(89), testUuid(87)),
                    repo.latestPodcastSections.value.single().second.map { it.id },
                )
                assertEquals(
                    listOf("Multi-Part Book", "Old Audiobook"),
                    repo.latestAudiobookSections.value.single().second.map { it.name },
                )
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `refreshPlaybackSections refreshes latestPodcastSections when podcast library exists and row is visible`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val podcastLib = testCollection(testUuid(95), "Podcasts", CollectionType.Music)
                val firstEp =
                    BaseItemDto(
                        id = testUuid(96),
                        type = BaseItemKind.AUDIO,
                        name = "First Unplayed",
                        dateCreated = java.time.LocalDateTime.of(2026, 11, 20, 10, 0),
                    )
                val secondEp =
                    BaseItemDto(
                        id = testUuid(97),
                        type = BaseItemKind.AUDIO,
                        name = "Backfilled Unplayed",
                        dateCreated = java.time.LocalDateTime.of(2026, 11, 19, 10, 0),
                    )
                var currentItems = listOf(firstEp)

                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(podcastLib))
                coEvery {
                    h.mediaRepository.getItemsResult(
                        parentId = podcastLib.id,
                        sortBy = any(),
                        sortDescending = any(),
                        limit = any(),
                        includeItemTypes = listOf("AUDIO"),
                        fields = any(),
                        recursive = true,
                        criteria = match { it.isPlayed == false },
                        enableImages = true,
                        enableImageTypes = listOf("PRIMARY"),
                        enableUserData = true,
                    )
                } answers
                    {
                        Result.success(
                            BaseItemDtoQueryResult(
                                items = currentItems,
                                startIndex = 0,
                                totalRecordCount = currentItems.size,
                            ),
                        )
                    }

                val repo = h.createRepository()
                runCurrent()
                repo.loadInitialData()
                runCurrent()
                assertEquals(
                    listOf(testUuid(96)),
                    repo.latestPodcastSections.value.single().second.map { it.id },
                )

                currentItems = listOf(secondEp)
                repo.refreshPlaybackSections()
                runCurrent()
                assertEquals(
                    listOf(testUuid(97)),
                    repo.latestPodcastSections.value.single().second.map { it.id },
                )
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `loadInitialData retains photo libraries without fetching them and loads only unplayed videos for home video libraries`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val photosLib = testCollection(testUuid(110), "Photos", CollectionType.Photos)
                val homeVideosLib =
                    testCollection(testUuid(111), "Home Videos", CollectionType.HomeVideos)
                val photoOnlyHomeVideosLib =
                    testCollection(testUuid(112), "Camera Roll", CollectionType.HomeVideos)

                val unplayedVideo =
                    BaseItemDto(
                        id = testUuid(113),
                        type = BaseItemKind.VIDEO,
                        name = "Birthday Clip",
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = testUuid(113).toString(),
                                itemId = testUuid(113),
                            ),
                    )
                val playedVideo =
                    BaseItemDto(
                        id = testUuid(114),
                        type = BaseItemKind.VIDEO,
                        name = "Watched Clip",
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 1,
                                isFavorite = false,
                                played = true,
                                key = testUuid(114).toString(),
                                itemId = testUuid(114),
                            ),
                    )
                val photoItem =
                    BaseItemDto(
                        id = testUuid(115),
                        type = BaseItemKind.PHOTO,
                        name = "Beach Photo",
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = testUuid(115).toString(),
                                itemId = testUuid(115),
                            ),
                    )
                val photoAlbumItem =
                    BaseItemDto(
                        id = testUuid(116),
                        type = BaseItemKind.PHOTO_ALBUM,
                        name = "Vacation Album",
                    )
                val folderItem =
                    BaseItemDto(
                        id = testUuid(117),
                        type = BaseItemKind.FOLDER,
                        name = "2026 Folder",
                    )

                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(photosLib, homeVideosLib, photoOnlyHomeVideosLib))
                coEvery {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = homeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                } returns
                    Result.success(
                        listOf(unplayedVideo, playedVideo, photoItem, photoAlbumItem, folderItem),
                    )
                coEvery {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = photoOnlyHomeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                } returns Result.success(listOf(photoItem, playedVideo))

                val repo = h.createRepository()
                runCurrent()
                repo.loadInitialData()
                runCurrent()

                assertEquals(
                    listOf(photosLib, homeVideosLib, photoOnlyHomeVideosLib),
                    repo.libraries.value,
                )
                coVerify(exactly = 0) {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = photosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = any(),
                        includeItemTypes = any(),
                    )
                }
                coVerify(exactly = 1) {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = homeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                }
                assertEquals(1, repo.latestHomeVideoSections.value.size)
                assertEquals(homeVideosLib.id, repo.latestHomeVideoSections.value.single().first.id)
                assertEquals(
                    listOf(unplayedVideo.id),
                    repo.latestHomeVideoSections.value.single().second.map { it.id },
                )
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `restoreVideoShelves strips legacy cached photos and played videos and refresh overwrites empty cache`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val homeVideosLib =
                    testCollection(testUuid(121), "Home Videos", CollectionType.HomeVideos)
                val cacheKey = "${h.serverId}_${h.userId}"
                val unplayedVideo =
                    BaseItemDto(
                        id = testUuid(122),
                        type = BaseItemKind.VIDEO,
                        name = "Unplayed Clip",
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = testUuid(122).toString(),
                                itemId = testUuid(122),
                            ),
                    )
                val playedVideo =
                    BaseItemDto(
                        id = testUuid(123),
                        type = BaseItemKind.VIDEO,
                        name = "Played Clip",
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 1,
                                isFavorite = false,
                                played = true,
                                key = testUuid(123).toString(),
                                itemId = testUuid(123),
                            ),
                    )
                val legacyPhoto =
                    BaseItemDto(
                        id = testUuid(124),
                        type = BaseItemKind.PHOTO,
                        name = "Legacy Cached Photo",
                    )
                val legacyFolder =
                    BaseItemDto(
                        id = testUuid(125),
                        type = BaseItemKind.FOLDER,
                        name = "Legacy Cached Folder",
                    )
                val itemsJson =
                    Json.encodeToString(
                        ListSerializer(BaseItemDto.serializer()),
                        listOf(unplayedVideo, playedVideo, legacyPhoto, legacyFolder),
                    )
                val cachedShelfJson =
                    """[{"libraryId":"${homeVideosLib.id}","libraryName":"Home Videos","items":$itemsJson}]"""

                val librariesDeferred =
                    CompletableDeferred<
                        Result<List<com.makd.afinity.data.models.media.AfinityCollection>>,
                    >()
                coEvery { h.homeCacheRepository.getLatestMovies(any()) } returns
                    listOf(testMovie(testUuid(126)))
                coEvery { h.homeCacheRepository.getLatestShows(any()) } returns emptyList()
                coEvery { h.mediaRepository.restoreCachedLibraries() } returns listOf(homeVideosLib)
                coEvery { h.homeCacheRepository.getRaw("latest_home_videos_$cacheKey") } returns
                    cachedShelfJson
                coEvery { h.mediaRepository.getLibrariesResult() } coAnswers
                    {
                        librariesDeferred.await()
                    }
                coEvery {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = homeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                } returns Result.success(listOf(playedVideo))

                val repo = h.createRepository()
                runCurrent()
                repo.loadInitialData()
                runCurrent()

                assertEquals(
                    listOf(unplayedVideo.id),
                    repo.latestHomeVideoSections.value.single().second.map { it.id },
                )

                librariesDeferred.complete(Result.success(listOf(homeVideosLib)))
                runCurrent()

                assertTrue(repo.latestHomeVideoSections.value.isEmpty())
                coVerify { h.homeCacheRepository.putRaw("latest_home_videos_$cacheKey", "[]") }
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `home video sections update on admin change, delete cleanly, and refresh playback sections without music videos`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val homeVideosLib =
                    testCollection(testUuid(130), "Home Videos", CollectionType.HomeVideos)
                val musicVideosLib =
                    testCollection(testUuid(131), "Music Videos", CollectionType.MusicVideos)
                val videoId = testUuid(132)
                val videoDto =
                    BaseItemDto(
                        id = videoId,
                        type = BaseItemKind.VIDEO,
                        name = "Old Home Video",
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 0L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = videoId.toString(),
                                itemId = videoId,
                            ),
                    )
                val updatedVideo = testVideo(id = videoId, name = "Renamed Home Video")

                val updatedVideoDto = videoDto.copy(name = "Renamed Home Video")

                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(homeVideosLib, musicVideosLib))
                coEvery {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = homeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                } returns Result.success(listOf(videoDto))

                val repo = h.createRepository()
                runCurrent()
                repo.loadInitialData()
                runCurrent()

                assertEquals(
                    "Old Home Video",
                    repo.latestHomeVideoSections.value.single().second.single().name,
                )

                repo.updateItemInCaches(updatedVideo)
                assertEquals(
                    "Renamed Home Video",
                    repo.latestHomeVideoSections.value.single().second.single().name,
                )

                coEvery {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = homeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                } returns Result.success(listOf(updatedVideoDto))
                repo.refreshPlaybackSections()
                runCurrent()
                coVerify(exactly = 2) {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = homeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                }
                coVerify(exactly = 1) {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = musicVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.MUSIC_VIDEO),
                    )
                }

                coEvery {
                    h.mediaRepository.getLatestDtosResult(
                        parentId = homeVideosLib.id,
                        limit = any(),
                        fields = any(),
                        groupItems = false,
                        includeItemTypes = listOf(BaseItemKind.VIDEO),
                    )
                } returns Result.success(emptyList())
                repo.onItemsDeleted(listOf(videoId.toString()))
                runCurrent()
                withContext(Dispatchers.Default) {
                    withTimeout(2_000L) { repo.latestHomeVideoSections.first { it.isEmpty() } }
                }
                assertTrue(repo.latestHomeVideoSections.value.isEmpty())
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `loadInitialData resolves, persists, restores, refreshes on change, and clears showSeasonCovers`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            try {
                val libShows = testCollection(testUuid(11), "Shows", CollectionType.TvShows)
                val show1 = testShow(testUuid(21), "Severance")
                val cacheKey = "${h.serverId}_${h.userId}"
                val coverKey = HomeShowSeasonCoverController.storageKey(cacheKey)
                val rawCache = mutableMapOf<String, String>()
                val season1 =
                    testSeason(id = testUuid(31), seriesId = show1.id, indexNumber = 1)
                        .copy(
                            unplayedItemCount = 4,
                            images =
                                AfinityImages(
                                    primary =
                                        android.net.Uri.parse("https://jf.example.com/S1/Primary"),
                                    primaryImageBlurHash = "HASH_S1",
                                ),
                        )
                val season2 =
                    testSeason(id = testUuid(32), seriesId = show1.id, indexNumber = 2)
                        .copy(
                            unplayedItemCount = 3,
                            images =
                                AfinityImages(
                                    primary =
                                        android.net.Uri.parse("https://jf.example.com/S2/Primary"),
                                    primaryImageBlurHash = "HASH_S2",
                                ),
                        )

                coEvery { h.homeCacheRepository.putRaw(any(), any()) } answers
                    {
                        rawCache[firstArg()] = secondArg()
                    }
                coEvery { h.homeCacheRepository.getRaw(any(), any()) } answers
                    {
                        rawCache[firstArg()]
                    }
                coEvery { h.homeCacheRepository.getLatestMovies(any()) } returns null
                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(libShows))
                coEvery {
                    h.mediaRepository.getLatestMediaResult(
                        parentId = any(),
                        limit = any(),
                        fields = any(),
                        groupItems = any(),
                        includeItemTypes = any(),
                    )
                } returns Result.success(listOf(show1))
                coEvery { h.mediaRepository.getSeasons(show1.id, FieldSets.SEASON_CARDS) } returns
                    listOf(season1)

                val repo = h.createRepository()
                runCurrent()
                repo.loadInitialData()
                runCurrent()

                val expectedCover =
                    mapOf(
                        show1.id to
                            HomeShowSeasonCover(
                                imageUrl = "https://jf.example.com/S1/Primary",
                                blurHash = "HASH_S1",
                            ),
                    )
                assertEquals(expectedCover, repo.showSeasonCovers.value)
                assertTrue(rawCache.containsKey(coverKey))

                // Media change resulting in multiple unwatched seasons removes the override.
                coEvery { h.mediaRepository.getSeasons(show1.id, FieldSets.SEASON_CARDS) } returns
                    listOf(season1, season2)
                h.mediaChangeManager.publishKnownChange(
                    updatedItem = testEpisode(id = testUuid(41), seriesId = show1.id),
                    patch = UserDataPatch(played = false),
                )
                runCurrent()
                assertTrue(repo.showSeasonCovers.value.isEmpty())

                // Re-populate persisted cache and verify cache-hit path restores it.
                val cachedJson =
                    Json.encodeToString(
                        MapSerializer(
                            String.serializer(),
                            HomeShowSeasonCover.serializer(),
                        ),
                        mapOf(
                            show1.id.toString() to
                                HomeShowSeasonCover("https://jf.example.com/S1/Primary", "HASH_S1"),
                        ),
                    )
                repo.clearAllData()
                runCurrent()
                assertTrue(repo.showSeasonCovers.value.isEmpty())

                rawCache[coverKey] = cachedJson
                coEvery { h.homeCacheRepository.getLatestMovies(any()) } returns emptyList()
                coEvery { h.homeCacheRepository.getLatestShows(any()) } returns listOf(show1)
                coEvery { h.mediaRepository.getSeasons(show1.id, FieldSets.SEASON_CARDS) } returns
                    listOf(season1)
                val cachedRepo = h.createRepository()
                runCurrent()
                cachedRepo.loadInitialData()
                runCurrent()
                assertEquals(expectedCover, cachedRepo.showSeasonCovers.value)
            } finally {
                h.dispose()
            }
        }

    @Test
    fun `skipInitialDataLoad retries when back online while reachable giveUpInitialDataLoad does not`() =
        runTest(timeout = 30.seconds) {
            val h = Harness()
            val h2 = Harness()
            try {
                val libMovies = testCollection(testUuid(10), "Movies", CollectionType.Movies)
                h.connectivityFlow.value = Connectivity.NoNetwork
                h.isServerReachableFlow.value = false
                coEvery { h.offlineModeManager.isCurrentlyOffline() } returns true
                coEvery { h.homeCacheRepository.getLatestMovies(any()) } returns null
                coEvery { h.mediaRepository.getLibrariesResult() } returns
                    Result.success(listOf(libMovies))

                val repo = h.createRepository()
                runCurrent()
                repo.skipInitialDataLoad()
                runCurrent()

                assertTrue(repo.isInitialDataLoaded.value)
                assertTrue(repo.homeEssentialsReady.value)
                assertTrue(repo.libraries.value.isEmpty())

                h.isServerReachableFlow.value = true
                coEvery { h.offlineModeManager.isCurrentlyOffline() } returns false
                h.connectivityFlow.value = Connectivity.Online
                runCurrent()

                coVerify(exactly = 1) { h.serverRepository.awaitSettledAddress() }
                assertEquals(listOf(libMovies), repo.libraries.value)

                h2.isServerReachableFlow.value = true
                h2.connectivityFlow.value = Connectivity.NoNetwork
                val repo2 = h2.createRepository()
                runCurrent()
                repo2.giveUpInitialDataLoad()
                runCurrent()

                assertTrue(repo2.isInitialDataLoaded.value)
                h2.connectivityFlow.value = Connectivity.Online
                runCurrent()

                coVerify(exactly = 0) { h2.serverRepository.awaitSettledAddress() }
                coVerify(exactly = 0) { h2.mediaRepository.getLibrariesResult() }
            } finally {
                h.dispose()
                h2.dispose()
            }
        }
}
