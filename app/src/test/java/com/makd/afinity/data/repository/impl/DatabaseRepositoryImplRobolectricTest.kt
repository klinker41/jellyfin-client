package com.makd.afinity.data.repository.impl

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.makd.afinity.data.database.AfinityDatabase
import com.makd.afinity.data.database.entities.DownloadDto
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.media.AfinitySegment
import com.makd.afinity.data.models.media.AfinitySegmentType
import com.makd.afinity.data.models.server.Server
import com.makd.afinity.data.models.server.ServerAddress
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.models.user.User
import com.makd.afinity.testutil.TestMediaFixtures.testAlbum
import com.makd.afinity.testutil.TestMediaFixtures.testEpisode
import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testSeason
import com.makd.afinity.testutil.TestMediaFixtures.testShow
import com.makd.afinity.testutil.TestMediaFixtures.testSource
import com.makd.afinity.testutil.TestMediaFixtures.testStream
import com.makd.afinity.testutil.TestMediaFixtures.testTrack
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.every
import io.mockk.mockk
import javax.inject.Provider
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.MediaStreamType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class DatabaseRepositoryImplRobolectricTest {

    private lateinit var db: AfinityDatabase
    private lateinit var sessionFlow: MutableStateFlow<Session?>
    private lateinit var repo: DatabaseRepositoryImpl

    private val userId = testUuid(1)
    private val otherUserId = testUuid(2)
    private val serverId = "srv-1"
    private val otherServerId = "srv-2"

    @Before
    fun setUp() {
        db =
            Room.inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AfinityDatabase::class.java,
                )
                .allowMainThreadQueries()
                .build()
        sessionFlow = MutableStateFlow(Session(serverId, userId, "https://jf1.example.com"))
        val sessionManager: SessionManager =
            mockk(relaxed = true) { every { currentSession } returns sessionFlow }

        repo =
            DatabaseRepositoryImpl(
                sessionManagerProvider = Provider { sessionManager },
                serverDao = db.serverDao(),
                serverAddressDao = db.serverAddressDao(),
                userDao = db.userDao(),
                movieDao = db.movieDao(),
                showDao = db.showDao(),
                seasonDao = db.seasonDao(),
                episodeDao = db.episodeDao(),
                sourceDao = db.sourceDao(),
                mediaStreamDao = db.mediaStreamDao(),
                userDataDao = db.userDataDao(),
                serverDatabaseDao = db.serverDatabaseDao(),
                musicTrackDao = db.musicTrackDao(),
                musicAlbumDao = db.musicAlbumDao(),
                musicLyricsDao = db.musicLyricsDao(),
                offlinePlayDao = db.offlinePlayDao(),
                videoDao = db.videoDao(),
                bookDao = db.bookDao(),
            )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedServersAndUsers() {
        repo.insertServer(Server(serverId, "Primary", "10.10.3", "https://jf1.example.com"))
        repo.insertServer(Server(otherServerId, "Backup", "10.10.3", "https://jf2.example.com"))
        repo.insertServerAddress(ServerAddress(testUuid(90), serverId, "https://jf1.example.com"))
        repo.insertUser(User(userId, "Alex", serverId, accessToken = "tok-1", isAdmin = true))
        repo.insertUser(User(otherUserId, "Sam", otherServerId, accessToken = "tok-2"))
    }

    @Test
    fun `server, show hierarchy, sources, streams, and segments persist cleanly`() =
        runTest(timeout = 30.seconds) {
            seedServersAndUsers()

            val showId = testUuid(10)
            val seasonId = testUuid(11)
            val epId = testUuid(12)
            val show = testShow(showId, "Severance")
            val season = testSeason(seasonId, seriesId = showId, name = "Season 1", indexNumber = 1)
            val source =
                testSource(
                    id = "src-ep-1",
                    mediaStreams =
                        listOf(
                            testStream(0, MediaStreamType.VIDEO),
                            testStream(1, MediaStreamType.AUDIO, language = "eng"),
                        ),
                )
            val ep =
                testEpisode(
                    epId,
                    seriesId = showId,
                    seasonId = seasonId,
                    name = "Good News",
                    sources = listOf(source),
                )

            repo.insertShow(show, serverId)
            repo.insertSeason(season, serverId)
            repo.insertEpisode(ep, serverId)
            repo.insertSource(source, epId)
            source.mediaStreams.forEach { repo.insertMediaStream(it, source.id) }
            repo.insertSegment(AfinitySegment(AfinitySegmentType.INTRO, 1_000L, 20_000L), epId)

            val loadedShow = repo.getShow(showId, userId)
            assertEquals("Severance", loadedShow?.name)
            assertEquals(1, repo.getSeasonsForShow(showId, userId).size)
            assertEquals(1, repo.getEpisodesForShow(showId, userId).size)
            assertEquals(2, repo.getMediaStreamsForSource("src-ep-1").size)
            assertEquals(1, repo.getSegmentsForItem(epId).size)
        }

    @Test
    fun `userData sync queue, offline plays, downloads, and server isolation behave accurately`() =
        runTest(timeout = 30.seconds) {
            seedServersAndUsers()

            val movie1 = testMovie(testUuid(20), "Movie Server 1")
            val movie2 = testMovie(testUuid(21), "Movie Server 2")
            repo.insertMovie(movie1, serverId)
            repo.insertMovie(movie2, otherServerId)

            assertEquals(1, repo.getAllMovies(userId, serverId).size)
            assertEquals(1, repo.getAllMovies(userId, otherServerId).size)

            // UserData unsynced queue tracks changes and clears per server/item after
            // markUserDataSynced
            val ud1 =
                AfinityUserDataDto(
                    userId = userId,
                    itemId = movie1.id,
                    serverId = serverId,
                    played = true,
                    favorite = true,
                    likes = false,
                    playbackPositionTicks = 123_456L,
                    toBeSynced = true,
                )
            repo.insertUserData(ud1)
            val toSync = repo.getAllUserDataToSync(userId, serverId)
            assertEquals(1, toSync.size)
            assertTrue(toSync.first().played)

            repo.markUserDataSynced(userId, movie1.id, serverId)
            assertEquals(0, repo.getAllUserDataToSync(userId, serverId).size)

            // Offline play queue scoped by userId & serverId
            repo.insertOfflinePlay(movie1.id, userId, serverId, 1_000L)
            assertEquals(1, repo.getOfflinePlays(userId, serverId).size)
            assertEquals(0, repo.getOfflinePlays(userId, otherServerId).size)

            // Download storage totals & music album/track local paths
            val dlId1 = testUuid(30)
            val dlId2 = testUuid(31)
            val now = System.currentTimeMillis()
            repo.insertDownload(
                DownloadDto(
                    id = dlId1,
                    itemId = movie1.id,
                    itemName = movie1.name,
                    itemType = "Movie",
                    sourceId = "s1",
                    sourceName = "1080p",
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesDownloaded = 1_500L,
                    totalBytes = 1_500L,
                    filePath = "/tmp/m1.mkv",
                    error = null,
                    createdAt = now,
                    updatedAt = now,
                    serverId = serverId,
                    userId = userId,
                    imageUrl = null,
                    seriesImageUrl = null,
                    seriesName = null,
                    seasonNumber = null,
                    episodeNumber = null,
                    releaseYear = null,
                    runtimeTicks = null,
                    storageVolumeId = "primary",
                ),
            )
            repo.insertDownload(
                DownloadDto(
                    id = dlId2,
                    itemId = movie2.id,
                    itemName = movie2.name,
                    itemType = "Movie",
                    sourceId = "s2",
                    sourceName = "1080p",
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesDownloaded = 2_500L,
                    totalBytes = 2_500L,
                    filePath = "/tmp/m2.mkv",
                    error = null,
                    createdAt = now,
                    updatedAt = now,
                    serverId = otherServerId,
                    userId = otherUserId,
                    imageUrl = null,
                    seriesImageUrl = null,
                    seriesName = null,
                    seasonNumber = null,
                    episodeNumber = null,
                    releaseYear = null,
                    runtimeTicks = null,
                    storageVolumeId = "sdcard-1",
                ),
            )

            assertEquals(1_500L, repo.getTotalBytesForServer(serverId))
            assertEquals(4_000L, repo.getTotalBytesAllServers())
            assertEquals(mapOf("primary" to 1_500L), repo.getTotalBytesPerVolumeForServer(serverId))

            val album = testAlbum(testUuid(600))
            val track = testTrack(testUuid(41))
            repo.insertMusicAlbum(album, serverId, userId.toString())
            repo.insertMusicTrack(track, serverId, userId.toString())
            repo.updateMusicTrackLocalFilePath(
                track.id,
                serverId,
                userId.toString(),
                "file:///tmp/track.flac",
            )
            val loadedTracks = repo.getMusicAlbumTracks(album.id, serverId, userId.toString())
            assertEquals(1, loadedTracks.size)

            // updateSyncedPlaybackState clears toBeSynced, updates position, preserves played when
            // null,
            // and getMusicTrack overlays persisted userdata
            repo.insertUserData(
                AfinityUserDataDto(
                    userId = userId,
                    itemId = track.id,
                    serverId = serverId,
                    played = true,
                    favorite = true,
                    likes = false,
                    playbackPositionTicks = 10_000_000L,
                    toBeSynced = true,
                ),
            )
            val updatedCount =
                repo.updateSyncedPlaybackState(
                    userId = userId,
                    itemId = track.id,
                    serverId = serverId,
                    positionTicks = 55_000_000L,
                    played = null,
                    lastPlayedAt = 2_000L,
                )
            assertEquals(1, updatedCount)
            assertEquals(0, repo.getAllUserDataToSync(userId, serverId).size)
            val storedTrackUserData = repo.getUserData(userId, track.id)!!
            assertEquals(55_000_000L, storedTrackUserData.playbackPositionTicks)
            assertTrue(storedTrackUserData.played)
            assertEquals(2_000L, storedTrackUserData.lastPlayedAt)

            val loadedTrack = repo.getMusicTrack(track.id, serverId, userId.toString())!!
            assertEquals(55_000_000L, loadedTrack.playbackPositionTicks)
            assertTrue(loadedTrack.played)
            assertTrue(loadedTrack.favorite)

            val loadedAlbumTracks = repo.getMusicAlbumTracks(album.id, serverId, userId.toString())
            assertEquals(1, loadedAlbumTracks.size)
            assertEquals(55_000_000L, loadedAlbumTracks.first().playbackPositionTicks)
            assertTrue(loadedAlbumTracks.first().played)
            assertTrue(loadedAlbumTracks.first().favorite)

            // Non-null played updates the stored played flag via COALESCE(:played, played)
            assertEquals(
                1,
                repo.updateSyncedPlaybackState(
                    userId = userId,
                    itemId = track.id,
                    serverId = serverId,
                    positionTicks = 60_000_000L,
                    played = false,
                    lastPlayedAt = 2_500L,
                ),
            )
            val flippedFalse = repo.getUserData(userId, track.id)!!
            assertEquals(60_000_000L, flippedFalse.playbackPositionTicks)
            assertFalse(flippedFalse.played)

            assertEquals(
                1,
                repo.updateSyncedPlaybackState(
                    userId = userId,
                    itemId = track.id,
                    serverId = serverId,
                    positionTicks = 0L,
                    played = true,
                    lastPlayedAt = 2_600L,
                ),
            )
            val flippedTrue = repo.getUserData(userId, track.id)!!
            assertEquals(0L, flippedTrue.playbackPositionTicks)
            assertTrue(flippedTrue.played)

            // Returns 0 and inserts nothing when userdata row does not exist
            assertEquals(
                0,
                repo.updateSyncedPlaybackState(
                    userId = userId,
                    itemId = testUuid(999),
                    serverId = serverId,
                    positionTicks = 1_000L,
                    played = false,
                    lastPlayedAt = 3_000L,
                ),
            )
            assertNull(repo.getUserData(userId, testUuid(999)))

            // Atomic markUserDataSyncedIfUnchanged only clears matching snapshot
            repo.insertUserData(
                AfinityUserDataDto(
                    userId = userId,
                    itemId = track.id,
                    serverId = serverId,
                    played = false,
                    favorite = true,
                    likes = false,
                    playbackPositionTicks = 70_000_000L,
                    toBeSynced = true,
                    lastPlayedAt = 4_000L,
                ),
            )
            assertEquals(
                0,
                repo.markUserDataSyncedIfUnchanged(
                    userId = userId,
                    itemId = track.id,
                    serverId = serverId,
                    positionTicks = 65_000_000L,
                    played = false,
                    lastPlayedAt = 4_000L,
                ),
            )
            assertTrue(repo.getUserData(userId, track.id, serverId)!!.toBeSynced)
            assertEquals(
                1,
                repo.markUserDataSyncedIfUnchanged(
                    userId = userId,
                    itemId = track.id,
                    serverId = serverId,
                    positionTicks = 70_000_000L,
                    played = false,
                    lastPlayedAt = 4_000L,
                ),
            )
            assertFalse(repo.getUserData(userId, track.id, serverId)!!.toBeSynced)

            repo.getMoviesFlow(userId).test {
                val movies = awaitItem()
                assertEquals(1, movies.size)
                assertEquals(movie1.id, movies.first().id)
                cancelAndIgnoreRemainingEvents()
            }

            assertNotNull(repo.getMovie(movie1.id, userId))
            assertNull(repo.getMovie(movie2.id, otherUserId))
            sessionFlow.value = Session(otherServerId, otherUserId, "https://jf2.example.com")
            assertNotNull(repo.getMovie(movie2.id, otherUserId))
            assertNull(repo.getMovie(movie1.id, userId))
            assertEquals(listOf(movie1.id), repo.getAllMovies(userId, serverId).map { it.id })
            assertEquals(
                listOf(movie2.id),
                repo.getAllMovies(otherUserId, otherServerId).map { it.id },
            )
        }

    @Test
    fun `backfillMusicTrackAlbumName fills blank albumName while preserving local paths and other records`() =
        runTest(timeout = 30.seconds) {
            val targetAlbumId = testUuid(650)
            val otherAlbumId = testUuid(651)
            val userIdText = userId.toString()

            val blankTrack = testTrack(testUuid(660)).copy(albumId = targetAlbumId, album = null)
            val emptyTrack = testTrack(testUuid(661)).copy(albumId = targetAlbumId, album = "")
            val namedTrack =
                testTrack(testUuid(662)).copy(albumId = targetAlbumId, album = "Already Named")
            val otherAlbumTrack =
                testTrack(testUuid(663)).copy(albumId = otherAlbumId, album = null)
            val otherUserTrack =
                testTrack(testUuid(664)).copy(albumId = targetAlbumId, album = null)

            repo.insertMusicTrack(blankTrack, serverId, userIdText)
            repo.updateMusicTrackLocalFilePath(
                blankTrack.id,
                serverId,
                userIdText,
                "file:///tmp/blank.mp3",
            )
            repo.updateMusicTrackLocalImagePath(
                blankTrack.id,
                serverId,
                userIdText,
                "file:///tmp/blank.jpg",
            )
            repo.insertMusicTrack(emptyTrack, serverId, userIdText)
            repo.insertMusicTrack(namedTrack, serverId, userIdText)
            repo.insertMusicTrack(otherAlbumTrack, serverId, userIdText)
            repo.insertMusicTrack(otherUserTrack, serverId, otherUserId.toString())

            repo.backfillMusicTrackAlbumName(
                targetAlbumId,
                serverId,
                userIdText,
                "Resolved Show",
            )

            val updatedBlank = repo.getMusicTrack(blankTrack.id, serverId, userIdText)!!
            assertEquals("Resolved Show", updatedBlank.album)
            assertEquals("file:///tmp/blank.mp3", updatedBlank.localFilePath)
            assertEquals("file:///tmp/blank.jpg", updatedBlank.localImagePath)

            val updatedEmpty = repo.getMusicTrack(emptyTrack.id, serverId, userIdText)!!
            assertEquals("Resolved Show", updatedEmpty.album)

            val preservedNamed = repo.getMusicTrack(namedTrack.id, serverId, userIdText)!!
            assertEquals("Already Named", preservedNamed.album)

            val untouchedAlbum = repo.getMusicTrack(otherAlbumTrack.id, serverId, userIdText)!!
            assertNull(untouchedAlbum.album)

            val untouchedUser =
                repo.getMusicTrack(otherUserTrack.id, serverId, otherUserId.toString())!!
            assertNull(untouchedUser.album)
        }

    @Test
    fun `updateMusicTrackMetadata updates track fields while preserving local assets and server-user isolation`() =
        runTest(timeout = 30.seconds) {
            val userIdText = userId.toString()
            val track =
                testTrack(testUuid(700))
                    .copy(
                        name = "20261213_raw_filename.mp3",
                        albumId = testUuid(701),
                        album = "Original Show",
                        artist = "Original Host",
                        indexNumber = 1,
                        discNumber = 1,
                        productionYear = 2025,
                        runtimeTicks = 12_000_000_000L,
                    )
            val otherServerTrack = track.copy()
            val otherUserTrack = track.copy()

            repo.insertMusicTrack(track, serverId, userIdText)
            repo.updateMusicTrackLocalFilePath(
                track.id,
                serverId,
                userIdText,
                "/storage/pod/ep700.mp3",
            )
            repo.updateMusicTrackLocalImagePath(
                track.id,
                serverId,
                userIdText,
                "file:///storage/pod/ep700.jpg",
            )
            repo.insertMusicTrack(otherServerTrack, otherServerId, userIdText)
            repo.insertMusicTrack(otherUserTrack, serverId, otherUserId.toString())

            repo.updateMusicTrackMetadata(
                id = track.id,
                serverId = serverId,
                userId = userIdText,
                name = "Actual Podcast Title",
                albumName = "Renamed Show",
                artist = "New Host",
                indexNumber = 42,
                discNumber = 2,
                productionYear = 2026,
                runtimeTicks = 36_000_000_000L,
            )

            val updated = repo.getMusicTrack(track.id, serverId, userIdText)!!
            assertEquals("Actual Podcast Title", updated.name)
            assertEquals("Renamed Show", updated.album)
            assertEquals("New Host", updated.artist)
            assertEquals(42, updated.indexNumber)
            assertEquals(2, updated.discNumber)
            assertEquals(2026, updated.productionYear)
            assertEquals(36_000_000_000L, updated.runtimeTicks)
            assertEquals("/storage/pod/ep700.mp3", updated.localFilePath)
            assertEquals("file:///storage/pod/ep700.jpg", updated.localImagePath)

            // Null/zero incoming fields preserve existing stored metadata
            repo.updateMusicTrackMetadata(
                id = track.id,
                serverId = serverId,
                userId = userIdText,
                name = "Updated Title Only",
                albumName = null,
                artist = null,
                indexNumber = null,
                discNumber = null,
                productionYear = null,
                runtimeTicks = 0L,
            )
            val preserved = repo.getMusicTrack(track.id, serverId, userIdText)!!
            assertEquals("Updated Title Only", preserved.name)
            assertEquals("Renamed Show", preserved.album)
            assertEquals("New Host", preserved.artist)
            assertEquals(42, preserved.indexNumber)
            assertEquals(2, preserved.discNumber)
            assertEquals(2026, preserved.productionYear)
            assertEquals(36_000_000_000L, preserved.runtimeTicks)

            // Scoped strictly to serverId + userId
            assertEquals(
                "20261213_raw_filename.mp3",
                repo.getMusicTrack(track.id, otherServerId, userIdText)!!.name,
            )
            assertEquals(
                "20261213_raw_filename.mp3",
                repo.getMusicTrack(track.id, serverId, otherUserId.toString())!!.name,
            )
        }

    @Test
    fun `updateDownloadMetadata updates itemName and seriesName with null preservation and scoping`() =
        runTest(timeout = 30.seconds) {
            seedServersAndUsers()
            val epId = testUuid(710)
            val now = System.currentTimeMillis()
            val baseDl =
                DownloadDto(
                    id = testUuid(711),
                    itemId = epId,
                    itemName = "20261213_raw_filename.mp3",
                    itemType = "Audio",
                    sourceId = "s1",
                    sourceName = "s1",
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    bytesDownloaded = 100L,
                    totalBytes = 100L,
                    filePath = "/storage/pod/ep710.mp3",
                    error = null,
                    createdAt = now,
                    updatedAt = now,
                    serverId = serverId,
                    userId = userId,
                    imageUrl = null,
                    seriesImageUrl = null,
                    seriesName = "Old Show",
                    seasonNumber = null,
                    episodeNumber = null,
                    releaseYear = null,
                    runtimeTicks = 12_000_000_000L,
                )
            repo.insertDownload(baseDl)
            repo.insertDownload(
                baseDl.copy(
                    id = testUuid(712),
                    serverId = otherServerId,
                    userId = userId,
                ),
            )
            repo.insertDownload(
                baseDl.copy(
                    id = testUuid(713),
                    serverId = serverId,
                    userId = otherUserId,
                ),
            )

            repo.updateDownloadMetadata(
                itemId = epId,
                serverId = serverId,
                userId = userId,
                itemName = "Actual Episode Title",
                seriesName = "Renamed Show",
            )

            val updated = repo.getDownloadByItemIdScoped(epId, serverId, userId)!!
            assertEquals("Actual Episode Title", updated.itemName)
            assertEquals("Renamed Show", updated.seriesName)

            // Null seriesName preserves existing seriesName
            repo.updateDownloadMetadata(
                itemId = epId,
                serverId = serverId,
                userId = userId,
                itemName = "Episode Title V2",
                seriesName = null,
            )
            val preserved = repo.getDownloadByItemIdScoped(epId, serverId, userId)!!
            assertEquals("Episode Title V2", preserved.itemName)
            assertEquals("Renamed Show", preserved.seriesName)

            assertEquals(
                "20261213_raw_filename.mp3",
                repo.getDownloadByItemIdScoped(epId, otherServerId, userId)!!.itemName,
            )
            assertEquals(
                "20261213_raw_filename.mp3",
                repo.getDownloadByItemIdScoped(epId, serverId, otherUserId)!!.itemName,
            )
        }
}
