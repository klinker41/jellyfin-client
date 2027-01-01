package com.makd.afinity.player

import android.app.Application
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@UnstableApi
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AudioStreamAddressesTest {

    @Test
    fun rewritesKnownJellyfinAddressAndPingsCurrentServer() =
        runTest(UnconfinedTestDispatcher()) {
            val userId = testUuid(1)
            val sessions =
                MutableStateFlow<Session?>(
                    Session(
                        serverId = "srv-1",
                        userId = userId,
                        serverUrl = "http://lan.local:8096/",
                    ),
                )
            val sessionManager: SessionManager = mockk { every { currentSession } returns sessions }
            val serverRepository: ServerRepository = mockk {
                coEvery { pingServer(any(), any()) } returns true
            }
            val addresses = AudioStreamAddresses(sessionManager, serverRepository, backgroundScope)

            sessions.value =
                Session(
                    serverId = "srv-1",
                    userId = userId,
                    serverUrl = "https://remote.example.com/",
                )

            val rewritten =
                addresses.resolveDataSpec(
                    DataSpec("http://lan.local:8096/Audio/123/stream".toUri()),
                )
            assertEquals(
                "https://remote.example.com/Audio/123/stream",
                rewritten.uri.toString(),
            )
            assertTrue("http://lan.local:8096" in addresses.jellyfinServerUrls)
            assertTrue("https://remote.example.com" in addresses.jellyfinServerUrls)

            val unknown = DataSpec("https://other.example.com/Audio/123/stream".toUri())
            assertEquals(unknown.uri, addresses.resolveDataSpec(unknown).uri)

            assertTrue(addresses.isServerAnswering("http://lan.local:8096/Audio/123/stream"))
            coVerify(exactly = 1) {
                serverRepository.pingServer("https://remote.example.com", 2_000L)
            }
            assertFalse(addresses.isServerAnswering("https://other.example.com/Audio/123/stream"))
        }
}
