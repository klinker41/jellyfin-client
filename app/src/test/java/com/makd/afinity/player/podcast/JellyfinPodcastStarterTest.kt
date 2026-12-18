package com.makd.afinity.player.podcast

import android.app.Application
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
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
import com.makd.afinity.data.store.ItemStore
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
        val sessionFlow =
            MutableStateFlow<Session?>(Session(serverId, userId, "https://jf.example.com"))
        val sessionManager: SessionManager =
            mockk(relaxed = true) { every { currentSession } returns sessionFlow }
        val offlineModeManager: OfflineModeManager =
            mockk(relaxed = true) { coEvery { isCurrentlyOffline() } returns isOffline }
        val mediaRepository: MediaRepository =
            mockk(relaxed = true) {
                every { getBaseUrl() } returns "https://jf.example.com"
                coEvery { getItemResult(any(), any()) } returns Result.success(null)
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
        val jellyfinReporter = mockk<JellyfinAudiobookReporter>(relaxed = true)
        val player =
            spyk(
                AudiobookshelfPlayer(
                    context = context,
                    playbackManager = playbackManager,
                    sessionManager = sessionManager,
                    musicPlaybackManager = musicPlaybackManager,
                    castManager = dagger.Lazy { castManager },
                    jellyfinReporter = jellyfinReporter,
                    libraryPlaybackSpeedStore = speedStore,
                    continueListeningQueue = continueListeningQueue,
                    settings = AudiobookPlayerSettings(context),
                    imageUrlResolver =
                        mockk(relaxed = true) {
                            every { resolveNow(any()) } answers { firstArg() }
                        },
                ),
            ) {
                coEvery { getConnectedController() } returns null
            }

        val itemStore = ItemStore()

        val starter =
            JellyfinPodcastStarter(
                mediaRepository = mediaRepository,
                musicRepository = musicRepository,
                databaseRepository = databaseRepository,
                sessionManager = sessionManager,
                offlineModeManager = offlineModeManager,
                podcastProgressTracker = podcastProgressTracker,
                audiobookshelfPlayer = player,
                itemStore = itemStore,
                backgroundScope = scope.backgroundScope,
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

    @Test
    fun `online start for downloaded podcast with null album resolves synchronously from ItemStore without network`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val episodeId = testUuid(620)
            val albumId = testUuid(621)
            val audioFile = tempFolder.newFile("ep620.mp3")
            val sessionSlot = slot<JellyfinAudiobookSession>()
            every { h.player.loadJellyfinSession(capture(sessionSlot), any()) } answers {}

            h.itemStore.put(testAlbum(id = albumId, name = "In-Memory Show"))
            val storedTrack =
                testTrack(id = episodeId)
                    .copy(
                        name = "Ep From Store",
                        albumId = albumId,
                        album = null,
                        artist = null,
                        artists = emptyList(),
                        localFilePath = audioFile.absolutePath,
                    )
            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns storedTrack

            val result = h.starter.start(episodeId, startPosition = 0.0)
            assertTrue(result.isSuccess)
            assertEquals("In-Memory Show", sessionSlot.captured.author)
            coVerify(exactly = 0) { h.musicRepository.getAlbumById(any()) }
            coVerify(exactly = 0) { h.mediaRepository.getItemResult(any(), any()) }
        }

    @Test
    fun `online start for downloaded podcast with uncached album starts immediately then backfills DB and updates player`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val episodeId = testUuid(630)
            val albumId = testUuid(631)
            val audioFile = tempFolder.newFile("ep630.mp3")
            val controller =
                mockk<MediaController>(relaxed = true) {
                    every { isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) } returns true
                    every { mediaItemCount } returns 1
                    every { getMediaItemAt(0) } returns
                        MediaItem.Builder()
                            .setUri(audioFile.toUri().toString())
                            .setMediaId("0")
                            .setMediaMetadata(
                                MediaMetadata.Builder().setTitle("Ep 630").setArtist("").build(),
                            )
                            .build()
                }
            coEvery { h.player.getConnectedController() } returns controller
            every { h.player.activeController() } returns controller

            val storedTrack =
                testTrack(id = episodeId)
                    .copy(
                        name = "Ep 630",
                        albumId = albumId,
                        album = null,
                        artist = null,
                        artists = emptyList(),
                        localFilePath = audioFile.absolutePath,
                    )
            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns storedTrack

            val albumDeferred =
                CompletableDeferred<com.makd.afinity.data.models.music.AfinityAlbum?>()
            coEvery { h.musicRepository.getAlbumById(albumId) } coAnswers { albumDeferred.await() }

            // start() finishes immediately without waiting for albumDeferred
            val result = h.starter.start(episodeId, startPosition = 0.0)
            assertTrue(result.isSuccess)
            // Let prepareJellyfinSession finish reading speedStore and start background backfill up
            // to albumDeferred
            runCurrent()
            assertNotNull(h.playbackManager.playbackState.value.sessionId)
            assertNull(h.playbackManager.playbackState.value.displayAuthor)
            coVerify(exactly = 1) { h.musicRepository.getAlbumById(albumId) }

            val fetchedAlbum = testAlbum(id = albumId, name = "Behind the Portrait")
            albumDeferred.complete(fetchedAlbum)
            runCurrent()
            advanceUntilIdle()

            assertEquals("Behind the Portrait", h.playbackManager.playbackState.value.displayAuthor)
            assertEquals(
                "Behind the Portrait",
                h.itemStore.getAs<com.makd.afinity.data.models.music.AfinityAlbum>(albumId)?.name,
            )
            coVerify(exactly = 1) {
                h.databaseRepository.insertMusicAlbum(fetchedAlbum, h.serverId, h.userId.toString())
            }
            coVerify(exactly = 1) {
                h.databaseRepository.backfillMusicTrackAlbumName(
                    albumId,
                    h.serverId,
                    h.userId.toString(),
                    "Behind the Portrait",
                )
            }
            verify {
                controller.replaceMediaItem(
                    0,
                    match { it.mediaMetadata.artist?.toString() == "Behind the Portrait" },
                )
            }
        }

    @Test
    fun `updateSessionAuthor firing before prepareJellyfinSession still populates displayAuthor and MediaMetadata`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val podcastId = testUuid(640)
            val session =
                JellyfinAudiobookSession(
                    sessionId = "race-session",
                    bookId = podcastId.toString(),
                    title = "Race Episode",
                    author = null,
                    coverUrl = null,
                    tracks =
                        listOf(
                            com.makd.afinity.data.models.audiobook.AudioTrack(
                                index = 0,
                                startOffset = 0.0,
                                duration = 120.0,
                                title = "Race Episode",
                                contentUrl = "file:///race.mp3",
                            ),
                        ),
                    chapters = emptyList(),
                    partIds = listOf(podcastId),
                    partRuntimeTicks = listOf(1_200_000_000L),
                    libraryId = h.podcastLibId,
                    isPodcast = true,
                )

            h.player.updateSessionAuthor("race-session", "Early Resolved Show")
            val prepared = h.player.prepareJellyfinSession(session, startPosition = 0.0)

            assertEquals("Early Resolved Show", h.playbackManager.playbackState.value.displayAuthor)
            assertEquals(
                "Early Resolved Show",
                prepared.mediaItems.single().mediaMetadata.artist?.toString(),
            )
        }

    @Test
    fun `background show name backfill respects session switch, stale sessionId, offline, and self-albumId guards`() =
        runTest {
            // 1. Session switch during fetch skips Room and player updates
            val h = Harness(this, isOffline = false)
            val ep1 = testUuid(650)
            val album1 = testUuid(651)
            val file1 = tempFolder.newFile("ep650.mp3")
            val controller = mockk<MediaController>(relaxed = true)
            coEvery { h.player.getConnectedController() } returns controller
            every { h.player.activeController() } returns controller
            coEvery {
                h.databaseRepository.getMusicTrack(ep1, h.serverId, h.userId.toString())
            } returns
                testTrack(id = ep1)
                    .copy(
                        albumId = album1,
                        album = null,
                        artist = null,
                        artists = emptyList(),
                        localFilePath = file1.absolutePath,
                    )
            val deferred = CompletableDeferred<com.makd.afinity.data.models.music.AfinityAlbum?>()
            coEvery { h.musicRepository.getAlbumById(album1) } coAnswers { deferred.await() }

            h.starter.start(ep1, 0.0)
            runCurrent()
            h.sessionFlow.value = Session("srv-2", testUuid(2), "https://other.example.com")
            deferred.complete(testAlbum(id = album1, name = "Wrong Session Show"))
            advanceUntilIdle()

            coVerify(exactly = 0) { h.databaseRepository.insertMusicAlbum(any(), any(), any()) }
            coVerify(exactly = 0) {
                h.databaseRepository.backfillMusicTrackAlbumName(any(), any(), any(), any())
            }

            // 2. Stale sessionId does not overwrite a newer session's displayAuthor
            val h2 = Harness(this, isOffline = false)
            h2.playbackManager.setJellyfinSession(
                JellyfinAudiobookSession(
                    sessionId = "newer-session",
                    bookId = testUuid(652).toString(),
                    title = "New Ep",
                    author = "Current Show",
                    coverUrl = null,
                    tracks = emptyList(),
                    chapters = emptyList(),
                    partIds = listOf(testUuid(652)),
                    partRuntimeTicks = listOf(10_000_000_000L),
                    isPodcast = true,
                ),
            )
            h2.player.updateSessionAuthor("old-session", "Stale Show")
            assertEquals("Current Show", h2.playbackManager.playbackState.value.displayAuthor)

            // 3. albumId == track.id skips background fetch
            val epSelf = testUuid(653)
            val fileSelf = tempFolder.newFile("ep653.mp3")
            every { h2.player.loadJellyfinSession(any(), any()) } answers {}
            coEvery {
                h2.databaseRepository.getMusicTrack(epSelf, h2.serverId, h2.userId.toString())
            } returns
                testTrack(id = epSelf)
                    .copy(
                        albumId = epSelf,
                        album = null,
                        artist = null,
                        artists = emptyList(),
                        localFilePath = fileSelf.absolutePath,
                    )
            h2.starter.start(epSelf, 0.0)
            advanceUntilIdle()
            coVerify(exactly = 0) { h2.musicRepository.getAlbumById(any()) }

            // 4. Offline skips background fetch
            val hOffline = Harness(this, isOffline = true)
            val epOff = testUuid(654)
            val albumOff = testUuid(655)
            val fileOff = tempFolder.newFile("ep654.mp3")
            every { hOffline.player.loadJellyfinSession(any(), any()) } answers {}
            coEvery {
                hOffline.databaseRepository.getMusicTrack(
                    epOff,
                    hOffline.serverId,
                    hOffline.userId.toString(),
                )
            } returns
                testTrack(id = epOff)
                    .copy(
                        albumId = albumOff,
                        album = null,
                        artist = null,
                        artists = emptyList(),
                        localFilePath = fileOff.absolutePath,
                    )
            hOffline.starter.start(epOff, 0.0)
            advanceUntilIdle()
            coVerify(exactly = 0) { hOffline.musicRepository.getAlbumById(any()) }
        }

    @Test
    fun `prepareForResumption triggers background show-name backfill for downloaded episode with null album`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val episodeId = testUuid(660)
            val albumId = testUuid(661)
            val audioFile = tempFolder.newFile("ep660.mp3")
            val storedTrack =
                testTrack(id = episodeId)
                    .copy(
                        name = "Resumed Pod",
                        albumId = albumId,
                        album = null,
                        artist = null,
                        artists = emptyList(),
                        localFilePath = audioFile.absolutePath,
                    )
            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns storedTrack
            coEvery { h.musicRepository.getAlbumById(albumId) } returns
                testAlbum(id = albumId, name = "Resumed Show")

            val prepared = h.starter.prepareForResumption(episodeId.toString())
            assertNotNull(prepared)
            runCurrent()
            advanceUntilIdle()

            assertEquals("Resumed Show", h.playbackManager.playbackState.value.displayAuthor)
            coVerify(exactly = 1) {
                h.databaseRepository.backfillMusicTrackAlbumName(
                    albumId,
                    h.serverId,
                    h.userId.toString(),
                    "Resumed Show",
                )
            }
        }

    @Test
    fun `downloaded podcast with non-stale ItemStore title starts immediately with renamed title`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val episodeId = testUuid(670)
            val albumId = testUuid(671)
            val audioFile = tempFolder.newFile("ep670.mp3")
            val sessionSlot = slot<JellyfinAudiobookSession>()
            val startPosSlot = slot<Double>()
            every {
                h.player.loadJellyfinSession(capture(sessionSlot), capture(startPosSlot))
            } answers {}

            val staleRoomTrack =
                testTrack(id = episodeId)
                    .copy(
                        name = "20261213_raw_filename.mp3",
                        albumId = albumId,
                        album = "Local Show",
                        playbackPositionTicks = 300_000_000L,
                        localFilePath = audioFile.absolutePath,
                    )
            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns staleRoomTrack
            coEvery { h.databaseRepository.getUserData(h.userId, episodeId) } returns
                AfinityUserDataDto(
                    userId = h.userId,
                    itemId = episodeId,
                    serverId = h.serverId,
                    played = false,
                    favorite = false,
                    likes = false,
                    playbackPositionTicks = 900_000_000L,
                    toBeSynced = true,
                )
            h.itemStore.put(
                testTrack(id = episodeId)
                    .copy(
                        name = "Renamed Episode From Home",
                        albumId = albumId,
                        album = "Renamed Show",
                    ),
            )
            // Keep online refresh suspended to prove start() does not wait for network
            coEvery { h.mediaRepository.getItemResult(episodeId, any()) } coAnswers
                {
                    CompletableDeferred<Result<BaseItemDto?>>().await()
                }

            val result = h.starter.start(episodeId, startPosition = null)
            assertTrue(result.isSuccess)
            val session = sessionSlot.captured
            assertEquals("Renamed Episode From Home", session.title)
            assertEquals("Renamed Episode From Home", session.podcastTrack?.name)
            assertEquals("Renamed Show", session.author)
            assertEquals(listOf(audioFile.toUri().toString()), session.localUris)
            assertEquals(90.0, startPosSlot.captured, 0.001)
        }

    @Test
    fun `downloaded podcast with disk-cached ItemStore entry keeps Room title until online refresh completes`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val episodeId = testUuid(680)
            val albumId = testUuid(681)
            val audioFile = tempFolder.newFile("ep680.mp3")
            val sessionSlot = slot<JellyfinAudiobookSession>()
            every { h.player.loadJellyfinSession(capture(sessionSlot), any()) } answers {}

            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns
                testTrack(id = episodeId)
                    .copy(
                        name = "Room Title",
                        albumId = albumId,
                        album = "Room Show",
                        localFilePath = audioFile.absolutePath,
                    )
            h.itemStore.putCached(
                listOf(
                    testTrack(id = episodeId)
                        .copy(
                            name = "Stale Disk Cached Title",
                            albumId = albumId,
                            album = "Stale Cached Show",
                        ),
                ),
            )

            val result = h.starter.start(episodeId, startPosition = 0.0)
            assertTrue(result.isSuccess)
            assertEquals("Room Title", sessionSlot.captured.title)
            assertEquals("Room Show", sessionSlot.captured.author)
        }

    @Test
    fun `prepareForResumption overlays renamed fallbackTrack immediately`() = runTest {
        val h = Harness(this, isOffline = true)
        val episodeId = testUuid(690)
        val albumId = testUuid(691)
        val audioFile = tempFolder.newFile("ep690.mp3")

        coEvery {
            h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
        } returns
            testTrack(id = episodeId)
                .copy(
                    name = "20261213_raw_filename.mp3",
                    albumId = albumId,
                    album = "Old Show",
                    localFilePath = audioFile.absolutePath,
                )

        val fallback =
            testTrack(id = episodeId)
                .copy(
                    name = "Actual Queue Title",
                    albumId = albumId,
                    album = "Actual Queue Show",
                )
        val prepared =
            h.starter.prepareForResumption(episodeId.toString(), fallbackTrack = fallback)
        assertNotNull(prepared)
        assertEquals("Actual Queue Title", h.playbackManager.playbackState.value.displayTitle)
        assertEquals("Actual Queue Show", h.playbackManager.playbackState.value.displayAuthor)
        assertEquals(
            "Actual Queue Title",
            prepared!!.mediaItems.single().mediaMetadata.title?.toString(),
        )
    }

    @Test
    fun `prepareForResumption prefers non-stale ItemStore metadata over stale fallbackTrack`() =
        runTest {
            val h = Harness(this, isOffline = true)
            val episodeId = testUuid(695)
            val albumId = testUuid(696)
            val audioFile = tempFolder.newFile("ep695.mp3")

            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns
                testTrack(id = episodeId)
                    .copy(
                        name = "20261213_raw_filename.mp3",
                        albumId = albumId,
                        album = "Room Show",
                        localFilePath = audioFile.absolutePath,
                    )
            h.itemStore.put(
                testTrack(id = episodeId)
                    .copy(
                        name = "Refreshed Store Title",
                        albumId = albumId,
                        album = "Refreshed Store Show",
                    ),
            )

            val staleFallback =
                testTrack(id = episodeId)
                    .copy(
                        name = "Stale Queue Snapshot",
                        albumId = albumId,
                        album = "Stale Queue Show",
                        overview = "Queue Overview",
                    )
            val prepared =
                h.starter.prepareForResumption(episodeId.toString(), fallbackTrack = staleFallback)
            assertNotNull(prepared)
            assertEquals(
                "Refreshed Store Title",
                h.playbackManager.playbackState.value.displayTitle,
            )
            assertEquals(
                "Refreshed Store Show",
                h.playbackManager.playbackState.value.displayAuthor,
            )
            assertEquals(
                "Refreshed Store Title",
                prepared!!.mediaItems.single().mediaMetadata.title?.toString(),
            )
        }

    @Test
    fun `online start for downloaded podcast with stale Room title starts immediately then refreshes Room, ItemStore, player, and reporter`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val episodeId = testUuid(700)
            val albumId = testUuid(701)
            val audioFile = tempFolder.newFile("ep700.mp3")
            val controller =
                mockk<MediaController>(relaxed = true) {
                    every { isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) } returns true
                    every { mediaItemCount } returns 1
                    every { getMediaItemAt(0) } returns
                        MediaItem.Builder()
                            .setUri(audioFile.toUri().toString())
                            .setMediaId("0")
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle("20261213_raw_filename.mp3")
                                    .setArtist("Old Show")
                                    .build(),
                            )
                            .build()
                }
            coEvery { h.player.getConnectedController() } returns controller
            every { h.player.activeController() } returns controller

            val storedTrack =
                testTrack(id = episodeId)
                    .copy(
                        name = "20261213_raw_filename.mp3",
                        albumId = albumId,
                        album = "Old Show",
                        playbackPositionTicks = 100_000_000L,
                        localFilePath = audioFile.absolutePath,
                    )
            coEvery {
                h.databaseRepository.getMusicTrack(episodeId, h.serverId, h.userId.toString())
            } returns storedTrack

            val itemDeferred = CompletableDeferred<Result<BaseItemDto?>>()
            coEvery { h.mediaRepository.getItemResult(episodeId, any()) } coAnswers
                {
                    itemDeferred.await()
                }

            // start() finishes immediately without waiting for network
            val result = h.starter.start(episodeId, startPosition = null)
            assertTrue(result.isSuccess)
            runCurrent()
            assertEquals(
                "20261213_raw_filename.mp3",
                h.playbackManager.playbackState.value.displayTitle,
            )
            assertEquals("Old Show", h.playbackManager.playbackState.value.displayAuthor)

            // Simulate playback progressing locally before online metadata returns
            h.itemStore.put(
                storedTrack.copy(playbackPositionTicks = 450_000_000L),
            )

            val renamedDto =
                BaseItemDto(
                    id = episodeId,
                    type = BaseItemKind.AUDIO,
                    name = "Actual Renamed Episode",
                    albumId = albumId,
                    album = "Actual Renamed Show",
                    albumArtist = "Host Name",
                    indexNumber = 12,
                    parentIndexNumber = 1,
                    productionYear = 2026,
                    runTimeTicks = 36_000_000_000L,
                )
            itemDeferred.complete(Result.success(renamedDto))
            runCurrent()
            advanceUntilIdle()

            assertEquals(
                "Actual Renamed Episode",
                h.playbackManager.playbackState.value.displayTitle,
            )
            assertEquals(
                "Actual Renamed Show",
                h.playbackManager.playbackState.value.displayAuthor,
            )
            val storeTrack =
                h.itemStore.getAs<com.makd.afinity.data.models.music.AfinityTrack>(episodeId)!!
            assertEquals("Actual Renamed Episode", storeTrack.name)
            assertEquals("Actual Renamed Show", storeTrack.album)
            assertEquals(450_000_000L, storeTrack.playbackPositionTicks)
            assertEquals(audioFile.absolutePath, storeTrack.localFilePath)

            coVerify(exactly = 1) {
                h.databaseRepository.updateMusicTrackMetadata(
                    id = episodeId,
                    serverId = h.serverId,
                    userId = h.userId.toString(),
                    name = "Actual Renamed Episode",
                    albumName = "Actual Renamed Show",
                    artist = "Host Name",
                    indexNumber = 12,
                    discNumber = 1,
                    productionYear = 2026,
                    runtimeTicks = 36_000_000_000L,
                )
            }
            coVerify(exactly = 1) {
                h.databaseRepository.updateDownloadMetadata(
                    itemId = episodeId,
                    serverId = h.serverId,
                    userId = h.userId,
                    itemName = "Actual Renamed Episode",
                    seriesName = "Actual Renamed Show",
                )
            }
            verify {
                controller.replaceMediaItem(
                    0,
                    match {
                        it.mediaMetadata.title?.toString() == "Actual Renamed Episode" &&
                            it.mediaMetadata.artist?.toString() == "Actual Renamed Show"
                    },
                )
            }
            val sessionId = h.playbackManager.playbackState.value.sessionId!!
            verify {
                h.jellyfinReporter.updatePodcastTrackMetadata(
                    sessionId,
                    "Actual Renamed Episode",
                    "Actual Renamed Show",
                )
            }
        }

    @Test
    fun `updateSessionMetadata firing before prepareJellyfinSession updates display, MediaMetadata, and reporter track`() =
        runTest {
            val h = Harness(this, isOffline = false)
            val podcastId = testUuid(710)
            val initialTrack =
                testTrack(id = podcastId)
                    .copy(
                        name = "raw_file.mp3",
                        album = "Old Show",
                    )
            val session =
                JellyfinAudiobookSession(
                    sessionId = "race-meta-session",
                    bookId = podcastId.toString(),
                    title = "raw_file.mp3",
                    author = "Old Show",
                    coverUrl = null,
                    tracks =
                        listOf(
                            com.makd.afinity.data.models.audiobook.AudioTrack(
                                index = 0,
                                startOffset = 0.0,
                                duration = 120.0,
                                title = "raw_file.mp3",
                                contentUrl = "file:///race_meta.mp3",
                            ),
                        ),
                    chapters = emptyList(),
                    partIds = listOf(podcastId),
                    partRuntimeTicks = listOf(1_200_000_000L),
                    libraryId = h.podcastLibId,
                    isPodcast = true,
                    podcastTrack = initialTrack,
                )

            h.player.updateSessionMetadata(
                "race-meta-session",
                title = "Early Renamed Episode",
                author = "Early Renamed Show",
            )
            val prepared = h.player.prepareJellyfinSession(session, startPosition = 0.0)

            assertEquals(
                "Early Renamed Episode",
                h.playbackManager.playbackState.value.displayTitle,
            )
            assertEquals("Early Renamed Show", h.playbackManager.playbackState.value.displayAuthor)
            assertEquals(
                "Early Renamed Episode",
                prepared.mediaItems.single().mediaMetadata.title?.toString(),
            )
            assertEquals(
                "Early Renamed Show",
                prepared.mediaItems.single().mediaMetadata.artist?.toString(),
            )
            verify {
                h.jellyfinReporter.begin(
                    match {
                        val track = it.podcastTrack
                        it.sessionId == "race-meta-session" &&
                            it.title == "Early Renamed Episode" &&
                            it.author == "Early Renamed Show" &&
                            track != null &&
                            track.name == "Early Renamed Episode" &&
                            track.album == "Early Renamed Show"
                    },
                    0,
                )
            }
        }

    @Test
    fun `background full metadata refresh respects session switch, stale sessionId, and offline guards`() =
        runTest {
            // 1. Session switch during getItemResult skips Room, ItemStore, and player updates
            val h = Harness(this, isOffline = false)
            val ep1 = testUuid(720)
            val album1 = testUuid(721)
            val file1 = tempFolder.newFile("ep720.mp3")
            val controller = mockk<MediaController>(relaxed = true)
            coEvery { h.player.getConnectedController() } returns controller
            every { h.player.activeController() } returns controller
            coEvery {
                h.databaseRepository.getMusicTrack(ep1, h.serverId, h.userId.toString())
            } returns
                testTrack(id = ep1)
                    .copy(
                        name = "raw_720.mp3",
                        albumId = album1,
                        album = "Old Show",
                        localFilePath = file1.absolutePath,
                    )
            val deferred = CompletableDeferred<Result<BaseItemDto?>>()
            coEvery { h.mediaRepository.getItemResult(ep1, any()) } coAnswers { deferred.await() }

            h.starter.start(ep1, 0.0)
            runCurrent()
            h.sessionFlow.value = Session("srv-2", testUuid(2), "https://other.example.com")
            deferred.complete(
                Result.success(
                    BaseItemDto(
                        id = ep1,
                        type = BaseItemKind.AUDIO,
                        name = "Wrong Session Title",
                        albumId = album1,
                        album = "Wrong Session Show",
                    ),
                ),
            )
            advanceUntilIdle()

            coVerify(exactly = 0) {
                h.databaseRepository.updateMusicTrackMetadata(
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
            }
            coVerify(exactly = 0) {
                h.databaseRepository.updateDownloadMetadata(any(), any(), any(), any(), any())
            }
            assertNull(h.itemStore.get(ep1))

            // 2. Stale sessionId does not overwrite newer session displayTitle or displayAuthor
            val h2 = Harness(this, isOffline = false)
            h2.playbackManager.setJellyfinSession(
                JellyfinAudiobookSession(
                    sessionId = "current-session",
                    bookId = testUuid(722).toString(),
                    title = "Current Title",
                    author = "Current Show",
                    coverUrl = null,
                    tracks = emptyList(),
                    chapters = emptyList(),
                    partIds = listOf(testUuid(722)),
                    partRuntimeTicks = listOf(10_000_000_000L),
                    isPodcast = true,
                ),
            )
            h2.player.updateSessionMetadata(
                "old-session",
                title = "Stale Title",
                author = "Stale Show",
            )
            assertEquals("Current Title", h2.playbackManager.playbackState.value.displayTitle)
            assertEquals("Current Show", h2.playbackManager.playbackState.value.displayAuthor)

            // 3. Offline skips background getItemResult fetch
            val hOffline = Harness(this, isOffline = true)
            val epOff = testUuid(723)
            val fileOff = tempFolder.newFile("ep723.mp3")
            every { hOffline.player.loadJellyfinSession(any(), any()) } answers {}
            coEvery {
                hOffline.databaseRepository.getMusicTrack(
                    epOff,
                    hOffline.serverId,
                    hOffline.userId.toString(),
                )
            } returns
                testTrack(id = epOff)
                    .copy(
                        name = "raw_offline.mp3",
                        album = "Offline Show",
                        localFilePath = fileOff.absolutePath,
                    )
            hOffline.starter.start(epOff, 0.0)
            advanceUntilIdle()
            coVerify(exactly = 0) { hOffline.mediaRepository.getItemResult(any(), any()) }
        }
}
