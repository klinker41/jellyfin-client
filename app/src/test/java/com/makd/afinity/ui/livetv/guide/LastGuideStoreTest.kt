package com.makd.afinity.ui.livetv.guide

import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.livetv.AfinityChannel
import com.makd.afinity.data.models.livetv.AfinityProgram
import com.makd.afinity.data.models.livetv.ChannelSortOrder
import com.makd.afinity.data.models.livetv.ChannelType
import com.makd.afinity.data.models.media.AfinityImages
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.ui.livetv.ChannelListQuery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LastGuideStoreTest {

    private val query =
        ChannelListQuery(
            sortOrder = ChannelSortOrder.NUMBER,
            favoritesFirst = true,
            favoritesOnly = false,
            categories = null,
        )

    private fun testChannel(id: UUID, name: String): AfinityChannel =
        AfinityChannel(
            id = id,
            name = name,
            images = AfinityImages(),
            channelNumber = "1",
            channelType = ChannelType.TV,
            serviceName = null,
        )

    @Test
    fun `save and find return guide for same owner inside 12h window`() {
        val userId = testUuid(1)
        val sessionFlow =
            MutableStateFlow<Session?>(Session("srv-1", userId, "https://jf.example.com"))
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val store = LastGuideStore(sessionManager)
        val owner = store.currentOwner()!!
        val channel = testChannel(testUuid(10), "One")
        val program: AfinityProgram = mockk(relaxed = true)
        val start = currentHour()
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val tomorrow = today.plusDays(1)

        val state =
            LiveTvGuideUiState(
                epgChannels = listOf(channel),
                epgPrograms = mapOf(channel.id to listOf(program)),
                epgStartTime = start,
                days = listOf(yesterday, today, tomorrow),
                isEpgLoading = true,
            )

        store.save(owner = owner, query = query, isPartialList = true, state = state)

        assertNotNull(store.find(owner, start))
        val found = store.find(owner, start.plusHours(11))
        assertNotNull(found)
        assertEquals(owner, found!!.owner)
        assertEquals(query, found.query)
        assertEquals(true, found.isPartialList)

        val uiState = found.toUiState()
        assertFalse(uiState.isEpgLoading)
        assertEquals(listOf(today, tomorrow), uiState.days)
        assertEquals(listOf(channel), uiState.epgChannels)
        assertSame(program, uiState.epgPrograms[channel.id]?.single())

        assertNull(store.find(owner, start.minusHours(1)))
        assertNull(store.find(owner, start.plusHours(12)))
        assertNull(store.find(GuideOwner("srv-2", userId), start))
    }

    @Test
    fun `save ignores mismatched owner, non-today selectedDay, and empty matching programs`() {
        val userId = testUuid(1)
        val sessionFlow =
            MutableStateFlow<Session?>(Session("srv-1", userId, "https://jf.example.com"))
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val store = LastGuideStore(sessionManager)
        val owner = store.currentOwner()!!
        val channel = testChannel(testUuid(10), "One")
        val program: AfinityProgram = mockk(relaxed = true)
        val start = currentHour()

        store.save(
            owner = GuideOwner("srv-other", userId),
            query = query,
            isPartialList = false,
            state =
                LiveTvGuideUiState(
                    epgChannels = listOf(channel),
                    epgPrograms = mapOf(channel.id to listOf(program)),
                    epgStartTime = start,
                ),
        )
        assertNull(store.find(owner, start))

        store.save(
            owner = owner,
            query = query,
            isPartialList = false,
            state =
                LiveTvGuideUiState(
                    epgChannels = listOf(channel),
                    epgPrograms = mapOf(channel.id to listOf(program)),
                    epgStartTime = start.plusDays(1),
                ),
        )
        assertNull(store.find(owner, start.plusDays(1)))

        store.save(
            owner = owner,
            query = query,
            isPartialList = false,
            state =
                LiveTvGuideUiState(
                    epgChannels = listOf(channel),
                    epgPrograms = mapOf(testUuid(99) to listOf(program)),
                    epgStartTime = start,
                ),
        )
        assertNull(store.find(owner, start))
    }
}
