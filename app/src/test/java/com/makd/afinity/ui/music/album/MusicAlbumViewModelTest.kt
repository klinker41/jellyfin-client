package com.makd.afinity.ui.music.album

import android.app.Application
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.models.player.MusicQuality
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.player.music.PodcastProgressTracker
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testAlbum
import com.makd.afinity.testutil.TestMediaFixtures.testTrack
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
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
class MusicAlbumViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        albumId: UUID,
        isPodcast: Boolean,
    ): MusicAlbumViewModel {
        val album = testAlbum(id = albumId).copy(artistId = null, artist = null)
        val tracks = listOf(testTrack(id = testUuid(501)).copy(albumId = albumId))
        val musicRepository: MusicRepository =
            mockk(relaxed = true) {
                coEvery { getCachedAlbumById(albumId) } returns null
                coEvery { getCachedAlbumTracks(albumId) } returns emptyList()
                coEvery { getCachedArtistImageUrl(any()) } returns null
                coEvery { getAlbumByIdResult(albumId) } returns Result.success(album)
                coEvery { getAlbumTracks(albumId) } returns tracks
                coEvery { getSimilarAlbums(any(), any(), any()) } returns emptyList()
            }
        val downloadRepository: DownloadRepository =
            mockk(relaxed = true) { every { getAllDownloadsFlow() } returns flowOf(emptyList()) }
        val adminChangeBroadcaster: AdminChangeBroadcaster =
            mockk(relaxed = true) { every { changes } returns MutableSharedFlow() }
        val downloadPermissions: DownloadPermissions =
            mockk(relaxed = true) {
                every { isAllowedByServer } returns MutableStateFlow(true)
                every { isAllowedOnNetwork } returns MutableStateFlow(true)
            }
        val offlineModeManager: OfflineModeManager =
            mockk(relaxed = true) {
                every { isOffline } returns MutableStateFlow(false)
                coEvery { isCurrentlyOffline() } returns false
                coEvery { isInternetAvailable() } returns true
            }
        val networkMonitor: NetworkConnectivityMonitor =
            mockk(relaxed = true) { every { isNetworkAvailable } returns MutableStateFlow(true) }
        val podcastProgressTracker: PodcastProgressTracker =
            mockk(relaxed = true) {
                coEvery { isPodcastAlbumCached(albumId) } returns isPodcast
                coEvery { isPodcastAlbum(albumId) } returns isPodcast
            }
        val preferencesRepository: PreferencesRepository =
            mockk(relaxed = true) {
                every { getMusicDownloadQualityFlow() } returns
                    flowOf(MusicQuality.ORIGINAL_BITRATE)
            }

        return MusicAlbumViewModel(
            musicRepository = musicRepository,
            downloadRepository = downloadRepository,
            adminChangeBroadcaster = adminChangeBroadcaster,
            appDataRepository = mockk<AppDataRepository>(relaxed = true),
            downloadPermissions = downloadPermissions,
            itemStore = ItemStore(),
            offlineModeManager = offlineModeManager,
            networkMonitor = networkMonitor,
            mediaRepository = mockk<MediaRepository>(relaxed = true),
            podcastProgressTracker = podcastProgressTracker,
            preferencesRepository = preferencesRepository,
            savedStateHandle = SavedStateHandle(mapOf("albumId" to albumId.toString())),
        )
    }

    @Test
    fun `load sets isPodcast true when album belongs to a podcast library`() = runTest {
        val albumId = testUuid(610)
        val vm = createViewModel(albumId = albumId, isPodcast = true)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.isPodcast)
        assertEquals(1, vm.uiState.value.tracks.size)
    }

    @Test
    fun `load sets isPodcast false for non-podcast music albums`() = runTest {
        val albumId = testUuid(611)
        val vm = createViewModel(albumId = albumId, isPodcast = false)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.isPodcast)
        assertEquals(1, vm.uiState.value.tracks.size)
    }

    @Test
    fun `downloaded podcast show renders immediately while online refresh is pending and preserves local cover`() =
        runTest {
            val albumId = testUuid(620)
            val epId = testUuid(621)
            val localAlbumCover = "file:///storage/album/cover.jpg".toUri()
            val localTrackCover = "file:///storage/track/cover.jpg"
            val cachedAlbum =
                testAlbum(id = albumId)
                    .copy(
                        name = "Cached Podcast",
                        artistId = null,
                        artist = null,
                        images =
                            com.makd.afinity.data.models.media.AfinityImages(
                                primary = localAlbumCover,
                            ),
                    )
            val cachedTracks =
                listOf(
                    testTrack(id = epId)
                        .copy(
                            albumId = albumId,
                            localFilePath = "file:///storage/ep.mp3",
                            localImagePath = localTrackCover,
                        ),
                )
            val onlineAlbumDeferred =
                CompletableDeferred<com.makd.afinity.data.models.music.AfinityAlbum?>()
            val onlineTracksDeferred =
                CompletableDeferred<List<com.makd.afinity.data.models.music.AfinityTrack>>()

            val musicRepository: MusicRepository =
                mockk(relaxed = true) {
                    coEvery { getCachedAlbumById(albumId) } returns cachedAlbum
                    coEvery { getCachedAlbumTracks(albumId) } returns cachedTracks
                    coEvery { getCachedArtistImageUrl(any()) } returns null
                    coEvery { getAlbumByIdResult(albumId) } coAnswers
                        {
                            Result.success(onlineAlbumDeferred.await())
                        }
                    coEvery { getAlbumTracks(albumId) } coAnswers { onlineTracksDeferred.await() }
                    coEvery { getSimilarAlbums(any(), any(), any()) } returns emptyList()
                }
            val podcastProgressTracker: PodcastProgressTracker =
                mockk(relaxed = true) {
                    coEvery { isPodcastAlbumCached(albumId) } returns true
                    coEvery { isPodcastAlbum(albumId) } returns true
                }
            val offlineModeManager: OfflineModeManager =
                mockk(relaxed = true) {
                    every { isOffline } returns MutableStateFlow(false)
                    coEvery { isCurrentlyOffline() } returns false
                    coEvery { isInternetAvailable() } returns true
                }

            val vm =
                MusicAlbumViewModel(
                    musicRepository = musicRepository,
                    downloadRepository =
                        mockk(relaxed = true) {
                            every { getAllDownloadsFlow() } returns flowOf(emptyList())
                        },
                    adminChangeBroadcaster =
                        mockk(relaxed = true) { every { changes } returns MutableSharedFlow() },
                    appDataRepository = mockk<AppDataRepository>(relaxed = true),
                    downloadPermissions =
                        mockk(relaxed = true) {
                            every { isAllowedByServer } returns MutableStateFlow(true)
                            every { isAllowedOnNetwork } returns MutableStateFlow(true)
                        },
                    itemStore = ItemStore(),
                    offlineModeManager = offlineModeManager,
                    networkMonitor =
                        mockk(relaxed = true) {
                            every { isNetworkAvailable } returns MutableStateFlow(true)
                        },
                    mediaRepository = mockk<MediaRepository>(relaxed = true),
                    podcastProgressTracker = podcastProgressTracker,
                    preferencesRepository =
                        mockk(relaxed = true) {
                            every { getMusicDownloadQualityFlow() } returns
                                flowOf(MusicQuality.ORIGINAL_BITRATE)
                        },
                    savedStateHandle = SavedStateHandle(mapOf("albumId" to albumId.toString())),
                )

            testScheduler.runCurrent()

            assertFalse(vm.uiState.value.isLoading)
            assertTrue(vm.uiState.value.isPodcast)
            assertEquals("Cached Podcast", vm.uiState.value.album?.name)
            assertEquals(1, vm.uiState.value.tracks.size)

            val onlineAlbum =
                cachedAlbum.copy(
                    overview = "Updated overview",
                    images =
                        com.makd.afinity.data.models.media.AfinityImages(
                            primary = "https://jf.example.com/album.jpg".toUri(),
                        ),
                )
            val onlineTracks =
                listOf(
                    testTrack(id = epId)
                        .copy(
                            albumId = albumId,
                            name = "Updated Ep Name",
                            images =
                                com.makd.afinity.data.models.media.AfinityImages(
                                    primary = "https://jf.example.com/ep.jpg".toUri(),
                                ),
                        ),
                )
            onlineAlbumDeferred.complete(onlineAlbum)
            onlineTracksDeferred.complete(onlineTracks)
            advanceUntilIdle()

            assertEquals("Updated overview", vm.uiState.value.album?.overview)
            assertEquals(localAlbumCover, vm.uiState.value.album?.images?.primary)
            assertEquals("Updated Ep Name", vm.uiState.value.tracks.single().name)
            assertEquals(localTrackCover.toUri(), vm.uiState.value.tracks.single().images.primary)
            assertEquals("file:///storage/ep.mp3", vm.uiState.value.tracks.single().localFilePath)
        }

    @Test
    fun `synthesizes album header when only cached tracks exist and skips network when offline`() =
        runTest {
            val albumId = testUuid(630)
            val epId = testUuid(631)
            val cachedTracks =
                listOf(
                    testTrack(id = epId)
                        .copy(
                            albumId = albumId,
                            album = "AutoDownloaded Show",
                            artist = "Host",
                            runtimeTicks = 12_000_000_000L,
                        ),
                )
            val musicRepository: MusicRepository =
                mockk(relaxed = true) {
                    coEvery { getCachedAlbumById(albumId) } returns null
                    coEvery { getCachedAlbumTracks(albumId) } returns cachedTracks
                    coEvery { getCachedArtistImageUrl(any()) } returns null
                }
            val podcastProgressTracker: PodcastProgressTracker =
                mockk(relaxed = true) { coEvery { isPodcastAlbumCached(albumId) } returns true }
            val offlineModeManager: OfflineModeManager =
                mockk(relaxed = true) {
                    every { isOffline } returns MutableStateFlow(true)
                    coEvery { isCurrentlyOffline() } returns true
                }

            val vm =
                MusicAlbumViewModel(
                    musicRepository = musicRepository,
                    downloadRepository =
                        mockk(relaxed = true) {
                            every { getAllDownloadsFlow() } returns flowOf(emptyList())
                        },
                    adminChangeBroadcaster =
                        mockk(relaxed = true) { every { changes } returns MutableSharedFlow() },
                    appDataRepository = mockk<AppDataRepository>(relaxed = true),
                    downloadPermissions =
                        mockk(relaxed = true) {
                            every { isAllowedByServer } returns MutableStateFlow(true)
                            every { isAllowedOnNetwork } returns MutableStateFlow(true)
                        },
                    itemStore = ItemStore(),
                    offlineModeManager = offlineModeManager,
                    networkMonitor =
                        mockk(relaxed = true) {
                            every { isNetworkAvailable } returns MutableStateFlow(false)
                        },
                    mediaRepository = mockk<MediaRepository>(relaxed = true),
                    podcastProgressTracker = podcastProgressTracker,
                    preferencesRepository =
                        mockk(relaxed = true) {
                            every { getMusicDownloadQualityFlow() } returns
                                flowOf(MusicQuality.ORIGINAL_BITRATE)
                        },
                    savedStateHandle = SavedStateHandle(mapOf("albumId" to albumId.toString())),
                )

            advanceUntilIdle()

            assertFalse(vm.uiState.value.isLoading)
            assertTrue(vm.uiState.value.isPodcast)
            assertEquals("AutoDownloaded Show", vm.uiState.value.album?.name)
            assertEquals(1, vm.uiState.value.tracks.size)
            coVerify(exactly = 0) { musicRepository.getAlbumByIdResult(any()) }
            coVerify(exactly = 0) { musicRepository.getAlbumTracks(any()) }
            coVerify(exactly = 0) { podcastProgressTracker.isPodcastAlbum(any()) }
        }

    @Test
    fun `undownloaded album in itemStore keeps loading state and surfaces network error on failure`() =
        runTest {
            val albumId = testUuid(640)
            val storeAlbum =
                testAlbum(id = albumId).copy(name = "Undownloaded Album", artistId = null)
            val itemStore = ItemStore().apply { put(storeAlbum) }
            val onlineAlbumDeferred =
                CompletableDeferred<com.makd.afinity.data.models.music.AfinityAlbum?>()
            val musicRepository: MusicRepository =
                mockk(relaxed = true) {
                    coEvery { getCachedAlbumById(albumId) } returns null
                    coEvery { getCachedAlbumTracks(albumId) } returns emptyList()
                    coEvery { getCachedArtistImageUrl(any()) } returns null
                    coEvery { getAlbumByIdResult(albumId) } coAnswers
                        {
                            Result.success(onlineAlbumDeferred.await())
                        }
                    coEvery { getAlbumTracks(albumId) } returns emptyList()
                }
            val offlineModeManager: OfflineModeManager =
                mockk(relaxed = true) {
                    every { isOffline } returns MutableStateFlow(false)
                    coEvery { isCurrentlyOffline() } returns false
                }

            val vm =
                MusicAlbumViewModel(
                    musicRepository = musicRepository,
                    downloadRepository =
                        mockk(relaxed = true) {
                            every { getAllDownloadsFlow() } returns flowOf(emptyList())
                        },
                    adminChangeBroadcaster =
                        mockk(relaxed = true) { every { changes } returns MutableSharedFlow() },
                    appDataRepository = mockk<AppDataRepository>(relaxed = true),
                    downloadPermissions =
                        mockk(relaxed = true) {
                            every { isAllowedByServer } returns MutableStateFlow(true)
                            every { isAllowedOnNetwork } returns MutableStateFlow(true)
                        },
                    itemStore = itemStore,
                    offlineModeManager = offlineModeManager,
                    networkMonitor =
                        mockk(relaxed = true) {
                            every { isNetworkAvailable } returns MutableStateFlow(true)
                        },
                    mediaRepository = mockk<MediaRepository>(relaxed = true),
                    podcastProgressTracker =
                        mockk(relaxed = true) {
                            coEvery { isPodcastAlbumCached(albumId) } returns false
                        },
                    preferencesRepository =
                        mockk(relaxed = true) {
                            every { getMusicDownloadQualityFlow() } returns
                                flowOf(MusicQuality.ORIGINAL_BITRATE)
                        },
                    savedStateHandle = SavedStateHandle(mapOf("albumId" to albumId.toString())),
                )

            testScheduler.runCurrent()
            assertTrue(vm.uiState.value.isLoading)

            onlineAlbumDeferred.completeExceptionally(RuntimeException("Network timeout"))
            advanceUntilIdle()

            assertFalse(vm.uiState.value.isLoading)
            assertTrue(vm.uiState.value.loadFailed)
        }

    @Test
    fun `online album tracks refresh stale ItemStore track title while preserving local assets`() =
        runTest {
            val albumId = testUuid(650)
            val epId = testUuid(651)
            val cachedTracks =
                listOf(
                    testTrack(id = epId)
                        .copy(
                            name = "raw_filename.mp3",
                            albumId = albumId,
                            album = "Podcast Show",
                            localFilePath = "/tmp/ep651.mp3",
                        ),
                )
            val onlineTracksDeferred =
                CompletableDeferred<List<com.makd.afinity.data.models.music.AfinityTrack>>()
            val musicRepository: MusicRepository =
                mockk(relaxed = true) {
                    coEvery { getCachedAlbumById(albumId) } returns
                        testAlbum(id = albumId, name = "Podcast Show")
                    coEvery { getCachedAlbumTracks(albumId) } returns cachedTracks
                    coEvery { getCachedArtistImageUrl(any()) } returns null
                    coEvery { getAlbumByIdResult(albumId) } returns
                        Result.success(testAlbum(id = albumId, name = "Podcast Show"))
                    coEvery { getAlbumTracks(albumId) } coAnswers { onlineTracksDeferred.await() }
                }
            val offlineModeManager: OfflineModeManager =
                mockk(relaxed = true) {
                    every { isOffline } returns MutableStateFlow(false)
                    coEvery { isCurrentlyOffline() } returns false
                }
            val itemStore = ItemStore()

            val vm =
                MusicAlbumViewModel(
                    musicRepository = musicRepository,
                    downloadRepository =
                        mockk(relaxed = true) {
                            every { getAllDownloadsFlow() } returns flowOf(emptyList())
                        },
                    adminChangeBroadcaster =
                        mockk(relaxed = true) { every { changes } returns MutableSharedFlow() },
                    appDataRepository = mockk<AppDataRepository>(relaxed = true),
                    downloadPermissions =
                        mockk(relaxed = true) {
                            every { isAllowedByServer } returns MutableStateFlow(true)
                            every { isAllowedOnNetwork } returns MutableStateFlow(true)
                        },
                    itemStore = itemStore,
                    offlineModeManager = offlineModeManager,
                    networkMonitor =
                        mockk(relaxed = true) {
                            every { isNetworkAvailable } returns MutableStateFlow(true)
                        },
                    mediaRepository = mockk<MediaRepository>(relaxed = true),
                    podcastProgressTracker =
                        mockk(relaxed = true) {
                            coEvery { isPodcastAlbumCached(albumId) } returns true
                            coEvery { isPodcastAlbum(albumId) } returns true
                        },
                    preferencesRepository =
                        mockk(relaxed = true) {
                            every { getMusicDownloadQualityFlow() } returns
                                flowOf(MusicQuality.ORIGINAL_BITRATE)
                        },
                    savedStateHandle = SavedStateHandle(mapOf("albumId" to albumId.toString())),
                )

            testScheduler.runCurrent()
            assertEquals("raw_filename.mp3", vm.uiState.value.tracks.single().name)

            onlineTracksDeferred.complete(
                listOf(
                    testTrack(id = epId)
                        .copy(
                            name = "Actual Album Track Title",
                            albumId = albumId,
                            album = "Podcast Show",
                        ),
                ),
            )
            advanceUntilIdle()

            assertEquals("Actual Album Track Title", vm.uiState.value.tracks.single().name)
            assertEquals("/tmp/ep651.mp3", vm.uiState.value.tracks.single().localFilePath)
            val stored = itemStore.getAs<com.makd.afinity.data.models.music.AfinityTrack>(epId)!!
            assertEquals("Actual Album Track Title", stored.name)
            assertEquals("/tmp/ep651.mp3", stored.localFilePath)
        }
}
