package com.makd.afinity.ui.player.utils

import android.content.Context
import android.media.AudioManager
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeManagerTest {

    private fun createVolumeManager(currentVolume: Int, maxVolume: Int): VolumeManager {
        val audioManager = mockk<AudioManager>()
        every { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) } returns currentVolume
        every { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) } returns maxVolume

        val context = mockk<Context>()
        every { context.getSystemService(Context.AUDIO_SERVICE) } returns audioManager

        return VolumeManager(context)
    }

    @Test
    fun `getCurrentVolume returns zero when maxVolume is zero or negative`() {
        assertEquals(0, createVolumeManager(currentVolume = 5, maxVolume = 0).getCurrentVolume())
        assertEquals(0, createVolumeManager(currentVolume = 5, maxVolume = -1).getCurrentVolume())
    }

    @Test
    fun `getCurrentVolume returns zero when currentVolume is zero`() {
        assertEquals(0, createVolumeManager(currentVolume = 0, maxVolume = 15).getCurrentVolume())
    }

    @Test
    fun `getCurrentVolume returns 100 when currentVolume equals maxVolume`() {
        assertEquals(
            100,
            createVolumeManager(currentVolume = 15, maxVolume = 15).getCurrentVolume(),
        )
    }

    @Test
    fun `getCurrentVolume rounds up integer percentage`() {
        assertEquals(7, createVolumeManager(currentVolume = 1, maxVolume = 15).getCurrentVolume())
        assertEquals(47, createVolumeManager(currentVolume = 7, maxVolume = 15).getCurrentVolume())
        assertEquals(94, createVolumeManager(currentVolume = 14, maxVolume = 15).getCurrentVolume())
    }
}
