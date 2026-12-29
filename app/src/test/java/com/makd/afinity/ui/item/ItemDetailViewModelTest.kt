package com.makd.afinity.ui.item

import android.content.Context
import com.makd.afinity.data.manager.AdminChange
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.MediaChangeEvent
import com.makd.afinity.data.manager.MediaChangeManager
import com.makd.afinity.data.manager.MediaChangeSource
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.PlaybackEvent
import com.makd.afinity.data.manager.PlaybackStateManager
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.admin.AdminPermissionDeniedException
import com.makd.afinity.data.models.admin.AdminRequestStillRunningException
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.media.AfinityChapter
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.server.Server
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.models.user.User
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.admin.AdminRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.media.VersionDetails
import com.makd.afinity.data.repository.media.VersionDetailsLoader
import com.makd.afinity.data.repository.userdata.UserDataRepository
import com.makd.afinity.data.storage.StorageLocationProvider
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.data.store.QueryInvalidator
import com.makd.afinity.data.store.QueryKey
import com.makd.afinity.navigation.ItemDetailKey
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.mockUserItemDataDto
import com.makd.afinity.testutil.TestMediaFixtures.testEpisode
import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testSeason
import com.makd.afinity.testutil.TestMediaFixtures.testShow
import com.makd.afinity.testutil.TestMediaFixtures.testSource
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.testutil.TestMediaFixtures.testVideo
import com.makd.afinity.ui.item.components.shared.MediaSourceOption
import com.makd.afinity.ui.item.delegates.ItemDownloadDelegate
import com.makd.afinity.ui.item.delegates.ItemUserDataDelegate
import com.makd.afinity.util.NetworkConnectivityMonitor
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ItemDetailViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private class Harness(
        itemId: UUID? = testUuid(1),
        itemType: String? = "MOVIE",
        offline: Boolean = true,
        isAdmin: Boolean = false,
        canManageCollections: Boolean = false,
        canDeleteMedia: Boolean = false,
    ) {
        val userId = testUuid(77)
        val server = Server(id = "srv-1", name = "Home", address = "https://jf.example.com")
        val sessionFlow =
            MutableStateFlow<Session?>(
                Session(
                    serverId = "srv-1",
                    userId = userId,
                    serverUrl = "https://jf.example.com",
                    server = server,
                    isAdmin = isAdmin,
                    canManageCollections = canManageCollections,
                    canDeleteMedia = canDeleteMedia,
                ),
            )
        val connectivityFlow =
            MutableStateFlow<Connectivity>(
                if (offline) Connectivity.ForcedOffline else Connectivity.Online,
            )
        val isOfflineFlow = MutableStateFlow(offline)
        val isNetworkAvailableFlow = MutableStateFlow(!offline)
        val allDownloadsFlow = MutableStateFlow<List<DownloadInfo>>(emptyList())
        val itemStore = ItemStore()

        val context: Context =
            mockk(relaxed = true) { every { getString(any()) } returns "Error loading item" }
        val appDataRepository: AppDataRepository =
            mockk(relaxed = true) {
                every { lastResyncAt } returns MutableStateFlow(0L)
                every { lastUserDataChangedAt } returns MutableStateFlow(0L)
                every { userDataOverlay } returns
                    MutableStateFlow(emptyMap<UUID, AfinityUserDataDto>())
            }
        val userDataRepository: UserDataRepository =
            mockk(relaxed = true) {
                coEvery { markWatched(any()) } returns true
                coEvery { markUnwatched(any()) } returns true
            }
        val mediaRepository: MediaRepository =
            mockk(relaxed = true) {
                every { getBaseUrl() } returns "https://jf.example.com"
                coEvery { getItemDetail(any()) } returns null
                coEvery { getBoxSetsContaining(any(), any()) } returns emptyList()
            }
        val sessionManager: SessionManager =
            mockk(relaxed = true) { every { currentSession } returns sessionFlow }
        val offlineModeManager: OfflineModeManager =
            mockk(relaxed = true) {
                every { connectivity } returns connectivityFlow
                every { isOffline } returns isOfflineFlow
                coEvery { isCurrentlyOffline() } answers { isOfflineFlow.value }
                coEvery { isInternetAvailable() } answers { isNetworkAvailableFlow.value }
            }
        val databaseRepository: DatabaseRepository =
            mockk(relaxed = true) {
                coEvery { getMovie(any(), any()) } returns null
                coEvery { getShow(any(), any()) } returns null
                coEvery { getEpisode(any(), any()) } returns null
            }
        val downloadRepository: DownloadRepository =
            mockk(relaxed = true) {
                every { getAllDownloadsFlow() } returns allDownloadsFlow
                coEvery { getDownloadByItemId(any()) } returns null
            }
        val adminChangeBroadcaster: AdminChangeBroadcaster = mockk {
            every { changes } returns MutableSharedFlow<AdminChange>()
            every { itemDeleted } returns MutableSharedFlow()
        }
        val adminRepository: AdminRepository = mockk(relaxed = true)
        val mediaChangesFlow = MutableSharedFlow<MediaChangeEvent>()
        val mediaChangeManager: MediaChangeManager =
            mockk(relaxed = true) {
                every { mediaChanges } returns mediaChangesFlow
                every { batches } returns MutableSharedFlow()
            }
        val playbackStateManager: PlaybackStateManager = mockk {
            every { playbackEvents } returns MutableSharedFlow<PlaybackEvent>()
        }
        val queryInvalidator: QueryInvalidator =
            mockk(relaxed = true) {
                every { invalidations } returns MutableSharedFlow<Set<QueryKey>>()
            }
        val versionDetailsLoader: VersionDetailsLoader = mockk(relaxed = true)
        val networkMonitor: NetworkConnectivityMonitor = mockk {
            every { isNetworkAvailable } returns isNetworkAvailableFlow
        }
        val downloadPermissions: DownloadPermissions = mockk {
            every { isAllowedByServer } returns MutableStateFlow(true)
            every { isAllowedOnNetwork } returns MutableStateFlow(true)
        }
        val preferencesRepository: PreferencesRepository =
            mockk(relaxed = true) { coEvery { getVideoDownloadQuality() } returns 0 }
        val storageLocationProvider: StorageLocationProvider = mockk(relaxed = true)
        val itemDownloadDelegate =
            ItemDownloadDelegate(
                downloadRepository = downloadRepository,
                storageLocationProvider = storageLocationProvider,
                preferencesRepository = preferencesRepository,
            )
        val itemUserDataDelegate =
            ItemUserDataDelegate(
                userDataRepository = userDataRepository,
                mediaChangeManager = mediaChangeManager,
                appDataRepository = appDataRepository,
                mediaRefreshBus = mockk(relaxed = true),
            )
        val navKey =
            ItemDetailKey(
                itemId = itemId?.toString() ?: "",
                itemType = itemType,
            )

        fun createViewModel() =
            ItemDetailViewModel(
                context = context,
                appDataRepository = appDataRepository,
                userDataRepository = userDataRepository,
                mediaRepository = mediaRepository,
                musicRepository = mockk(relaxed = true),
                sessionManager = sessionManager,
                downloadRepository = downloadRepository,
                databaseRepository = databaseRepository,
                offlineModeManager = offlineModeManager,
                authRepository =
                    mockk(relaxed = true) {
                        every { currentUser } returns
                            MutableStateFlow(User(id = userId, name = "Alex", serverId = "srv-1"))
                    },
                playbackStateManager = playbackStateManager,
                adminChangeBroadcaster = adminChangeBroadcaster,
                adminRepository = adminRepository,
                mediaChangeManager = mediaChangeManager,
                itemDownloadDelegate = itemDownloadDelegate,
                itemUserDataDelegate = itemUserDataDelegate,
                preferencesRepository = preferencesRepository,
                storageLocationProvider = storageLocationProvider,
                networkMonitor = networkMonitor,
                downloadPermissions = downloadPermissions,
                itemStore = itemStore,
                playlistManager = mockk(relaxed = true),
                versionDetailsLoader = versionDetailsLoader,
                queryInvalidator = queryInvalidator,
                navKey = navKey,
                openedItem = null,
            )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `missing itemId in SavedStateHandle throws IllegalArgumentException`() {
        Harness(itemId = null).createViewModel()
    }

    @Test
    fun `offline load resolves cached movie and supports watched and favorite toggles`() = runTest {
        val movieId = testUuid(42)
        val movie = testMovie(id = movieId, played = false, favorite = false)
        val harness = Harness(itemId = movieId, offline = true, isAdmin = true)
        coEvery { harness.databaseRepository.getMovie(movieId, harness.userId) } returns movie

        val viewModel = harness.createViewModel()
        advanceUntilIdle()

        assertTrue(viewModel.isAdmin.value)
        assertTrue(viewModel.mayDeleteMedia.value)
        assertEquals(movie, viewModel.uiState.value.item)
        assertFalse(viewModel.uiState.value.isLoading)

        viewModel.toggleWatched()
        advanceUntilIdle()
        coVerify { harness.userDataRepository.markWatched(movieId) }
        assertTrue((viewModel.uiState.value.item as AfinityMovie).played)

        coEvery { harness.userDataRepository.addToFavorites(movieId) } returns true
        viewModel.toggleFavorite()
        advanceUntilIdle()
        coVerify { harness.userDataRepository.addToFavorites(movieId) }
        assertTrue((viewModel.uiState.value.item as AfinityMovie).favorite)
    }

    @Test
    fun `missing item sets error and media source selection updates state`() = runTest {
        val movieId = testUuid(43)
        val harness = Harness(itemId = movieId, offline = false)
        val viewModel = harness.createViewModel()
        advanceUntilIdle()

        assertEquals("Error loading item", viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.item)

        val sourceOpt =
            MediaSourceOption(
                id = "src-1",
                name = "4K HDR",
                quality = "4K",
                codec = "HEVC",
                size = 1024L,
                isDefault = true,
            )
        viewModel.selectMediaSource(sourceOpt)
        assertEquals(sourceOpt, viewModel.selectedMediaSource.value)
    }

    @Test
    fun `toDeleteOutcome maps admin result exceptions cleanly`() {
        assertEquals(DeleteOutcome.DELETED, Result.success(Unit).toDeleteOutcome())
        assertEquals(
            DeleteOutcome.STILL_RUNNING,
            Result.failure<Unit>(AdminRequestStillRunningException(Exception("running")))
                .toDeleteOutcome(),
        )
        assertEquals(
            DeleteOutcome.NOT_ALLOWED,
            Result.failure<Unit>(AdminPermissionDeniedException(Exception("denied")))
                .toDeleteOutcome(),
        )
        assertEquals(
            DeleteOutcome.FAILED,
            Result.failure<Unit>(RuntimeException("boom")).toDeleteOutcome(),
        )
    }

    @Test
    fun `download observation exposes matching active or completed DownloadInfo`() = runTest {
        val movieId = testUuid(44)
        val harness = Harness(itemId = movieId, offline = true)
        val movie = testMovie(id = movieId)
        coEvery { harness.databaseRepository.getMovie(movieId, harness.userId) } returns movie

        val dl =
            DownloadInfo(
                id = testUuid(45),
                itemId = movieId,
                itemName = "Movie",
                itemType = "Movie",
                sourceId = "src-1",
                sourceName = "1080p",
                status = DownloadStatus.COMPLETED,
                progress = 1f,
                bytesDownloaded = 100L,
                totalBytes = 100L,
                filePath = "/tmp/m.mkv",
                error = null,
                createdAt = 1L,
                updatedAt = 2L,
                serverId = "srv-1",
                userId = harness.userId,
            )
        harness.allDownloadsFlow.value = listOf(dl)

        val viewModel = harness.createViewModel()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.downloadInfo)
        assertEquals(dl.id, viewModel.uiState.value.downloadInfo?.id)
    }

    @Test
    fun `store seed renders immediately during detail fetch and survives null server response`() =
        runTest {
            val movieId = testUuid(50)
            val seeded = testMovie(id = movieId, name = "Seeded Movie")
            val harness = Harness(itemId = movieId, offline = false)
            harness.itemStore.put(seeded)

            val detailGate = CompletableDeferred<Unit>()
            coEvery { harness.mediaRepository.getItemDetail(movieId) } coAnswers
                {
                    detailGate.await()
                    null
                }

            val viewModel = harness.createViewModel()
            assertEquals(seeded, viewModel.uiState.value.item)
            assertFalse(viewModel.uiState.value.isLoading)
            assertTrue(viewModel.uiState.value.isDetailLoading)

            detailGate.complete(Unit)
            advanceUntilIdle()

            assertEquals(seeded, viewModel.uiState.value.item)
            assertFalse(viewModel.uiState.value.isLoading)
            assertFalse(viewModel.uiState.value.isDetailLoading)
            assertNull(viewModel.uiState.value.error)
        }

    @Test
    fun `online movie launches similar and boxset queries while BoxSet type skips containing query`() =
        runTest {
            val movieId = testUuid(51)
            val seeded = testMovie(id = movieId, name = "Parallel Movie")
            val movieHarness = Harness(itemId = movieId, itemType = "Movie", offline = false)
            movieHarness.itemStore.put(seeded)
            movieHarness.createViewModel()
            advanceUntilIdle()

            coVerify(atLeast = 1) {
                movieHarness.mediaRepository.getSimilarItems(movieId, any(), any())
            }
            coVerify(atLeast = 1) {
                movieHarness.mediaRepository.getBoxSetsContaining(movieId, any())
            }

            val boxSetId = testUuid(52)
            val boxSetHarness = Harness(itemId = boxSetId, itemType = "BoxSet", offline = false)
            boxSetHarness.createViewModel()
            advanceUntilIdle()

            coVerify(exactly = 0) {
                boxSetHarness.mediaRepository.getBoxSetsContaining(any(), any())
            }
        }

    @Test
    fun `offline episode load uses itemType fast path without querying unrelated tables`() =
        runTest {
            val episodeId = testUuid(53)
            val ep = testEpisode(id = episodeId, seriesId = testUuid(54))
            val harness = Harness(itemId = episodeId, itemType = "Episode", offline = true)
            coEvery { harness.databaseRepository.getEpisode(episodeId, harness.userId) } returns ep

            val viewModel = harness.createViewModel()
            advanceUntilIdle()

            assertEquals(ep, viewModel.uiState.value.item)
            coVerify(exactly = 1) {
                harness.databaseRepository.getEpisode(episodeId, harness.userId)
            }
            coVerify(exactly = 0) { harness.databaseRepository.getMovie(any(), any()) }
            coVerify(exactly = 0) { harness.databaseRepository.getShow(any(), any()) }
        }

    @Test
    fun `online show load populates seasons and nextEpisode, and triggers series bulk download`() =
        runTest {
            val showId = testUuid(60)
            val seasonId = testUuid(61)
            val epId = testUuid(62)
            val harness = Harness(itemId = showId, itemType = "SERIES", offline = false)

            val show = testShow(id = showId, name = "Andor")
            val season = testSeason(id = seasonId, seriesId = showId, name = "Season 1")
            val nextEp =
                testEpisode(id = epId, seriesId = showId, seasonId = seasonId, name = "Kassa")
            harness.itemStore.put(show)
            coEvery { harness.mediaRepository.getSeasons(showId, any()) } returns listOf(season)
            coEvery { harness.mediaRepository.getEpisodeToPlay(showId) } returns nextEp
            coEvery { harness.mediaRepository.getSeriesNextEpisode(showId) } returns nextEp
            coEvery { harness.downloadRepository.startSeriesDownload(showId, any(), any()) } returns
                Result.success(4)

            val viewModel = harness.createViewModel()
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.item is com.makd.afinity.data.models.media.AfinityShow,
            )
            assertEquals(1, viewModel.uiState.value.seasons.size)
            assertEquals(nextEp.id, viewModel.uiState.value.nextEpisode?.id)

            viewModel.onDownloadClick()
            advanceUntilIdle()
            coVerify { harness.downloadRepository.startSeriesDownload(showId, any(), any()) }
        }

    @Test
    fun `episode selection, movie download actions, and admin delete outcomes update state`() =
        runTest {
            val movieId = testUuid(70)
            val epId = testUuid(71)
            val showId = testUuid(72)
            val movie =
                testMovie(
                    id = movieId,
                    name = "Dune",
                    sources = listOf(testSource(id = "src-1")),
                )
            val harness =
                Harness(
                    itemId = movieId,
                    itemType = "MOVIE",
                    offline = false,
                    isAdmin = true,
                    canDeleteMedia = true,
                )
            harness.itemStore.put(movie)
            coEvery {
                harness.downloadRepository.startDownload(movieId, "src-1", any(), any(), any())
            } returns Result.success(testUuid(73))
            coEvery { harness.adminRepository.canDeleteItem(movieId.toString()) } returns true
            coEvery {
                harness.adminRepository.deleteItem(movieId.toString(), any(), any())
            } returnsMany
                listOf(
                    Result.success(Unit),
                    Result.failure(AdminPermissionDeniedException(SecurityException("denied"))),
                )

            val viewModel = harness.createViewModel()
            advanceUntilIdle()

            // Episode selection + clear
            val ep = testEpisode(id = epId, seriesId = showId, name = "Selected Ep")
            viewModel.selectEpisode(ep)
            assertEquals(epId, viewModel.selectedEpisode.value?.id)
            viewModel.clearSelectedEpisode()
            assertNull(viewModel.selectedEpisode.value)

            // Download movie via onDownloadClick -> starts download for sole source
            viewModel.onDownloadClick()
            advanceUntilIdle()
            coVerify {
                harness.downloadRepository.startDownload(movieId, "src-1", any(), any(), any())
            }

            // Admin canDelete + deleteItem outcomes
            viewModel.checkCanDelete(movieId)
            advanceUntilIdle()
            assertTrue(movieId in viewModel.deletableItemIds.value)

            var deletedOutcome: DeleteOutcome? = null
            viewModel.deleteItem(movieId) { deletedOutcome = it }
            advanceUntilIdle()
            assertEquals(DeleteOutcome.DELETED, deletedOutcome)
            assertFalse(movieId in viewModel.deletableItemIds.value)

            var deniedOutcome: DeleteOutcome? = null
            viewModel.deleteItem(movieId) { deniedOutcome = it }
            advanceUntilIdle()
            assertEquals(DeleteOutcome.NOT_ALLOWED, deniedOutcome)
        }

    @Test
    fun `offline video loads directly from video table and onDownloadClick starts download`() =
        runTest {
            val videoId = testUuid(80)
            val video =
                testVideo(
                    id = videoId,
                    name = "Home Clip",
                    sources = listOf(testSource(id = "src-video-1")),
                )
            val harness = Harness(itemId = videoId, itemType = "Video", offline = true)
            coEvery { harness.databaseRepository.getVideo(videoId, harness.userId) } returns video
            coEvery {
                harness.downloadRepository.startDownload(
                    videoId,
                    "src-video-1",
                    any(),
                    any(),
                    any(),
                )
            } returns Result.success(testUuid(81))

            val viewModel = harness.createViewModel()
            advanceUntilIdle()

            assertEquals(video, viewModel.uiState.value.item)
            coVerify(exactly = 1) { harness.databaseRepository.getVideo(videoId, harness.userId) }
            coVerify(exactly = 0) { harness.databaseRepository.getMovie(videoId, any()) }

            viewModel.onDownloadClick()
            advanceUntilIdle()

            coVerify(exactly = 1) {
                harness.downloadRepository.startDownload(
                    videoId,
                    "src-video-1",
                    any(),
                    any(),
                    any(),
                )
            }
        }

    @Test
    fun `chaptersFor selects item chapters or version chapters based on source`() {
        val primaryId = testUuid(1)
        val altId = testUuid(2)
        val primaryChapters = listOf(AfinityChapter(startPosition = 0L, name = "Primary"))
        val altChapters =
            listOf(
                AfinityChapter(
                    startPosition = 5_000L,
                    name = "Alt",
                    imageItemId = altId.toString(),
                ),
            )
        val singleSourceMovie =
            testMovie(id = primaryId)
                .copy(
                    sources = listOf(testSource(id = altId.toString())),
                    chapters = primaryChapters,
                )
        val multiSourceMovie =
            testMovie(id = primaryId)
                .copy(
                    sources =
                        listOf(
                            testSource(id = primaryId.toString()),
                            testSource(id = altId.toString()),
                        ),
                    chapters = primaryChapters,
                )
        val state =
            ItemDetailUiState(
                item = multiSourceMovie,
                versionChapters = mapOf(altId.toString() to altChapters),
            )

        assertEquals(primaryChapters, state.chaptersFor(singleSourceMovie, altId.toString()))
        assertEquals(primaryChapters, state.chaptersFor(multiSourceMovie, primaryId.toString()))
        assertEquals(altChapters, state.chaptersFor(multiSourceMovie, altId.toString()))
        assertEquals(altChapters, state.chaptersFor(multiSourceMovie, "${altId}_local"))
        assertEquals(
            emptyList<AfinityChapter>(),
            state
                .copy(versionChapters = emptyMap())
                .chaptersFor(multiSourceMovie, altId.toString()),
        )
    }

    @Test
    fun `refreshVersionPositions fetches details falls back to userData and refreshes on content change`() =
        runTest {
            val primaryId = testUuid(100)
            val alt1Id = testUuid(101)
            val alt2Id = testUuid(102)
            val alt1ChaptersV1 =
                listOf(
                    AfinityChapter(
                        startPosition = 1_000L,
                        name = "V1",
                        imageItemId = alt1Id.toString(),
                    ),
                )
            val alt1ChaptersV2 =
                listOf(
                    AfinityChapter(
                        startPosition = 2_000L,
                        name = "V2",
                        imageItemId = alt1Id.toString(),
                    ),
                )
            val movie =
                testMovie(id = primaryId)
                    .copy(
                        sources =
                            listOf(
                                testSource(id = primaryId.toString()),
                                testSource(id = alt1Id.toString()),
                                testSource(id = alt2Id.toString()),
                            ),
                    )
            val harness = Harness(itemId = primaryId, offline = false)
            harness.itemStore.put(movie)
            coEvery { harness.versionDetailsLoader.fetch(alt1Id) } returnsMany
                listOf(
                    VersionDetails(positionTicks = 50_000L, chapters = alt1ChaptersV1),
                    VersionDetails(positionTicks = 60_000L, chapters = alt1ChaptersV2),
                )
            coEvery { harness.versionDetailsLoader.fetch(alt2Id) } returns null
            coEvery { harness.userDataRepository.getUserDataBatch(any()) } returns
                mapOf(alt2Id to mockUserItemDataDto(playbackPositionTicks = 75_000L))

            val viewModel = harness.createViewModel()
            advanceUntilIdle()

            assertEquals(50_000L, viewModel.uiState.value.versionPositions[alt1Id.toString()])
            assertEquals(75_000L, viewModel.uiState.value.versionPositions[alt2Id.toString()])
            assertEquals(alt1ChaptersV1, viewModel.uiState.value.versionChapters[alt1Id.toString()])
            coVerify(exactly = 1) { harness.versionDetailsLoader.fetch(alt1Id) }
            coVerify(exactly = 1) {
                harness.userDataRepository.getUserDataBatch(listOf(alt2Id))
            }

            // Non-content change keeps cached chapters for alt1 without re-fetching it.
            harness.mediaChangesFlow.emit(
                MediaChangeEvent(
                    itemId = primaryId,
                    source = MediaChangeSource.PLAYBACK,
                    isContentChange = false,
                ),
            )
            advanceUntilIdle()
            coVerify(exactly = 1) { harness.versionDetailsLoader.fetch(alt1Id) }
            assertEquals(alt1ChaptersV1, viewModel.uiState.value.versionChapters[alt1Id.toString()])

            // Content change marks versionDetailsOutdated and re-fetches alt1.
            harness.mediaChangesFlow.emit(
                MediaChangeEvent(
                    itemId = alt1Id,
                    source = MediaChangeSource.MANUAL,
                    isContentChange = true,
                ),
            )
            advanceUntilIdle()
            coVerify(exactly = 2) { harness.versionDetailsLoader.fetch(alt1Id) }
            assertEquals(60_000L, viewModel.uiState.value.versionPositions[alt1Id.toString()])
            assertEquals(alt1ChaptersV2, viewModel.uiState.value.versionChapters[alt1Id.toString()])
        }
}
