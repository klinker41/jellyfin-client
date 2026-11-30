package com.makd.afinity.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPipHelperTest {

    @Test
    fun `safeSetPictureInPictureParams forwards params and returns true on success`() {
        val activity = mockk<Activity>()
        val params = mockk<PictureInPictureParams>()
        every { activity.setPictureInPictureParams(params) } just Runs

        val result = activity.safeSetPictureInPictureParams(params)

        assertTrue(result)
        verify(exactly = 1) { activity.setPictureInPictureParams(params) }
    }

    @Test
    fun `safeSetPictureInPictureParams catches IllegalStateException and returns false`() {
        val activity = mockk<Activity>()
        val params = mockk<PictureInPictureParams>()
        every { activity.setPictureInPictureParams(params) } throws
            IllegalStateException("Current activity does not support picture-in-picture.")

        val result = activity.safeSetPictureInPictureParams(params)

        assertFalse(result)
    }

    @Test
    fun `safeSetPictureInPictureParams catches IllegalArgumentException and returns false`() {
        val activity = mockk<Activity>()
        val params = mockk<PictureInPictureParams>()
        every { activity.setPictureInPictureParams(params) } throws
            IllegalArgumentException("Invalid PiP params")

        val result = activity.safeSetPictureInPictureParams(params)

        assertFalse(result)
    }

    @Test
    fun `safeEnterPictureInPictureMode mirrors framework boolean return value`() {
        val activity = mockk<Activity>()
        val params = mockk<PictureInPictureParams>()
        every { activity.enterPictureInPictureMode(params) } returnsMany listOf(true, false)

        assertTrue(activity.safeEnterPictureInPictureMode(params))
        assertFalse(activity.safeEnterPictureInPictureMode(params))
        verify(exactly = 2) { activity.enterPictureInPictureMode(params) }
    }

    @Test
    fun `safeEnterPictureInPictureMode catches IllegalStateException and returns false`() {
        val activity = mockk<Activity>()
        val params = mockk<PictureInPictureParams>()
        every { activity.enterPictureInPictureMode(params) } throws
            IllegalStateException("Current activity does not support picture-in-picture.")

        val result = activity.safeEnterPictureInPictureMode(params)

        assertFalse(result)
    }

    @Test
    fun `safeEnterPictureInPictureMode catches IllegalArgumentException and returns false`() {
        val activity = mockk<Activity>()
        val params = mockk<PictureInPictureParams>()
        every { activity.enterPictureInPictureMode(params) } throws
            IllegalArgumentException("Invalid PiP params")

        val result = activity.safeEnterPictureInPictureMode(params)

        assertFalse(result)
    }
}
