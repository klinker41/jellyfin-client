package com.makd.afinity.homebutton

import android.app.Application
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HomeReplacementRobolectricTest {

    @Test
    fun homeScreenComponentTargetsTvLauncherAlias() {
        val context = mockk<Context>()
        every { context.packageName } returns "xyz.klinker.jellyfin"

        val component = homeScreenComponent(context)

        assertEquals("xyz.klinker.jellyfin", component.packageName)
        assertEquals("com.makd.afinity.TvLauncherAlias", component.className)
    }
}
