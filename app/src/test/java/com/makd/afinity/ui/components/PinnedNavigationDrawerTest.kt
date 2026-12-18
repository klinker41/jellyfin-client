package com.makd.afinity.ui.components

import androidx.compose.ui.unit.dp
import com.makd.afinity.navigation.AudiobookshelfPlayerKey
import com.makd.afinity.navigation.BookDetailKey
import com.makd.afinity.navigation.BookReaderKey
import com.makd.afinity.navigation.HomeKey
import com.makd.afinity.navigation.ItemDetailKey
import com.makd.afinity.navigation.LibraryContentKey
import com.makd.afinity.navigation.LoginKey
import com.makd.afinity.navigation.MusicAlbumKey
import com.makd.afinity.navigation.MusicPlayerKey
import com.makd.afinity.navigation.PersonKey
import com.makd.afinity.navigation.PhotoViewerKey
import com.makd.afinity.navigation.SearchKey
import com.makd.afinity.navigation.SettingsKey
import com.makd.afinity.navigation.SplashKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinnedNavigationDrawerTest {

    @Test
    fun `pinned drawer dimensions are slimmer than modal rail and inset by 16dp`() {
        assertEquals(240.dp, PinnedDrawerWidth)
        assertTrue(PinnedDrawerWidth < 360.dp)
        assertEquals(16.dp, PinnedDrawerInset)
        assertEquals(24.dp, PinnedDrawerCornerRadius)
        assertEquals(256.dp, PinnedDrawerStartOccupancy)
    }

    @Test
    fun `computePinnedDrawerTopInset stays below status bar or falls back to 16dp`() {
        assertEquals(16.dp, computePinnedDrawerTopInset(0.dp))
        assertEquals(16.dp, computePinnedDrawerTopInset(8.dp))
        assertEquals(16.dp, computePinnedDrawerTopInset(16.dp))
        assertEquals(36.dp, computePinnedDrawerTopInset(36.dp))
    }

    @Test
    fun `computePinnedDrawerBottomInset adds 16dp above tappable bottom inset`() {
        assertEquals(16.dp, computePinnedDrawerBottomInset(0.dp))
        assertEquals(64.dp, computePinnedDrawerBottomInset(48.dp))
    }

    @Test
    fun `shouldPinNavigationDrawer returns false for phones and folded cover screens`() {
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 411.dp,
                windowHeight = 891.dp,
            ),
        )
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 344.dp,
                windowHeight = 840.dp,
            ),
        )
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 380.dp,
                windowHeight = 880.dp,
            ),
        )
    }

    @Test
    fun `shouldPinNavigationDrawer returns false for compact-height phone landscape`() {
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 891.dp,
                windowHeight = 411.dp,
            ),
        )
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 880.dp,
                windowHeight = 380.dp,
            ),
        )
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 891.dp,
                windowHeight = 499.dp,
            ),
        )
    }

    @Test
    fun `shouldPinNavigationDrawer returns false for narrow split-screen windows`() {
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 599.dp,
                windowHeight = 841.dp,
            ),
        )
    }

    @Test
    fun `shouldPinNavigationDrawer returns true for unfolded foldables and tablets`() {
        assertTrue(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 600.dp,
                windowHeight = 841.dp,
            ),
        )
        assertTrue(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 673.dp,
                windowHeight = 841.dp,
            ),
        )
        assertTrue(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 827.dp,
                windowHeight = 853.dp,
            ),
        )
        assertTrue(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 841.dp,
                windowHeight = 673.dp,
            ),
        )
        assertTrue(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 841.dp,
                windowHeight = 500.dp,
            ),
        )
        assertTrue(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 800.dp,
                windowHeight = 1280.dp,
            ),
        )
        assertTrue(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 1280.dp,
                windowHeight = 800.dp,
            ),
        )
    }

    @Test
    fun `shouldPinNavigationDrawer returns false when drawer setting is disabled`() {
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = false,
                windowWidth = 673.dp,
                windowHeight = 841.dp,
            ),
        )
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = false,
                windowWidth = 1280.dp,
                windowHeight = 800.dp,
            ),
        )
    }

    @Test
    fun `shouldPinNavigationDrawer returns false in television mode even on large screens`() {
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 960.dp,
                windowHeight = 540.dp,
                isTelevision = true,
            ),
        )
        assertFalse(
            shouldPinNavigationDrawer(
                navigationDrawerEnabled = true,
                windowWidth = 1920.dp,
                windowHeight = 1080.dp,
                isTelevision = true,
            ),
        )
    }

    @Test
    fun `computeClampedTintAlpha clamps out-of-range values`() {
        assertEquals(0f, computeClampedTintAlpha(-0.5f), 0.0001f)
        assertEquals(
            DefaultPinnedDrawerTintAlpha,
            computeClampedTintAlpha(DefaultPinnedDrawerTintAlpha),
            0.0001f,
        )
        assertEquals(1f, computeClampedTintAlpha(1.5f), 0.0001f)
    }

    @Test
    fun `shouldHidePinnedDrawerForKey keeps drawer visible on sub-screens and hides on auth and players`() {
        assertFalse(shouldHidePinnedDrawerForKey(HomeKey))
        assertFalse(shouldHidePinnedDrawerForKey(LibraryContentKey("lib", "Movies")))
        assertFalse(shouldHidePinnedDrawerForKey(ItemDetailKey("item-1")))
        assertFalse(shouldHidePinnedDrawerForKey(ItemDetailKey("season-1", itemType = "Season")))
        assertFalse(shouldHidePinnedDrawerForKey(PersonKey("person-1")))
        assertFalse(shouldHidePinnedDrawerForKey(SearchKey))
        assertFalse(shouldHidePinnedDrawerForKey(SettingsKey))
        assertFalse(shouldHidePinnedDrawerForKey(BookDetailKey("book-1")))
        assertFalse(shouldHidePinnedDrawerForKey(MusicAlbumKey("album-1")))

        assertTrue(shouldHidePinnedDrawerForKey(null))
        assertTrue(shouldHidePinnedDrawerForKey(SplashKey))
        assertTrue(shouldHidePinnedDrawerForKey(LoginKey()))
        assertTrue(shouldHidePinnedDrawerForKey(MusicPlayerKey))
        assertTrue(shouldHidePinnedDrawerForKey(BookReaderKey("book-1")))
        assertTrue(
            shouldHidePinnedDrawerForKey(
                PhotoViewerKey(
                    parentId = "p",
                    startId = "s",
                    sortBy = "NAME",
                    descending = false,
                ),
            ),
        )
        assertTrue(shouldHidePinnedDrawerForKey(AudiobookshelfPlayerKey("item-123")))
    }
}
