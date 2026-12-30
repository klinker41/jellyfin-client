package com.makd.afinity.data.models.media

import com.makd.afinity.testutil.TestMediaFixtures.testSource
import com.makd.afinity.ui.item.components.resolutionLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AfinitySourceGroupingTest {

    @Test
    fun `haveGroupedVersion detects grouped source`() {
        assertFalse(emptyList<AfinitySource>().haveGroupedVersion)
        assertFalse(listOf(testSource(id = "a")).haveGroupedVersion)
        assertTrue(
            listOf(
                    testSource(id = "a"),
                    testSource(id = "b").copy(isGrouped = true),
                )
                .haveGroupedVersion,
        )
    }

    @Test
    fun `resolutionLabel maps height boundaries`() {
        assertEquals("480p", resolutionLabel(480))
        assertEquals("720p", resolutionLabel(720))
        assertEquals("1080p", resolutionLabel(1080))
        assertEquals("4K", resolutionLabel(2160))
        assertEquals("8K", resolutionLabel(4320))
    }
}
