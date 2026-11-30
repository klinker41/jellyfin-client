package com.makd.afinity.ui.player

import android.content.Context
import com.makd.afinity.R
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.livetv.AfinityChannel
import com.makd.afinity.data.models.livetv.ChannelType
import com.makd.afinity.data.models.livetv.LiveTvPlaybackInfo
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.livetv.LiveTvRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class PlayerWrapperViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private class Harness {
        val userId = TestMediaFixtures.testUuid(10)
        val sessionFlow =
            MutableStateFlow<Session?>(
                Session(serverId = "server-1", userId = userId, serverUrl = "https://example.test"),
            )
        val context: Context =
            mockk(relaxed = true) {
                every { getString(R.string.error_get_stream_url) } returns
                    "Failed to get stream URL"
                every { getString(R.string.error_load_channel_fmt, any()) } answers
                    {
                        "Failed to load channel: ${secondArg<Array<Any?>>().firstOrNull()}"
                    }
            }
        val mediaRepository: MediaRepository = mockk(relaxed = true)
        val databaseRepository: DatabaseRepository = mockk(relaxed = true)
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val liveTvRepository: LiveTvRepository = mockk(relaxed = true)

        fun createViewModel(): PlayerWrapperViewModel =
            PlayerWrapperViewModel(
                context = context,
                mediaRepository = mediaRepository,
                databaseRepository = databaseRepository,
                sessionManager = sessionManager,
                liveTvRepository = liveTvRepository,
            )
    }

    @Test
    fun `initial state starts in loading mode with no item or error`() {
        val harness = Harness()
        val viewModel = harness.createViewModel()

        assertTrue(viewModel.isLoading.value)
        assertNull(viewModel.item.value)
        assertNull(viewModel.streamError.value)
        assertNull(viewModel.liveStreamUrl.value)
    }

    @Test
    fun `loadItem emits database item with sources and clears loading`() = runTest {
        val harness = Harness()
        val itemId = TestMediaFixtures.testUuid(1)
        val movie =
            TestMediaFixtures.testMovie(
                id = itemId,
                sources = listOf(TestMediaFixtures.testSource()),
            )
        coEvery { harness.databaseRepository.getMovie(itemId, harness.userId) } returns movie

        val viewModel = harness.createViewModel()
        viewModel.loadItem(itemId)
        advanceUntilIdle()

        assertFalse(viewModel.isLoading.value)
        assertEquals(movie, viewModel.item.value)
        coVerify(exactly = 0) { harness.mediaRepository.getItemById(any()) }
    }

    @Test
    fun `loadItem falls back to API when item is not in database`() = runTest {
        val harness = Harness()
        val itemId = TestMediaFixtures.testUuid(2)
        val apiMovie =
            TestMediaFixtures.testMovie(
                id = itemId,
                sources = listOf(TestMediaFixtures.testSource()),
            )
        coEvery { harness.databaseRepository.getMovie(itemId, harness.userId) } returns null
        coEvery { harness.databaseRepository.getEpisode(itemId, harness.userId) } returns null
        coEvery { harness.databaseRepository.getVideo(itemId, harness.userId) } returns null
        coEvery { harness.databaseRepository.getMusicVideo(itemId, harness.userId) } returns null
        coEvery { harness.mediaRepository.getItemById(itemId) } returns apiMovie

        val viewModel = harness.createViewModel()
        viewModel.loadItem(itemId)
        advanceUntilIdle()

        assertFalse(viewModel.isLoading.value)
        assertEquals(apiMovie, viewModel.item.value)
        coVerify(exactly = 1) { harness.mediaRepository.getItemById(itemId) }
    }

    @Test
    fun `loadItem clears loading and leaves item null when DB and API fail`() = runTest {
        val harness = Harness()
        val itemId = TestMediaFixtures.testUuid(3)
        coEvery { harness.databaseRepository.getMovie(itemId, harness.userId) } returns null
        coEvery { harness.databaseRepository.getEpisode(itemId, harness.userId) } returns null
        coEvery { harness.databaseRepository.getVideo(itemId, harness.userId) } returns null
        coEvery { harness.databaseRepository.getMusicVideo(itemId, harness.userId) } returns null
        coEvery { harness.mediaRepository.getItemById(itemId) } throws RuntimeException("offline")

        val viewModel = harness.createViewModel()
        viewModel.loadItem(itemId)
        advanceUntilIdle()

        assertFalse(viewModel.isLoading.value)
        assertNull(viewModel.item.value)
    }

    @Test
    fun `loadLiveChannel sets streamError on failure and retuneLiveChannel recovers`() = runTest {
        val harness = Harness()
        val channelId = TestMediaFixtures.testUuid(4)
        val channel =
            AfinityChannel(
                id = channelId,
                name = "News",
                images = AfinityImages(),
                channelNumber = "4",
                channelType = ChannelType.TV,
                serviceName = null,
            )
        val playbackInfo =
            LiveTvPlaybackInfo(
                streamUrl = "https://example.test/live/stream.m3u8",
                mediaSourceId = "live-1",
                playSessionId = "play-1",
                liveStreamId = "stream-1",
                playMethod = "DirectPlay",
                container = "hls",
            )
        coEvery { harness.liveTvRepository.getChannel(channelId) } returns channel
        coEvery {
            harness.liveTvRepository.getChannelPlaybackInfo(
                channelId = channelId,
                allowDirectPlay = true,
            )
        } returnsMany listOf(null, playbackInfo)

        val viewModel = harness.createViewModel()
        viewModel.loadLiveChannel(channelId, "News")
        advanceUntilIdle()

        assertFalse(viewModel.isLoading.value)
        assertEquals("Failed to get stream URL", viewModel.streamError.value)
        assertNull(viewModel.liveStreamUrl.value)

        viewModel.retuneLiveChannel()
        advanceUntilIdle()

        assertFalse(viewModel.isLoading.value)
        assertNull(viewModel.streamError.value)
        assertEquals(playbackInfo.streamUrl, viewModel.liveStreamUrl.value)
        assertEquals(playbackInfo, viewModel.livePlaybackInfo.value)
    }
}
