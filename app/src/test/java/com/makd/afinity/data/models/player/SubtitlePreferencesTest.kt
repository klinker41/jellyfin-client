package com.makd.afinity.data.models.player

import android.graphics.Color
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitlePreferencesTest {

    @Test
    fun `defaults use white text with black drop shadow and transparent window`() {
        val defaults = SubtitlePreferences.DEFAULT

        assertEquals(Color.WHITE, defaults.textColor)
        assertEquals(1.0f, defaults.textSize, 0.0001f)
        assertEquals(false, defaults.bold)
        assertEquals(SubtitleOutlineStyle.DROP_SHADOW, defaults.outlineStyle)
        assertEquals(Color.BLACK, defaults.outlineColor)
        assertEquals(Color.TRANSPARENT, defaults.windowColor)
    }

    @Test
    @OptIn(UnstableApi::class)
    fun `toExoPlayerEdgeType maps all outline styles`() {
        assertEquals(
            CaptionStyleCompat.EDGE_TYPE_NONE,
            SubtitleOutlineStyle.NONE.toExoPlayerEdgeType(),
        )
        assertEquals(
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            SubtitleOutlineStyle.OUTLINE.toExoPlayerEdgeType(),
        )
        assertEquals(
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
            SubtitleOutlineStyle.DROP_SHADOW.toExoPlayerEdgeType(),
        )
        assertEquals(
            CaptionStyleCompat.EDGE_TYPE_RAISED,
            SubtitleOutlineStyle.RAISED.toExoPlayerEdgeType(),
        )
        assertEquals(
            CaptionStyleCompat.EDGE_TYPE_DEPRESSED,
            SubtitleOutlineStyle.DEPRESSED.toExoPlayerEdgeType(),
        )
    }

    @Test
    fun `fromString parses valid styles and falls back to DROP_SHADOW`() {
        SubtitleOutlineStyle.entries.forEach { style ->
            assertEquals(style, SubtitleOutlineStyle.fromString(style.name))
        }
        assertEquals(
            SubtitleOutlineStyle.DROP_SHADOW,
            SubtitleOutlineStyle.fromString("BACKGROUND_BOX"),
        )
        assertEquals(SubtitleOutlineStyle.DROP_SHADOW, SubtitleOutlineStyle.fromString(""))
        assertEquals(SubtitleOutlineStyle.DROP_SHADOW, SubtitleOutlineStyle.fromString("UNKNOWN"))
    }

    @Test
    fun `toExoPlayerFractionalSize scales base size by textSize`() {
        assertEquals(0.0625f, SubtitlePreferences.DEFAULT.toExoPlayerFractionalSize(), 0.0001f)
        assertEquals(
            0.09375f,
            SubtitlePreferences(textSize = 1.5f).toExoPlayerFractionalSize(),
            0.0001f,
        )
    }
}
