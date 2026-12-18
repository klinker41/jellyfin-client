package com.makd.afinity.navigation

import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.ui.settings.SettingsPaneDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationRouteTest {

    @Test
    fun libraryKeyDispatchesMusicAndVideoLibraries() {
        val movies =
            testCollection(id = testUuid(1), name = "Action/Sci-Fi", type = CollectionType.Movies)
        val music =
            testCollection(id = testUuid(2), name = "Lossless/FLAC", type = CollectionType.Music)

        assertEquals(
            LibraryContentKey(libraryId = testUuid(1).toString(), libraryName = "Action/Sci-Fi"),
            Destination.libraryKey(movies),
        )
        assertEquals(
            MusicLibraryKey(libraryId = testUuid(2).toString(), libraryName = "Lossless/FLAC"),
            Destination.libraryKey(music),
        )
    }

    @Test
    fun topLevelDestinationsMapToExpectedNavKeys() {
        assertEquals(HomeKey, Destination.HOME.key)
        assertEquals(LiveTvKey, Destination.LIVE_TV.key)
        assertEquals(FavoritesKey, Destination.FAVORITES.key)
        assertEquals("jellyfin", Destination.AUDIOBOOK_SOURCE_JELLYFIN)
        assertEquals("podcast", Destination.AUDIOBOOK_SOURCE_PODCAST)
    }

    @Test
    fun settingsDetailKeysIdentifySettingsDetailRoutes() {
        assertTrue(SettingsSectionKey(SettingsPaneDestination.Downloads).isSettingsDetail())
        assertTrue(SettingsSectionKey(SettingsPaneDestination.ServerManagement).isSettingsDetail())
        assertTrue(AddEditServerKey().isSettingsDetail())
        assertFalse(SettingsKey.isSettingsDetail())
        assertFalse(HomeKey.isSettingsDetail())
    }
}
