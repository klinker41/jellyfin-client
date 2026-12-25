package com.makd.afinity.ui.home

import android.content.Context
import android.net.Uri
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.MediaChangeEvent
import com.makd.afinity.data.manager.MediaChangeManager
import com.makd.afinity.data.manager.MediaChangeSource
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.models.user.User
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.PlaybackRow
import com.makd.afinity.data.repository.auth.AuthRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.home.HomeShowSeasonCover
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.data.storage.StorageLocationProvider
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.player.ContinueListeningQueue
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testEpisode
import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testSeason
import com.makd.afinity.testutil.TestMediaFixtures.testShow
import com.makd.afinity.testutil.TestMediaFixtures.testTrack
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.testutil.TestMediaFixtures.testVideo
import com.makd.afinity.ui.item.delegates.RandomItemDelegate
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private class Harness {
        val isInitialLoadedFlow = MutableStateFlow(false)
        val homeEssentialsReadyFlow = MutableStateFlow(false)
        val heroItemsFlow =
            MutableStateFlow<List<com.makd.afinity.data.models.media.AfinityItem>>(emptyList())
        val heroLoadedFlow = MutableStateFlow(false)
        val continueWatchingFlow =
            MutableStateFlow<List<com.makd.afinity.data.models.media.AfinityItem>>(emptyList())
        val nextUpFlow =
            MutableStateFlow<List<com.makd.afinity.data.models.media.AfinityEpisode>>(emptyList())
        val continueListeningPodcastsFlow =
            MutableStateFlow<List<com.makd.afinity.data.models.music.AfinityTrack>>(emptyList())
        val latestPodcastSectionsFlow =
            MutableStateFlow<
                List<
                    Pair<
                        com.makd.afinity.data.models.media.AfinityCollection,
                        List<com.makd.afinity.data.models.music.AfinityTrack>,
                    >,
                >,
            >(
                emptyList(),
            )
        val latestHomeVideoSectionsFlow =
            MutableStateFlow<
                List<
                    Pair<
                        com.makd.afinity.data.models.media.AfinityCollection,
                        List<com.makd.afinity.data.models.media.AfinityItem>,
                    >,
                >,
            >(
                emptyList(),
            )
        val latestMoviesFlow =
            MutableStateFlow<List<com.makd.afinity.data.models.media.AfinityMovie>>(emptyList())
        val showSeasonCoversFlow = MutableStateFlow<Map<UUID, HomeShowSeasonCover>>(emptyMap())
        val currentUserFlow = MutableStateFlow<User?>(null)
        val completedDownloadsFlow = MutableStateFlow<List<DownloadInfo>>(emptyList())
        val librariesFlow =
            MutableStateFlow<List<com.makd.afinity.data.models.media.AfinityCollection>>(
                emptyList(),
            )
        val initialLoadFailedFlow = MutableStateFlow(false)
        val connectivityFlow = MutableStateFlow<Connectivity>(Connectivity.Online)
        val isOfflineFlow = MutableStateFlow(false)
        val mediaChangesFlow =
            MutableSharedFlow<com.makd.afinity.data.manager.MediaChangeEvent>(
                extraBufferCapacity = 4,
            )
        val itemStore = ItemStore()

        val context: Context =
            mockk(relaxed = true) { every { getString(any()) } returns "Home failed to load" }
        val appDataRepository: AppDataRepository =
            mockk(relaxed = true) {
                every { isInitialDataLoaded } returns isInitialLoadedFlow
                every { homeEssentialsReady } returns homeEssentialsReadyFlow
                every { heroCarouselItems } returns heroItemsFlow
                every { heroLoaded } returns heroLoadedFlow
                every { loadedPlaybackRows } returns MutableStateFlow(emptySet<PlaybackRow>())
                every { latestBookSections } returns MutableStateFlow(emptyList())
                every { latestAudiobookSections } returns MutableStateFlow(emptyList())
                every { latestPodcastSections } returns latestPodcastSectionsFlow
                every { latestHomeVideoSections } returns latestHomeVideoSectionsFlow
                every { latestMusicVideoSections } returns MutableStateFlow(emptyList())
                every { latestMovies } returns latestMoviesFlow
                every { latestTvSeries } returns MutableStateFlow(emptyList())
                every { showSeasonCovers } returns showSeasonCoversFlow
                every { separateMovieLibrarySections } returns MutableStateFlow(emptyList())
                every { libraries } returns librariesFlow
                every { separateTvLibrarySections } returns MutableStateFlow(emptyList())
                every { separateMixedLibrarySections } returns MutableStateFlow(emptyList())
                every { initialLoadFailed } returns initialLoadFailedFlow
                every { userDataOverlay } returns MutableStateFlow(emptyMap())
            }
        val mediaRepository: MediaRepository =
            mockk(relaxed = true) {
                every { getContinueWatchingFlow() } returns continueWatchingFlow
                every { continueReading } returns MutableStateFlow(emptyList())
                every { continueListening } returns MutableStateFlow(emptyList())
                every { continueListeningPodcasts } returns continueListeningPodcastsFlow
                every { getNextUpFlow() } returns nextUpFlow
            }
        val offlineModeManager: OfflineModeManager = mockk {
            every { connectivity } returns connectivityFlow
            every { isOffline } returns isOfflineFlow
        }
        val databaseRepository: DatabaseRepository =
            mockk(relaxed = true) {
                every { getAllUserDataFlow(any()) } returns MutableStateFlow(emptyList())
                every { getAllMusicTracksFlowByUser(any()) } returns MutableStateFlow(emptyList())
            }
        val downloadRepository: DownloadRepository =
            mockk(relaxed = true) {
                every { getCompletedDownloadsFlow() } returns completedDownloadsFlow
            }
        val storageLocationProvider: StorageLocationProvider =
            mockk(relaxed = true) { every { mountedVolumeIds() } returns setOf("primary") }
        val authRepository: AuthRepository = mockk { every { currentUser } returns currentUserFlow }
        val mediaChangeManager: MediaChangeManager =
            mockk(relaxed = true) {
                every { mediaChanges } returns mediaChangesFlow
                every { libraryMetadataChanges } returns MutableSharedFlow()
                every { libraryContentChanges } returns MutableSharedFlow()
            }
        val downloadPermissions: DownloadPermissions = mockk {
            every { isAllowedByServer } returns MutableStateFlow(true)
            every { isAllowedOnNetwork } returns MutableStateFlow(true)
        }

        val viewModel =
            HomeViewModel(
                context = context,
                appDataRepository = appDataRepository,
                userDataRepository = mockk(relaxed = true),
                databaseRepository = databaseRepository,
                downloadRepository = downloadRepository,
                storageLocationProvider = storageLocationProvider,
                offlineModeManager = offlineModeManager,
                authRepository = authRepository,
                mediaRepository = mediaRepository,
                mediaChangeManager = mediaChangeManager,
                itemUserDataDelegate = mockk(relaxed = true),
                downloadPermissions = downloadPermissions,
                itemStore = itemStore,
                bookMetadataStore = mockk(relaxed = true),
                audiobookDownloadStore = mockk(relaxed = true),
                continueListeningQueue = ContinueListeningQueue(),
                randomItemDelegate = RandomItemDelegate(mediaRepository),
                serverRepository =
                    mockk<ServerRepository>(relaxed = true) {
                        every { currentBaseUrl } returns MutableStateFlow("http://server")
                    },
            )
    }

    @Test
    fun `initial load clears loading flag and populates online home state`() = runTest {
        val harness = Harness()
        val movie = testMovie(id = testUuid(1), played = false)
        val watchedMovie = testMovie(id = testUuid(2), played = true)
        val hero = testMovie(id = testUuid(3))

        harness.heroItemsFlow.value = listOf(hero)
        harness.heroLoadedFlow.value = true
        harness.latestMoviesFlow.value = listOf(movie, watchedMovie)
        harness.librariesFlow.value = listOf(testCollection())
        harness.homeEssentialsReadyFlow.value = true
        harness.isInitialLoadedFlow.value = true
        advanceUntilIdle()

        val state = harness.viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.heroLoaded)
        assertEquals(listOf(hero), state.heroCarouselItems)
        assertEquals(listOf(movie), state.latestMovies)
    }

    @Test
    fun `itemStore overlay updates projected HomeUiState items`() = runTest {
        val harness = Harness()
        val movie = testMovie(id = testUuid(10), favorite = false, played = false)
        harness.continueWatchingFlow.value = listOf(movie)
        harness.isInitialLoadedFlow.value = true
        advanceUntilIdle()

        assertFalse(harness.viewModel.uiState.value.continueWatching.first().favorite)

        harness.itemStore.applyPatch(movie.id, UserDataPatch(favorite = true, played = true))
        advanceUntilIdle()

        val projected = harness.viewModel.uiState.value.continueWatching.first()
        assertTrue(projected.favorite)
        assertTrue(projected.played)
    }

    @Test
    fun `initialLoadFailed sets error when online with no libraries and session clear resets`() =
        runTest {
            val harness = Harness()
            val hero = testMovie(id = testUuid(7))
            harness.heroItemsFlow.value = listOf(hero)
            harness.isInitialLoadedFlow.value = true
            advanceUntilIdle()
            assertEquals(listOf(hero), harness.viewModel.uiState.value.heroCarouselItems)

            harness.initialLoadFailedFlow.value = true
            advanceUntilIdle()
            assertEquals("Home failed to load", harness.viewModel.uiState.value.error)

            harness.isOfflineFlow.value = true
            harness.connectivityFlow.value = Connectivity.ForcedOffline
            advanceUntilIdle()
            assertNull(harness.viewModel.uiState.value.error)
            assertTrue(harness.viewModel.uiState.value.isOffline)

            harness.heroItemsFlow.value = emptyList()
            harness.isInitialLoadedFlow.value = false
            advanceUntilIdle()
            assertTrue(harness.viewModel.uiState.value.heroCarouselItems.isEmpty())
        }

    @Test
    fun `episode selection works independently`() = runTest {
        val harness = Harness()
        val ep = testEpisode(id = testUuid(88))

        harness.viewModel.selectEpisode(ep)
        advanceUntilIdle()
        assertEquals(ep.id, harness.viewModel.selectedEpisode.value?.id)

        harness.viewModel.clearSelectedEpisode()
        assertNull(harness.viewModel.selectedEpisode.value)
    }

    @Test
    fun `podcast continue listening and latest podcasts project itemStore updates`() = runTest {
        val harness = Harness()
        val podcastLib =
            testCollection(
                id = testUuid(90),
                name = "Podcasts",
                type = com.makd.afinity.data.models.common.CollectionType.Music,
            )
        val ep = testTrack(id = testUuid(91), name = "Pod Ep", playbackPositionTicks = 300_000L)

        harness.continueListeningPodcastsFlow.value = listOf(ep)
        harness.latestPodcastSectionsFlow.value = listOf(podcastLib to listOf(ep))
        harness.isInitialLoadedFlow.value = true
        advanceUntilIdle()

        assertEquals(1, harness.viewModel.uiState.value.continueListeningPodcasts.size)
        assertEquals(1, harness.viewModel.uiState.value.latestPodcastSections.size)

        harness.itemStore.applyPatch(
            ep.id,
            UserDataPatch(played = true, playbackPositionTicks = 0L),
        )
        advanceUntilIdle()

        val projectedCont = harness.viewModel.uiState.value.continueListeningPodcasts.single()
        val projectedLatest =
            harness.viewModel.uiState.value.latestPodcastSections.single().second.single()
        assertTrue(projectedCont.played)
        assertTrue(projectedLatest.played)
        assertEquals(0L, projectedCont.playbackPositionTicks)
    }

    @Test
    fun `home video sections filter played items, project itemStore updates, and remove played items on media change`() =
        runTest {
            val harness = Harness()
            val homeVideosLib =
                testCollection(
                    id = testUuid(92),
                    name = "Home Videos",
                    type = CollectionType.HomeVideos,
                )
            val unplayedVideo = testVideo(id = testUuid(93), name = "Unplayed Clip", played = false)
            val playedVideo = testVideo(id = testUuid(94), name = "Played Clip", played = true)

            harness.latestHomeVideoSectionsFlow.value =
                listOf(homeVideosLib to listOf(unplayedVideo, playedVideo))
            harness.isInitialLoadedFlow.value = true
            advanceUntilIdle()

            val initialItems =
                harness.viewModel.uiState.value.latestHomeVideoSections.single().second
            assertEquals(listOf(unplayedVideo), initialItems)

            harness.itemStore.applyPatch(
                unplayedVideo.id,
                UserDataPatch(played = true, playbackPositionTicks = 0L),
            )
            advanceUntilIdle()

            val projected =
                harness.viewModel.uiState.value.latestHomeVideoSections.single().second.single()
            assertTrue(projected.played)

            harness.mediaChangesFlow.emit(
                MediaChangeEvent(
                    itemId = unplayedVideo.id,
                    updatedItem = unplayedVideo.copy(played = true),
                    source = MediaChangeSource.PLAYBACK,
                ),
            )
            advanceUntilIdle()

            assertTrue(harness.viewModel.uiState.value.latestHomeVideoSections.isEmpty())
        }

    @Test
    fun `showSeasonCovers flow updates uiState`() = runTest {
        val harness = Harness()
        val showId = testUuid(201)
        val expected = mapOf(showId to HomeShowSeasonCover("https://jf/S2", "HASH_S2"))

        harness.showSeasonCoversFlow.value = expected
        advanceUntilIdle()

        assertEquals(expected, harness.viewModel.uiState.value.showSeasonCovers)
    }

    @Test
    fun `offline loadDownloadedContent computes offlineShowSeasonCovers for single unwatched season`() =
        runTest {
            val harness = Harness()
            val userId = testUuid(1)
            val user = mockk<User>(relaxed = true) { every { id } returns userId }
            val ep1 =
                testEpisode(id = testUuid(301), seriesId = testUuid(10), seasonId = testUuid(11))
            val ep2 =
                testEpisode(id = testUuid(302), seriesId = testUuid(20), seasonId = testUuid(21))
            val ep3 =
                testEpisode(id = testUuid(303), seriesId = testUuid(20), seasonId = testUuid(22))
            val s1Uri: Uri = mockk { every { this@mockk.toString() } returns "file:///s1.jpg" }
            val s2Uri: Uri = mockk { every { this@mockk.toString() } returns "file:///s2.jpg" }
            val singleShow =
                testShow(id = testUuid(10), name = "Single")
                    .copy(
                        seasons =
                            listOf(
                                testSeason(id = testUuid(11), seriesId = testUuid(10))
                                    .copy(
                                        episodes = listOf(ep1),
                                        images =
                                            AfinityImages(
                                                primary = s1Uri,
                                                primaryImageBlurHash = "HASH_1",
                                            ),
                                    ),
                            ),
                    )
            val multiShow =
                testShow(id = testUuid(20), name = "Multi")
                    .copy(
                        seasons =
                            listOf(
                                testSeason(
                                        id = testUuid(21),
                                        seriesId = testUuid(20),
                                        indexNumber = 1,
                                    )
                                    .copy(
                                        episodes = listOf(ep2),
                                        images = AfinityImages(primary = s1Uri),
                                    ),
                                testSeason(
                                        id = testUuid(22),
                                        seriesId = testUuid(20),
                                        indexNumber = 2,
                                    )
                                    .copy(
                                        episodes = listOf(ep3),
                                        images = AfinityImages(primary = s2Uri),
                                    ),
                            ),
                    )
            fun downloadFor(epId: UUID) =
                DownloadInfo(
                    id = epId,
                    itemId = epId,
                    itemName = "Ep",
                    itemType = "Episode",
                    sourceId = "src",
                    sourceName = "src",
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesDownloaded = 100L,
                    totalBytes = 100L,
                    filePath = "/tmp/$epId",
                    error = null,
                    createdAt = 1L,
                    updatedAt = 1L,
                    serverId = "srv",
                    userId = userId,
                )

            coEvery { harness.databaseRepository.getAllShows(userId) } returns
                listOf(singleShow, multiShow)
            coEvery { harness.databaseRepository.getAllMovies(userId) } returns emptyList()
            coEvery { harness.databaseRepository.getAllVideos(userId) } returns emptyList()
            coEvery { harness.databaseRepository.getAllMusicVideos(userId) } returns emptyList()
            coEvery { harness.databaseRepository.getAllMusicTracksByUser(userId) } returns
                emptyList()
            coEvery { harness.databaseRepository.getAllMusicAlbumsByUser(userId) } returns
                emptyList()

            harness.completedDownloadsFlow.value =
                listOf(downloadFor(ep1.id), downloadFor(ep2.id), downloadFor(ep3.id))
            harness.currentUserFlow.value = user
            harness.isOfflineFlow.value = true
            harness.connectivityFlow.value = Connectivity.ForcedOffline
            advanceUntilIdle()

            assertEquals(
                mapOf(singleShow.id to HomeShowSeasonCover("file:///s1.jpg", "HASH_1")),
                harness.viewModel.uiState.value.offlineShowSeasonCovers,
            )
        }
}
