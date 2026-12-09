package com.makd.afinity.player.podcast

import android.app.Application
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.test.core.app.ApplicationProvider
import com.makd.afinity.cast.CastManager
import com.makd.afinity.cast.CastSessionState
import com.makd.afinity.data.database.entities.DownloadDto
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.player.ContinueListeningQueue
import com.makd.afinity.player.LibraryPlaybackSpeedStore
import com.makd.afinity.player.audiobook.JellyfinAudiobookReporter
import com.makd.afinity.player.audiobookshelf.AudiobookPlayerSettings
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlaybackManager
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.audiobookshelf.JellyfinAudiobookSession
import com.makd.afinity.player.music.MusicPlaybackManager
import com.makd.afinity.player.music.PodcastProgressTracker
import com.makd.afinity.player.music.PodcastTrackInfo
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testAlbum
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testTrack
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class JellyfinPodcastStarterTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()

    private inner class Harness(scope: TestScope, isOffline: Boolean = false) {
        val userId = testUuid(1)
        val serverId = "srv-1"
        val podcastLibId = testUuid(10)
        val audiobookLibId = testUuid(11)
        val context: Context = ApplicationProvider.getApplicationContext()
        val dataStore =
            PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
                tempFolder.newFolder().resolve("podcast_starter.preferences_pb")
            }
        val speedStore = LibraryPlaybackSpeedStore(dataStore, scope.backgroundScope)
        val playbackManager = AudiobookshelfPlaybackManager()
        val musicPlaybackManager: MusicPlaybackManager = mockk(relaxed = true)
        val castManager: CastManager =
            mockk(relaxed = true) {
                every { castState } returns MutableStateFlow(CastSessionState())
            }
        val sessionManager: SessionManager =
            mockk(relaxed = true) {
                every { currentSession } returns
                    MutableStateFlow(Session(serverId, userId, "https://jf.example.com"))
            }
        val offlineModeManager: OfflineModeManager =
            mockk(relaxed = true) { coEvery { isCurrentlyOffline() } returns isOffline }
        val mediaRepository: MediaRepository =
            mockk(relaxed = true) {
                every { getBaseUrl() } returns "https://jf.example.com"
                every { libraries } returns
                    MutableStateFlow(
                        listOf(
                            testCollection(
                                id = podcastLibId,
                                name = "Podcasts",
                                type = CollectionType.Music,
                            ),
                            testCollection(
                                id = audiobookLibId,
                                name = "Audiobooks",
                                type = CollectionType.Books,
                            ),
                        ),
                    )
            }
        val musicRepository: MusicRepository =
            mockk(relaxed = true) { coEvery { getAlbumById(any()) } returns null }
        val databaseRepository: DatabaseRepository =
            mockk(relaxed = true) {
                coEvery { getMusicTrack(any(), any(), any()) } returns null
                coEvery { getMusicAlbum(any(), any(), any()) } returns null
                coEvery { getDownloadByItemId(any()) } returns null
                coEvery { getUserData(any(), any()) } returns null
            }
        val podcastProgressTracker: PodcastProgressTracker =
            mockk(relaxed = true) {
                coEvery { resolvePodcastTrack(any()) } returns
                    PodcastTrackInfo.Podcast(podcastLibId)
            }
        val continueListeningQueue = ContinueListeningQueue()
        val player =
            spyk(
                AudiobookshelfPlayer(
                    context = context,
                    playbackManager = playbackManager,
                    sessionManager = sessionManager,
                    musicPlaybackManager = musicPlaybackManager,
                    castManager = dagger.Lazy { castManager },
                    jellyfinReporter = mockk<JellyfinAudiobookReporter>(relaxed = true),
                    libraryPlaybackSpeedStore = speedStore,
                    continueListeningQueue = continueListeningQueue,
                    settings = AudiobookPlayerSettings(context),
                ),
            ) {
                coEvery { getConnectedController() } returns null
            }

        val starter =
            JellyfinPodcastStarter(
                mediaRepository = mediaRepository,
                musicRepository = musicRepository,
                databaseRepository = databaseRepository,
                sessionManager = sessionManager,
                offlineModeManager = offlineModeManager,
                podcastProgressTracker = podcastProgressTracker,
                audiobookshelfPlayer = player,
            )
    }

    @Test
    fun `start populates podcast session with album subtitle, resume position, and podcast library speed`() =
        runTest {
            val h = Harness(this)
            val episodeId = testUuid(100)
            val albumId = testUuid(200)
            h.speedStore.setSpeed(
                LibraryPlaybackSpeedStore.jellyfinPodcastKey(h.podcastLibId),
                1.5f,
            )
            every { h.player.loadJellyfinSession(any(), any()) } answers {}

            coEvery { h.mediaRepository.getItemResult(episodeId, any()) } returns
                Result.success(
                    BaseItemDto(
                        id = episodeId,
                        type = BaseItemKind.AUDIO,
                        name = "Discussing The Two Towers - Chapter 12",
                        albumId = albumId,
                        album = "To the Cracks of Doom",
                        container = "mp3",
                        runTimeTicks = 36_000_000_000L,
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 9_710_000_000L,
                                playCount = 0,
                                isFavorite = false,
                                played = false,
                                key = episodeId.toString(),
                                itemId = episodeId,
                            ),
                    ),
                )

            val sessionSlot = slot<JellyfinAudiobookSession>()
            val startPosSlot = slot<Double>()
            every {
                h.player.loadJellyfinSession(capture(sessionSlot), capture(startPosSlot))
            } answers {}

            val result = h.starter.start(episodeId, startPosition = null)
            assertTrue(result.isSuccess)
            val session = sessionSlot.captured
            assertTrue(session.isPodcast)
            assertNotNull(session.podcastTrack)
            assertEquals("Discussing The Two Towers - Chapter 12", session.title)
            assertEquals("To the Cracks of Doom", session.author)
            assertEquals("To the Cracks of Doom", session.podcastTrack?.album)
            assertEquals(h.podcastLibId, session.libraryId)
            assertEquals("audio/mpeg", session.tracks.single().mimeType)
            assertEquals(971.0, startPosSlot.captured, 0.001)

            // Played episode starts from 0.0 when startPosition is null
            val playedId = testUuid(101)
            coEvery { h.mediaRepository.getItemResult(playedId, any()) } returns
                Result.success(
                    BaseItemDto(
                        id = playedId,
                        type = BaseItemKind.AUDIO,
                        name = "Played Episode",
                        album = "Show",
                        runTimeTicks = 10_000_000_000L,
                        userData =
                            UserItemDataDto(
                                playbackPositionTicks = 5_000_000_000L,
                                playCount = 1,
                                isFavorite = false,
                                played = true,
                                key = playedId.toString(),
                                itemId = playedId,
                            ),
                    ),
                )
            h.starter.start(playedId, startPosition = null)
            assertEquals(0.0, startPosSlot.captured, 0.001)
        }

    @Test
    fun `start resolves missing album name from DB, download record, online album, and artist fallback`() =
        runTest {
            val h = Harness(this)
            val sessionSlot = slot<JellyfinAudiobookSession>()
            every { h.player.loadJellyfinSession(capture(sessionSlot), any()) } answers {}

            // 1. Local DB MusicAlbum
            val epDb = testUuid(110)
            val albumDb = testUuid(210)
            coEvery { h.mediaRepository.getItemResult(epDb, any()) } returns
                Result.success(
                    BaseItemDto(
                        id = epDb,
                        type = BaseItemKind.AUDIO,
                        name = "Ep DB",
                        albumId = albumDb,
                        album = null,
                    ),
                )
            coEvery {
                h.databaseRepository.getMusicAlbum(albumDb, h.serverId, h.userId.toString())
            } returns testAlbum(id = albumDb, name = "DB Show Name")
            h.starter.start(epDb, 0.0)
            assertEquals("DB Show Name", sessionSlot.captured.author)

            // 2. Download record seriesName
            val epDl = testUuid(111)
            coEvery { h.mediaRepository.getItemResult(epDl, any()) } returns
                Result.success(
                    BaseItemDto(
                        id = epDl,
                        type = BaseItemKind.AUDIO,
                        name = "Ep DL",
                        album = null,
                    ),
                )
            coEvery { h.databaseRepository.getDownloadByItemId(epDl) } returns
                DownloadDto(
                    id = testUuid(901),
                    itemId = epDl,
                    itemName = "Ep DL",
                    itemType = "Audio",
                    sourceId = "s1",
                    sourceName = "s1",
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesDownloaded = 10L,
                    totalBytes = 10L,
                    filePath = null,
                    error = null,
                    createdAt = 0L,
                    updatedAt = 0L,
                    serverId = h.serverId,
                    userId = h.userId,
                    imageUrl = null,
                    seriesImageUrl = null,
                    seriesName = "Downloaded Show",
                    seasonNumber = null,
                    episodeNumber = null,
                    releaseYear = null,
                    runtimeTicks = null,
                )
            h.starter.start(epDl, 0.0)
            assertEquals("Downloaded Show", sessionSlot.captured.author)

            // 3. Online getAlbumById using parentId fallback
            val epOnline = testUuid(112)
            val parentAlbum = testUuid(212)
            coEvery { h.mediaRepository.getItemResult(epOnline, any()) } returns
                Result.success(
                    BaseItemDto(
                        id = epOnline,
                        type = BaseItemKind.AUDIO,
                        name = "Ep Online",
                        parentId = parentAlbum,
                        album = null,
                    ),
                )
            coEvery { h.musicRepository.getAlbumById(parentAlbum) } returns
                testAlbum(id = parentAlbum, name = "Online Show")
            h.starter.start(epOnline, 0.0)
            assertEquals("Online Show", sessionSlot.captured.author)

            // 4. Artist fallback
            val epArtist = testUuid(113)
            coEvery { h.mediaRepository.getItemResult(epArtist, any()) } returns
                Result.success(
                    BaseItemDto(
                        id = epArtist,
                        type = BaseItemKind.AUDIO,
                        name = "Ep Artist",
                        album = null,
                        albumArtist = "Podcast Host",
                    ),
                )
            h.starter.start(epArtist, 0.0)
            assertEquals("Podcast Host", sessionSlot.captured.author)
        }

    @Test
    fun `offline start resolves downloaded file URI and overlays pending toBeSynced progress`() =
        runTest {
            val h = Harness(this, isOffline = true)
            val episodeId = testUuid(120)
            val audioFile = tempFolder.newFile("ep120.mp3")
            val sessionSlot = slot<JellyfinAudiobookSession>()
            val startPosSlot = slot<Double>()
            every {
                h.player.loadJellyfinSession(capture(sessionSlot), capture(startPosSlot))
            } answers {}

            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns null
            coEvery { h.databaseRepository.getDownloadByItemId(episodeId) } returns
                DownloadDto(
                    id = testUuid(902),
                    itemId = episodeId,
                    itemName = "Offline Ep",
                    itemType = "Audio",
                    sourceId = "s1",
                    sourceName = "s1",
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesDownloaded = 100L,
                    totalBytes = 100L,
                    filePath = audioFile.absolutePath,
                    error = null,
                    createdAt = 0L,
                    updatedAt = 0L,
                    serverId = h.serverId,
                    userId = h.userId,
                    imageUrl = null,
                    seriesImageUrl = null,
                    seriesName = "Offline Podcast",
                    seasonNumber = null,
                    episodeNumber = null,
                    releaseYear = null,
                    runtimeTicks = 12_000_000_000L,
                )
            coEvery { h.databaseRepository.getUserData(h.userId, episodeId) } returns
                AfinityUserDataDto(
                    userId = h.userId,
                    itemId = episodeId,
                    serverId = h.serverId,
                    played = false,
                    favorite = false,
                    likes = false,
                    playbackPositionTicks = 4_200_000_000L,
                    toBeSynced = true,
                )

            val result = h.starter.start(episodeId, startPosition = null)
            assertTrue(result.isSuccess)
            val session = sessionSlot.captured
            assertEquals("Offline Podcast", session.author)
            assertEquals(listOf(audioFile.toUri().toString()), session.localUris)
            assertEquals(420.0, startPosSlot.captured, 0.001)
        }

    @Test
    fun `prepareForResumption uses fallbackTrack, rejects invalid UUID, and loads podcast speed independently`() =
        runTest {
            val h = Harness(this, isOffline = true)
            assertNull(h.starter.prepareForResumption("not-a-uuid"))

            val bookId = testUuid(300)
            val podcastId = testUuid(301)
            h.speedStore.setSpeed(
                LibraryPlaybackSpeedStore.jellyfinAudiobookKey(h.audiobookLibId),
                1.25f,
            )
            h.speedStore.setSpeed(
                LibraryPlaybackSpeedStore.jellyfinPodcastKey(h.podcastLibId),
                1.75f,
            )

            // Active audiobook session first
            h.playbackManager.setJellyfinSession(
                JellyfinAudiobookSession(
                    sessionId = "abs-1",
                    bookId = bookId.toString(),
                    title = "Book",
                    author = "Author",
                    coverUrl = null,
                    tracks = emptyList(),
                    chapters = emptyList(),
                    partIds = listOf(bookId),
                    partRuntimeTicks = listOf(10_000_000_000L),
                    libraryId = h.audiobookLibId,
                    isPodcast = false,
                ),
                librarySpeedKey = LibraryPlaybackSpeedStore.jellyfinAudiobookKey(h.audiobookLibId),
                playbackSpeed = 1.25f,
            )

            val fallback =
                testTrack(id = podcastId)
                    .copy(
                        name = "Fallback Podcast Ep",
                        album = "Fallback Show",
                        playbackPositionTicks = 300_000_000L,
                    )
            val prepared =
                h.starter.prepareForResumption(podcastId.toString(), fallbackTrack = fallback)
            assertNotNull(prepared)
            assertEquals(1.75f, prepared!!.playbackSpeed, 0.001f)
            assertEquals(1.75f, h.playbackManager.playbackState.value.playbackSpeed, 0.001f)
            assertTrue(h.playbackManager.playbackState.value.isPodcast)
            assertEquals("Fallback Show", h.playbackManager.playbackState.value.displayAuthor)
            assertEquals(30_000L, prepared.startPositionMs)
        }

    @Test
    fun `switching from audiobook to podcast via loadJellyfinSession preserves non-null sessionId during transition`() =
        runTest {
            val h = Harness(this)
            val bookId = testUuid(400)
            val podcastId = testUuid(401)
            h.speedStore.setSpeed(
                LibraryPlaybackSpeedStore.jellyfinPodcastKey(h.podcastLibId),
                1.5f,
            )

            val controllerDeferred = CompletableDeferred<MediaController?>()
            coEvery { h.player.getConnectedController() } coAnswers { controllerDeferred.await() }

            h.playbackManager.setJellyfinSession(
                JellyfinAudiobookSession(
                    sessionId = "book-session",
                    bookId = bookId.toString(),
                    title = "Book",
                    author = "Author",
                    coverUrl = null,
                    tracks = emptyList(),
                    chapters = emptyList(),
                    partIds = listOf(bookId),
                    partRuntimeTicks = listOf(10_000_000_000L),
                    libraryId = h.audiobookLibId,
                ),
            )
            val podcastTrack = testTrack(id = podcastId).copy(album = "Pod Show")
            val nextBookId = testUuid(402)
            h.continueListeningQueue.startFromItems(
                listOf(
                    com.makd.afinity.player.ContinueListeningQueueItem.Audiobook(bookId = bookId),
                    com.makd.afinity.player.ContinueListeningQueueItem.PodcastEpisode(podcastTrack),
                    com.makd.afinity.player.ContinueListeningQueueItem.Audiobook(
                        bookId = nextBookId,
                    ),
                ),
                clickedIndex = 0,
            )
            // Advance queue from audiobook -> podcast so activeItem matches the incoming podcast.
            assertNotNull(h.continueListeningQueue.consumeNextForAudiobook(bookId.toString()))

            val seenSessionIds = mutableListOf<String?>()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    h.playbackManager.playbackState
                        .map { it.sessionId }
                        .distinctUntilChanged()
                        .collect { seenSessionIds += it }
                }

            val podcastSession =
                JellyfinAudiobookSession(
                    sessionId = "pod-session",
                    bookId = podcastId.toString(),
                    title = podcastTrack.name,
                    author = "Pod Show",
                    coverUrl = null,
                    tracks = emptyList(),
                    chapters = emptyList(),
                    partIds = listOf(podcastId),
                    partRuntimeTicks = listOf(podcastTrack.runtimeTicks),
                    libraryId = h.podcastLibId,
                    isPodcast = true,
                    podcastTrack = podcastTrack,
                )

            h.player.loadJellyfinSession(podcastSession, startPosition = 0.0)

            // While controller connection is still pending, closeSession(clearState = false) kept
            // the previous sessionId intact instead of flashing null.
            verify(exactly = 1) {
                h.player.closeSession(stopService = false, isEnded = false, clearState = false)
            }
            assertEquals("book-session", h.playbackManager.playbackState.value.sessionId)

            controllerDeferred.complete(mockk(relaxed = true))

            assertEquals("pod-session", h.playbackManager.playbackState.value.sessionId)
            assertEquals(listOf("book-session", "pod-session"), seenSessionIds)
            assertTrue(h.playbackManager.playbackState.value.isPodcast)
            assertEquals("Pod Show", h.playbackManager.playbackState.value.displayAuthor)
            assertEquals(1.5f, h.playbackManager.playbackState.value.playbackSpeed, 0.001f)
            assertEquals(
                listOf(nextBookId),
                h.continueListeningQueue.upcomingItems.value.map { it.itemId },
            )
            collectJob.cancel()

            // When controller connection fails, loadJellyfinSession cleans up the session state.
            coEvery { h.player.getConnectedController() } returns null
            h.player.loadJellyfinSession(
                podcastSession.copy(sessionId = "pod-fail"),
                startPosition = 0.0,
            )
            assertNull(h.playbackManager.playbackState.value.sessionId)
        }

    @Test
    fun `online start for downloaded podcast plays locally without network calls`() = runTest {
        val h = Harness(this, isOffline = false)
        val episodeId = testUuid(600)
        val albumId = testUuid(601)
        val audioFile = tempFolder.newFile("ep600.m4a")
        val sessionSlot = slot<JellyfinAudiobookSession>()
        val startPosSlot = slot<Double>()
        every {
            h.player.loadJellyfinSession(capture(sessionSlot), capture(startPosSlot))
        } answers {}

        val storedTrack =
            testTrack(id = episodeId)
                .copy(
                    name = "Instant Local Podcast",
                    albumId = albumId,
                    album = "Local Show",
                    playbackPositionTicks = 600_000_000L,
                    runtimeTicks = 36_000_000_000L,
                    localFilePath = audioFile.absolutePath,
                )
        coEvery {
            h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
        } returns storedTrack

        val result = h.starter.start(episodeId, startPosition = null)
        assertTrue(result.isSuccess)
        val session = sessionSlot.captured
        assertEquals(listOf(audioFile.toUri().toString()), session.localUris)
        assertEquals("audio/mp4", session.tracks.single().mimeType)
        assertEquals("m4a", session.tracks.single().codec)
        assertEquals(h.podcastLibId, session.libraryId)
        assertEquals(60.0, startPosSlot.captured, 0.001)

        coVerify(exactly = 0) { h.mediaRepository.getItemResult(any(), any()) }
        coVerify(exactly = 0) { h.musicRepository.getAlbumById(any()) }
        coVerify(exactly = 0) { h.podcastProgressTracker.resolvePodcastTrack(any(), any()) }
    }

    @Test
    fun `online start for downloaded podcast with multiple podcast libraries disallows tracker network fetch`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val secondPodcastLibId = testUuid(12)
            val episodeId = testUuid(610)
            val albumId = testUuid(611)
            val audioFile = tempFolder.newFile("ep610.mp3")
            every { h.mediaRepository.libraries } returns
                MutableStateFlow(
                    listOf(
                        testCollection(
                            id = h.podcastLibId,
                            name = "Podcasts",
                            type = CollectionType.Music,
                        ),
                        testCollection(
                            id = secondPodcastLibId,
                            name = "Tech Podcasts",
                            type = CollectionType.Music,
                        ),
                    ),
                )
            coEvery {
                h.podcastProgressTracker.resolvePodcastTrack(any(), allowNetwork = false)
            } returns PodcastTrackInfo.Podcast(secondPodcastLibId)
            val sessionSlot = slot<JellyfinAudiobookSession>()
            every { h.player.loadJellyfinSession(capture(sessionSlot), any()) } answers {}

            val storedTrack =
                testTrack(id = episodeId)
                    .copy(
                        albumId = albumId,
                        album = "Tech Show",
                        localFilePath = audioFile.absolutePath,
                    )
            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns storedTrack

            val result = h.starter.start(episodeId, startPosition = 0.0)
            assertTrue(result.isSuccess)
            assertEquals(secondPodcastLibId, sessionSlot.captured.libraryId)
            coVerify(exactly = 1) {
                h.podcastProgressTracker.resolvePodcastTrack(any(), allowNetwork = false)
            }
            coVerify(exactly = 0) {
                h.podcastProgressTracker.resolvePodcastTrack(any(), allowNetwork = true)
            }
            coVerify(exactly = 0) { h.mediaRepository.getItemResult(any(), any()) }
        }
}
