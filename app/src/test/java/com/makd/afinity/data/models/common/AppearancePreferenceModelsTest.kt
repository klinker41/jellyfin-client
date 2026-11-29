package com.makd.afinity.data.models.common

import org.junit.Assert.assertEquals
import org.junit.Test

class AppearancePreferenceModelsTest {

    @Test
    fun `CardSize fromValue parses all entries and falls back to SMALL`() {
        CardSize.entries.forEach { size -> assertEquals(size, CardSize.fromValue(size.value)) }
        assertEquals(CardSize.SMALL, CardSize.fromValue(""))
        assertEquals(CardSize.SMALL, CardSize.fromValue("unknown"))
    }

    @Test
    fun `DetailLayout fromValue parses all entries and falls back to MODERN`() {
        DetailLayout.entries.forEach { layout ->
            assertEquals(layout, DetailLayout.fromValue(layout.value))
        }
        assertEquals(DetailLayout.MODERN, DetailLayout.fromValue(""))
        assertEquals(DetailLayout.MODERN, DetailLayout.fromValue("unknown"))
    }
}
