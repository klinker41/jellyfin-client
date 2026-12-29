package com.makd.afinity.data.repository.media

import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.server.Server
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ChapterInfo
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VersionDetailsLoaderTest {

    private fun session(serverId: String): Session =
        Session(
            serverId = serverId,
            userId = testUuid(1),
            serverUrl = "https://$serverId.example.com",
            server =
                Server(id = serverId, name = serverId, address = "https://$serverId.example.com"),
        )

    private fun versionDto(
        versionId: java.util.UUID,
        name: String,
        positionTicks: Long,
    ): BaseItemDto {
        val dtoUserData: UserItemDataDto =
            mockk(relaxed = true) { every { playbackPositionTicks } returns positionTicks }
        return mockk(relaxed = true) {
            every { id } returns versionId
            every { userData } returns dtoUserData
            every { chapters } returns
                listOf(
                    ChapterInfo(
                        startPositionTicks = 10_000_000L,
                        name = name,
                        imagePath = "/img/0.jpg",
                        imageDateModified = LocalDateTime.of(2026, 1, 1, 0, 0),
                        imageTag = "tag-$name",
                    ),
                )
        }
    }

    @Test
    fun `fetch loads version details and caches chapters`() = runTest {
        val versionId = testUuid(10)
        val sessionFlow = MutableStateFlow<Session?>(session("srv-1"))
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val mediaRepository: MediaRepository = mockk()
        coEvery { mediaRepository.getItem(versionId) } returns
            versionDto(versionId, "DirectorsCut", 42_000L)

        val loader = VersionDetailsLoader(mediaRepository, sessionManager)
        assertNull(loader.cachedChapters(versionId))

        val details = loader.fetch(versionId)
        assertEquals(42_000L, details?.positionTicks)
        assertEquals(1, details?.chapters?.size)
        assertEquals(versionId.toString(), details?.chapters?.first()?.imageItemId)
        assertEquals("DirectorsCut", details?.chapters?.first()?.name)

        assertEquals(details?.chapters, loader.cachedChapters(versionId))
        assertEquals(details?.chapters, loader.chapters(versionId))
        coVerify(exactly = 1) { mediaRepository.getItem(versionId) }
    }

    @Test
    fun `returns null without caching when session or item is missing`() = runTest {
        val versionId = testUuid(11)
        val sessionFlow = MutableStateFlow<Session?>(null)
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val mediaRepository: MediaRepository = mockk()
        coEvery { mediaRepository.getItem(versionId) } returns null

        val loader = VersionDetailsLoader(mediaRepository, sessionManager)
        assertNull(loader.fetch(versionId))
        assertNull(loader.cachedChapters(versionId))
        coVerify(exactly = 0) { mediaRepository.getItem(any()) }

        sessionFlow.value = session("srv-1")
        assertNull(loader.fetch(versionId))
        assertNull(loader.cachedChapters(versionId))
        coVerify(exactly = 1) { mediaRepository.getItem(versionId) }
    }

    @Test
    fun `cache is isolated per serverId session`() = runTest {
        val versionId = testUuid(12)
        val sessionFlow = MutableStateFlow<Session?>(session("srv-1"))
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val mediaRepository: MediaRepository = mockk()
        coEvery { mediaRepository.getItem(versionId) } returnsMany
            listOf(
                versionDto(versionId, "Server1", 1_000L),
                versionDto(versionId, "Server2", 2_000L),
            )

        val loader = VersionDetailsLoader(mediaRepository, sessionManager)
        val first = loader.chapters(versionId)
        assertEquals("Server1", first?.first()?.name)

        sessionFlow.value = session("srv-2")
        assertNull(loader.cachedChapters(versionId))
        val second = loader.chapters(versionId)
        assertEquals("Server2", second?.first()?.name)
        coVerify(exactly = 2) { mediaRepository.getItem(versionId) }
    }
}
