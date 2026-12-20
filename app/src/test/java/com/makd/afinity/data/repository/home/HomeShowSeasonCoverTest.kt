package com.makd.afinity.data.repository.home

import android.net.Uri
import com.makd.afinity.data.manager.MediaChangeBatch
import com.makd.afinity.data.manager.MediaChangeEvent
import com.makd.afinity.data.manager.MediaChangeSource
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.repository.FieldSets
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testEpisode
import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testSeason
import com.makd.afinity.testutil.TestMediaFixtures.testShow
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeShowSeasonCoverTest {

    private fun mockUri(url: String): Uri = mockk { every { this@mockk.toString() } returns url }

    private fun seasonImages(
        primaryUrl: String? = null,
        blurHash: String? = null,
        showPrimaryUrl: String? = null,
    ): AfinityImages =
        AfinityImages(
            primary = primaryUrl?.let(::mockUri),
            primaryImageBlurHash = blurHash,
            showPrimary = showPrimaryUrl?.let(::mockUri),
        )

    @Test
    fun `resolveHomeShowSeasonCover returns season cover when single unwatched season has primary image`() {
        val season =
            testSeason(id = testUuid(1), indexNumber = 2, played = false)
                .copy(
                    unplayedItemCount = 4,
                    images =
                        seasonImages(
                            primaryUrl = "https://jf/Items/1/Images/Primary",
                            blurHash = "HASH_S2",
                        ),
                )

        assertEquals(
            HomeShowSeasonCover(
                imageUrl = "https://jf/Items/1/Images/Primary",
                blurHash = "HASH_S2",
            ),
            resolveHomeShowSeasonCover(listOf(season)),
        )
    }

    @Test
    fun `resolveHomeShowSeasonCover picks only unwatched season among multiple seasons`() {
        val s1 =
            testSeason(id = testUuid(1), indexNumber = 1, played = true)
                .copy(
                    unplayedItemCount = 0,
                    images = seasonImages(primaryUrl = "https://jf/Items/1/Images/Primary"),
                )
        val s2 =
            testSeason(id = testUuid(2), indexNumber = 2, played = false)
                .copy(
                    unplayedItemCount = 0,
                    images = seasonImages(primaryUrl = "https://jf/Items/2/Images/Primary"),
                )
        val s3 =
            testSeason(id = testUuid(3), indexNumber = 3, played = false)
                .copy(
                    unplayedItemCount = 6,
                    images =
                        seasonImages(
                            primaryUrl = "https://jf/Items/3/Images/Primary",
                            blurHash = "HASH_S3",
                        ),
                )

        assertEquals(
            HomeShowSeasonCover("https://jf/Items/3/Images/Primary", "HASH_S3"),
            resolveHomeShowSeasonCover(listOf(s1, s2, s3)),
        )
    }

    @Test
    fun `resolveHomeShowSeasonCover returns null when multiple seasons have unwatched episodes`() {
        val s1 =
            testSeason(id = testUuid(1), indexNumber = 1, played = false)
                .copy(
                    unplayedItemCount = 2,
                    images = seasonImages(primaryUrl = "https://jf/Items/1/Images/Primary"),
                )
        val s2 =
            testSeason(id = testUuid(2), indexNumber = 2, played = false)
                .copy(
                    unplayedItemCount = 5,
                    images = seasonImages(primaryUrl = "https://jf/Items/2/Images/Primary"),
                )

        assertNull(resolveHomeShowSeasonCover(listOf(s1, s2)))
    }

    @Test
    fun `resolveHomeShowSeasonCover returns null when single unwatched season lacks primary image`() {
        val s1 =
            testSeason(id = testUuid(1), indexNumber = 1, played = false)
                .copy(
                    unplayedItemCount = 3,
                    images =
                        seasonImages(
                            primaryUrl = null,
                            showPrimaryUrl = "https://jf/Show/Primary",
                        ),
                )

        assertNull(resolveHomeShowSeasonCover(listOf(s1)))
    }

    @Test
    fun `resolveHomeShowSeasonCover returns null when all seasons are watched or zero unplayed`() {
        val s1 =
            testSeason(id = testUuid(1), indexNumber = 1, played = true)
                .copy(
                    unplayedItemCount = 0,
                    images = seasonImages(primaryUrl = "https://jf/Items/1/Images/Primary"),
                )
        val s2 =
            testSeason(id = testUuid(2), indexNumber = 2, played = false)
                .copy(
                    unplayedItemCount = 0,
                    images = seasonImages(primaryUrl = "https://jf/Items/2/Images/Primary"),
                )

        assertNull(resolveHomeShowSeasonCover(listOf(s1, s2)))
        assertNull(resolveHomeShowSeasonCover(emptyList()))
    }

    @Test
    fun `resolveHomeShowSeasonCover ignores missing virtual seasons`() {
        val virtualSeason =
            testSeason(id = testUuid(1), indexNumber = 2, played = false)
                .copy(
                    missing = true,
                    unplayedItemCount = 4,
                    images = seasonImages(primaryUrl = "https://jf/Items/1/Images/Primary"),
                )
        val realSeason =
            testSeason(id = testUuid(2), indexNumber = 1, played = false)
                .copy(
                    missing = false,
                    unplayedItemCount = 2,
                    images =
                        seasonImages(
                            primaryUrl = "https://jf/Items/2/Images/Primary",
                            blurHash = "HASH_REAL",
                        ),
                )

        assertEquals(
            HomeShowSeasonCover("https://jf/Items/2/Images/Primary", "HASH_REAL"),
            resolveHomeShowSeasonCover(listOf(virtualSeason, realSeason)),
        )
    }

    @Test
    fun `resolveHomeShowSeasonCover handles specials season 0`() {
        val specials =
            testSeason(id = testUuid(10), indexNumber = 0, name = "Specials", played = false)
                .copy(
                    unplayedItemCount = 1,
                    images =
                        seasonImages(
                            primaryUrl = "https://jf/Items/10/Images/Primary",
                            blurHash = "HASH_SP",
                        ),
                )
        val season2 =
            testSeason(id = testUuid(12), indexNumber = 2, played = false)
                .copy(
                    unplayedItemCount = 3,
                    images = seasonImages(primaryUrl = "https://jf/Items/12/Images/Primary"),
                )

        assertNull(resolveHomeShowSeasonCover(listOf(specials, season2)))
        assertEquals(
            HomeShowSeasonCover("https://jf/Items/10/Images/Primary", "HASH_SP"),
            resolveHomeShowSeasonCover(listOf(specials)),
        )
    }

    @Test
    fun `resolveHomeShowSeasonCover respects includedEpisodeIds and ignores played or missing episodes`() {
        val epS1Played = testEpisode(id = testUuid(101), seasonId = testUuid(1), played = true)
        val epS1NotDownloaded =
            testEpisode(id = testUuid(102), seasonId = testUuid(1), played = false)
        val epS2Missing =
            testEpisode(id = testUuid(201), seasonId = testUuid(2), played = false)
                .copy(missing = true)
        val epS2Downloaded = testEpisode(id = testUuid(202), seasonId = testUuid(2), played = false)

        val s1 =
            testSeason(id = testUuid(1), indexNumber = 1)
                .copy(
                    episodes = listOf(epS1Played, epS1NotDownloaded),
                    images = seasonImages(primaryUrl = "https://jf/S1"),
                )
        val s2 =
            testSeason(id = testUuid(2), indexNumber = 2)
                .copy(
                    episodes = listOf(epS2Missing, epS2Downloaded),
                    images = seasonImages(primaryUrl = "https://jf/S2", blurHash = "HASH_S2"),
                )

        assertEquals(
            HomeShowSeasonCover("https://jf/S2", "HASH_S2"),
            resolveHomeShowSeasonCover(
                seasons = listOf(s1, s2),
                includedEpisodeIds = setOf(epS1Played.id, epS2Missing.id, epS2Downloaded.id),
            ),
        )
        assertNull(
            resolveHomeShowSeasonCover(
                seasons = listOf(s1, s2),
                includedEpisodeIds = setOf(epS1NotDownloaded.id, epS2Downloaded.id),
            ),
        )
    }

    @Test
    fun `resolveOfflineShowSeasonCovers maps only qualifying shows`() {
        val ep1 = testEpisode(id = testUuid(101), seasonId = testUuid(11), played = false)
        val ep2 = testEpisode(id = testUuid(201), seasonId = testUuid(21), played = false)
        val ep3 = testEpisode(id = testUuid(202), seasonId = testUuid(22), played = false)

        val singleShow =
            testShow(id = testUuid(1))
                .copy(
                    seasons =
                        listOf(
                            testSeason(id = testUuid(11), seriesId = testUuid(1))
                                .copy(
                                    episodes = listOf(ep1),
                                    images = seasonImages("https://jf/Show1/S1", "H1"),
                                ),
                        ),
                )
        val multiShow =
            testShow(id = testUuid(2))
                .copy(
                    seasons =
                        listOf(
                            testSeason(id = testUuid(21), seriesId = testUuid(2), indexNumber = 1)
                                .copy(
                                    episodes = listOf(ep2),
                                    images = seasonImages("https://jf/Show2/S1"),
                                ),
                            testSeason(id = testUuid(22), seriesId = testUuid(2), indexNumber = 2)
                                .copy(
                                    episodes = listOf(ep3),
                                    images = seasonImages("https://jf/Show2/S2"),
                                ),
                        ),
                )

        val covers =
            resolveOfflineShowSeasonCovers(
                shows = listOf(singleShow, multiShow),
                downloadedItemIds = setOf(ep1.id, ep2.id, ep3.id),
            )

        assertEquals(
            mapOf(testUuid(1) to HomeShowSeasonCover("https://jf/Show1/S1", "H1")),
            covers,
        )
    }

    @Test
    fun `collectHomeShowIds deduplicates unplayed shows across all home sources`() {
        val show1 = testShow(id = testUuid(1), played = false)
        val show2 = testShow(id = testUuid(2), played = true)
        val show3 = testShow(id = testUuid(3), played = false)
        val show4 = testShow(id = testUuid(4), played = false)
        val movie = testMovie(id = testUuid(5), played = false)
        val tvLib = testCollection(id = testUuid(50), type = CollectionType.TvShows)
        val mixedLib = testCollection(id = testUuid(51), type = CollectionType.Mixed)

        val ids =
            collectHomeShowIds(
                latestTvSeries = listOf(show1, show2),
                separateTvSections = listOf(tvLib to listOf(show1, show3)),
                separateMixedSections = listOf(mixedLib to listOf(movie, show4, show2)),
            )

        assertEquals(listOf(show1.id, show3.id, show4.id), ids)
    }

    @Test
    fun `affectedHomeShowIds matches show, episode, season, parent and skips favorite-only patches`() {
        val show1 = testUuid(1)
        val show2 = testUuid(2)
        val show3 = testUuid(3)
        val homeIds = listOf(show1, show2, show3)

        val favoriteOnlyBatch =
            MediaChangeBatch(
                changes =
                    listOf(
                        MediaChangeEvent(
                            itemId = show1,
                            source = MediaChangeSource.MANUAL,
                            patch = UserDataPatch(favorite = true),
                        ),
                    ),
                source = MediaChangeSource.MANUAL,
            )
        assertTrue(affectedHomeShowIds(favoriteOnlyBatch, homeIds).isEmpty())

        val epForShow1 = testEpisode(id = testUuid(101), seriesId = show1)
        val seasonForShow2 = testSeason(id = testUuid(201), seriesId = show2)
        val mixedBatch =
            MediaChangeBatch(
                changes =
                    listOf(
                        MediaChangeEvent(
                            itemId = epForShow1.id,
                            updatedItem = epForShow1,
                            source = MediaChangeSource.PLAYBACK,
                            patch = UserDataPatch(played = true),
                        ),
                        MediaChangeEvent(
                            itemId = seasonForShow2.id,
                            updatedItem = seasonForShow2,
                            source = MediaChangeSource.WEBSOCKET,
                            isContentChange = true,
                        ),
                        MediaChangeEvent(
                            itemId = testUuid(301),
                            parentItem = testShow(id = show3),
                            source = MediaChangeSource.MANUAL,
                            userData = mockk(relaxed = true),
                        ),
                    ),
                source = MediaChangeSource.PLAYBACK,
            )

        assertEquals(listOf(show1, show2, show3), affectedHomeShowIds(mixedBatch, homeIds))
    }

    @Test
    fun `controller refresh fetches seasons, persists covers, and clears stale cache when empty`() =
        runTest {
            val show1 = testUuid(1)
            val cache = mutableMapOf<String, String>()
            val mediaRepo: MediaRepository = mockk()
            val cacheRepo: HomeCacheRepository =
                mockk(relaxed = true) {
                    coEvery { putRaw(any(), any()) } answers
                        {
                            cache[firstArg()] = secondArg()
                        }
                    coEvery { getRaw(any(), any()) } answers { cache[firstArg()] }
                }
            coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } returns
                listOf(
                    testSeason(id = testUuid(11), seriesId = show1, indexNumber = 2)
                        .copy(
                            unplayedItemCount = 3,
                            images = seasonImages("https://jf/S2", "HASH_S2"),
                        ),
                )

            val controller = HomeShowSeasonCoverController(mediaRepo, cacheRepo)
            controller.refresh(listOf(show1, show1), cacheKey = "srv_usr")

            val expected = mapOf(show1 to HomeShowSeasonCover("https://jf/S2", "HASH_S2"))
            assertEquals(expected, controller.covers.value)
            coVerify(exactly = 1) { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) }
            assertTrue(cache.containsKey(HomeShowSeasonCoverController.storageKey("srv_usr")))

            controller.refresh(emptyList(), cacheKey = "srv_usr")
            assertTrue(controller.covers.value.isEmpty())
            assertEquals("{}", cache[HomeShowSeasonCoverController.storageKey("srv_usr")])
        }

    @Test
    fun `controller restore loads cached covers without overwriting populated state`() = runTest {
        val show1 = testUuid(1)
        val show2 = testUuid(2)
        val raw =
            Json.encodeToString(
                MapSerializer(
                    String.serializer(),
                    HomeShowSeasonCover.serializer(),
                ),
                mapOf(
                    show1.toString() to HomeShowSeasonCover("https://jf/CachedS1", "C1"),
                    "not-a-uuid" to HomeShowSeasonCover("https://jf/Bad", null),
                ),
            )
        val mediaRepo: MediaRepository = mockk()
        val cacheRepo: HomeCacheRepository =
            mockk(relaxed = true) { coEvery { getRaw(any(), any()) } returns raw }

        val controller = HomeShowSeasonCoverController(mediaRepo, cacheRepo)
        controller.restore("srv_usr")
        assertEquals(
            mapOf(show1 to HomeShowSeasonCover("https://jf/CachedS1", "C1")),
            controller.covers.value,
        )

        coEvery { mediaRepo.getSeasons(show2, FieldSets.SEASON_CARDS) } returns
            listOf(
                testSeason(id = testUuid(21), seriesId = show2)
                    .copy(unplayedItemCount = 1, images = seasonImages("https://jf/LiveS2", "L2")),
            )
        controller.refresh(listOf(show2), cacheKey = null)
        controller.restore("srv_usr")
        assertEquals(
            mapOf(show2 to HomeShowSeasonCover("https://jf/LiveS2", "L2")),
            controller.covers.value,
        )
    }

    @Test
    fun `controller preserves existing cover on empty fetch and removes on multi-season result`() =
        runTest {
            val show1 = testUuid(1)
            val mediaRepo: MediaRepository = mockk()
            val cacheRepo: HomeCacheRepository = mockk(relaxed = true)
            coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } returns
                listOf(
                    testSeason(id = testUuid(11), seriesId = show1)
                        .copy(unplayedItemCount = 2, images = seasonImages("https://jf/S1", "H1")),
                )

            val controller = HomeShowSeasonCoverController(mediaRepo, cacheRepo)
            controller.refresh(listOf(show1), cacheKey = "k")
            assertEquals(1, controller.covers.value.size)

            coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } returns emptyList()
            controller.refresh(listOf(show1), cacheKey = "k")
            assertEquals(
                mapOf(show1 to HomeShowSeasonCover("https://jf/S1", "H1")),
                controller.covers.value,
            )

            coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } returns
                listOf(
                    testSeason(id = testUuid(11), seriesId = show1, indexNumber = 1)
                        .copy(unplayedItemCount = 2, images = seasonImages("https://jf/S1")),
                    testSeason(id = testUuid(12), seriesId = show1, indexNumber = 2)
                        .copy(unplayedItemCount = 4, images = seasonImages("https://jf/S2")),
                )
            controller.refresh(listOf(show1), cacheKey = "k")
            assertTrue(controller.covers.value.isEmpty())
        }

    @Test
    fun `controller refreshShows updates only targeted show and preserves others`() = runTest {
        val show1 = testUuid(1)
        val show2 = testUuid(2)
        val mediaRepo: MediaRepository = mockk()
        val cacheRepo: HomeCacheRepository = mockk(relaxed = true)
        coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } returns
            listOf(
                testSeason(id = testUuid(11), seriesId = show1)
                    .copy(unplayedItemCount = 2, images = seasonImages("https://jf/1/S1")),
            )
        coEvery { mediaRepo.getSeasons(show2, FieldSets.SEASON_CARDS) } returns
            listOf(
                testSeason(id = testUuid(21), seriesId = show2)
                    .copy(unplayedItemCount = 2, images = seasonImages("https://jf/2/S1")),
            )

        val controller = HomeShowSeasonCoverController(mediaRepo, cacheRepo)
        controller.refresh(listOf(show1, show2), cacheKey = "k")

        coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } returns
            listOf(
                testSeason(id = testUuid(11), seriesId = show1, indexNumber = 1)
                    .copy(unplayedItemCount = 1, images = seasonImages("https://jf/1/S1")),
                testSeason(id = testUuid(12), seriesId = show1, indexNumber = 2)
                    .copy(unplayedItemCount = 1, images = seasonImages("https://jf/1/S2")),
            )
        controller.refreshShows(listOf(show1), cacheKey = "k")

        assertEquals(
            mapOf(show2 to HomeShowSeasonCover("https://jf/2/S1")),
            controller.covers.value,
        )
        coVerify(exactly = 1) { mediaRepo.getSeasons(show2, FieldSets.SEASON_CARDS) }
    }

    @Test
    fun `controller clear invalidates in-flight refresh and removeShows drops matching keys`() =
        runTest {
            val show1 = testUuid(1)
            val show2 = testUuid(2)
            val gate = CompletableDeferred<List<com.makd.afinity.data.models.media.AfinitySeason>>()
            val mediaRepo: MediaRepository = mockk()
            val cacheRepo: HomeCacheRepository = mockk(relaxed = true)
            coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } coAnswers
                {
                    gate.await()
                }
            coEvery { mediaRepo.getSeasons(show2, FieldSets.SEASON_CARDS) } returns
                listOf(
                    testSeason(id = testUuid(21), seriesId = show2)
                        .copy(unplayedItemCount = 1, images = seasonImages("https://jf/2/S1")),
                )

            val controller = HomeShowSeasonCoverController(mediaRepo, cacheRepo)
            val job = launch { controller.refresh(listOf(show1), cacheKey = "k") }
            runCurrent()

            controller.clear()
            gate.complete(
                listOf(
                    testSeason(id = testUuid(11), seriesId = show1)
                        .copy(unplayedItemCount = 1, images = seasonImages("https://jf/1/S1")),
                ),
            )
            job.join()

            assertTrue(controller.covers.value.isEmpty())

            controller.refresh(listOf(show2), cacheKey = "k")
            assertEquals(setOf(show2), controller.covers.value.keys)
            controller.removeShows { it == show2 }
            assertTrue(controller.covers.value.isEmpty())
        }

    @Test
    fun `controller prevents stale refresh from overwriting newer refreshShows or removeShows`() =
        runTest {
            val show1 = testUuid(1)
            val show2 = testUuid(2)
            val gate = CompletableDeferred<List<com.makd.afinity.data.models.media.AfinitySeason>>()
            val mediaRepo: MediaRepository = mockk()
            val cacheRepo: HomeCacheRepository = mockk(relaxed = true)
            var show1Calls = 0
            coEvery { mediaRepo.getSeasons(show1, FieldSets.SEASON_CARDS) } coAnswers
                {
                    if (show1Calls++ == 0) {
                        gate.await()
                    } else {
                        listOf(
                            testSeason(id = testUuid(12), seriesId = show1, indexNumber = 2)
                                .copy(
                                    unplayedItemCount = 3,
                                    images = seasonImages("https://jf/1/S2", "H2"),
                                ),
                        )
                    }
                }
            coEvery { mediaRepo.getSeasons(show2, FieldSets.SEASON_CARDS) } returns
                listOf(
                    testSeason(id = testUuid(21), seriesId = show2)
                        .copy(unplayedItemCount = 1, images = seasonImages("https://jf/2/S1")),
                )

            val controller = HomeShowSeasonCoverController(mediaRepo, cacheRepo)
            val staleRefresh = launch { controller.refresh(listOf(show1, show2), cacheKey = "k") }
            runCurrent()

            controller.refreshShows(listOf(show1), cacheKey = "k")
            assertEquals(
                mapOf(show1 to HomeShowSeasonCover("https://jf/1/S2", "H2")),
                controller.covers.value,
            )

            // No-op refreshShows must not trigger an extra disk write.
            controller.refreshShows(listOf(show1), cacheKey = "k")
            coVerify(exactly = 1) { cacheRepo.putRaw(any(), any()) }

            // Add then delete show2 before the stale refresh finishes; stale refresh must not
            // resurrect it.
            controller.refreshShows(listOf(show2), cacheKey = "k")
            controller.removeShows { it == show2 }

            gate.complete(
                listOf(
                    testSeason(id = testUuid(11), seriesId = show1, indexNumber = 1)
                        .copy(
                            unplayedItemCount = 1,
                            images = seasonImages("https://jf/1/S1", "H1"),
                        ),
                ),
            )
            staleRefresh.join()

            assertEquals(
                mapOf(show1 to HomeShowSeasonCover("https://jf/1/S2", "H2")),
                controller.covers.value,
            )
        }
}
