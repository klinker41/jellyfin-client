package com.makd.afinity.ui.components.mediainfo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaInfoFormatTest {

    @Test
    fun channelLabelMapsStandardCountsWhenLayoutIsNull() {
        assertEquals("1.0", channelLabel(layout = null, channels = 1))
        assertEquals("2.0", channelLabel(layout = null, channels = 2))
        assertEquals("5.1", channelLabel(layout = null, channels = 6))
        assertEquals("7.1", channelLabel(layout = null, channels = 8))
        assertNull(channelLabel(layout = null, channels = 4))
        assertNull(channelLabel(layout = null, channels = null))
    }

    @Test
    fun channelLabelPrefersExplicitLayoutOverChannelCount() {
        assertEquals("7.1", channelLabel(layout = "7.1(side)", channels = 6))
        assertEquals("5.1", channelLabel(layout = "5.1(side)", channels = 2))
        assertEquals("2.1", channelLabel(layout = "2.1", channels = 2))
        assertEquals("2.0", channelLabel(layout = "Stereo", channels = 6))
        assertEquals("1.0", channelLabel(layout = "Mono", channels = 2))
        assertEquals("quad", channelLabel(layout = "quad", channels = 6))
    }
}
