package com.makd.afinity.navigation

import android.net.Uri
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.ui.settings.SettingsPaneDestination
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.net.URLEncoder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class DestinationRouteTest {

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        every { Uri.encode(any()) } answers
            {
                URLEncoder.encode(firstArg<String>(), "UTF-8").replace("+", "%20")
            }
    }

    @After
    fun tearDown() {
        unmockkStatic(Uri::class)
    }

    @Test
    fun libraryRouteDispatchesMusicAndVideoLibrariesAndEscapesSlashes() {
        val movies =
            testCollection(id = testUuid(1), name = "Action/Sci-Fi", type = CollectionType.Movies)
        val music =
            testCollection(id = testUuid(2), name = "Lossless/FLAC", type = CollectionType.Music)

        assertEquals(
            "library_content/${testUuid(1)}/Action%2FSci-Fi",
            Destination.createLibraryRoute(movies),
        )
        assertEquals(
            "music/library/${testUuid(2)}/Lossless%2FFLAC",
            Destination.createLibraryRoute(music),
        )
        assertEquals(
            "music/library/${testUuid(2)}/Lossless%2FFLAC/browse/albums",
            Destination.createMusicBrowseRoute(testUuid(2).toString(), "Lossless/FLAC", "albums"),
        )
    }

    @Test
    fun playerItemDetailAndPlaylistRoutesBuildExpectedQueryStrings() {
        assertEquals("player/m1/s1", Destination.createPlayerRoute("m1", "s1"))
        assertEquals(
            "player/m1/s1?audioStreamIndex=2&subtitleStreamIndex=4&startPositionMs=12000",
            Destination.createPlayerRoute(
                itemId = "m1",
                mediaSourceId = "s1",
                audioStreamIndex = 2,
                subtitleStreamIndex = 4,
                startPositionMs = 12_000L,
            ),
        )
        // startPositionMs = 0 is omitted.
        assertEquals(
            "player/m1/s1?audioStreamIndex=1",
            Destination.createPlayerRoute("m1", "s1", audioStreamIndex = 1, startPositionMs = 0L),
        )

        assertEquals("item_detail/i1", Destination.createItemDetailRoute("i1"))
        assertEquals(
            "item_detail/i1?itemType=Movie&seriesId=s9",
            Destination.createItemDetailRoute("i1", itemType = "Movie", seriesId = "s9"),
        )
        assertEquals(
            "item_detail/season1?itemType=Season&seriesId=show1",
            Destination.createEpisodeListRoute("season1", "Season 1", "show1"),
        )
        assertEquals("playlist/p1?audioOnly=false", Destination.createPlaylistRoute("p1"))
        assertEquals(
            "playlist/p1?audioOnly=true",
            Destination.createPlaylistRoute("p1", audioOnly = true),
        )
    }

    @Test
    fun musicGenreAndFolderRoutesEncodeSpecialCharactersAndOptionalParams() {
        val genreId = testUuid(10)
        val libraryId = testUuid(20)
        assertEquals("music/genre/Rock%2FRoll", Destination.createMusicGenreRoute("Rock/Roll"))
        assertEquals(
            "music/genre/Jazz?imageUrl=https%3A%2F%2Fimg%2Fa+b.jpg&genreId=$genreId&libraryId=$libraryId",
            Destination.createMusicGenreRoute(
                genreName = "Jazz",
                imageUrl = "https://img/a b.jpg",
                genreId = genreId,
                libraryId = libraryId,
            ),
        )

        assertEquals(
            "folder_content/f1/My+Folder%2F2025",
            Destination.createFolderContentRoute("f1", "My Folder/2025", gallery = false),
        )
        assertEquals(
            "folder_content/f1/Photos?gallery=true",
            Destination.createFolderContentRoute("f1", "Photos", gallery = true),
        )
    }

    @Test
    fun audiobookshelfPlayerRoutesFormatProperly() {
        assertEquals(
            "audiobookshelf/player/item1?source=jellyfin",
            Destination.createAudiobookshelfPlayerRoute("item1"),
        )
        assertEquals(
            "audiobookshelf/player/item1",
            Destination.createAudiobookshelfPlayerRoute("item1", source = null),
        )
        assertEquals(
            "audiobookshelf/player/item1?source=jellyfin&autoPlay=true",
            Destination.createAudiobookshelfPlayerRoute(
                itemId = "item1",
                source = Destination.AUDIOBOOK_SOURCE_JELLYFIN,
                autoPlay = true,
            ),
        )
        assertEquals(
            "audiobookshelf/player/item1?startPosition=42.5&source=jellyfin",
            Destination.createAudiobookshelfPlayerRoute(
                itemId = "item1",
                startPosition = 42.5,
                source = Destination.AUDIOBOOK_SOURCE_JELLYFIN,
            ),
        )
        assertEquals(
            "audiobookshelf/player/ep1?source=podcast&autoPlay=true",
            Destination.createAudiobookshelfPlayerRoute(
                itemId = "ep1",
                source = Destination.AUDIOBOOK_SOURCE_PODCAST,
                autoPlay = true,
            ),
        )

        assertEquals(
            "studio_content/A24%2FFilms",
            Destination.createStudioContentRoute("A24/Films"),
        )
        assertEquals(
            "genre_results/Action%2FComedy",
            Destination.createGenreResultsRoute("Action/Comedy"),
        )
        assertEquals("settings", Destination.createSettingsRoute())
        assertEquals("settings?page=downloads", Destination.createSettingsRoute("downloads"))
        assertEquals("login", Destination.createLoginRoute())
        assertEquals(
            "login?serverUrl=https://jf.local",
            Destination.createLoginRoute("https://jf.local"),
        )
        assertEquals(
            "photo_viewer/p1/s1?sortBy=Date&desc=true",
            Destination.createPhotoViewerRoute("p1", "s1", "Date", true),
        )
    }

    @Test
    fun staticAndSimpleDynamicRoutesReturnExpectedStrings() {
        assertEquals("home", Destination.HOME.route)
        assertEquals("live_tv/program/p1", Destination.createLiveTvProgramRoute("p1"))
        assertEquals("live_tv/channel/c1", Destination.createLiveTvChannelRoute("c1"))
        assertEquals("person/p9", Destination.createPersonRoute("p9"))
        assertEquals(
            "custom_section_content/cs1",
            Destination.createCustomSectionContentRoute("cs1"),
        )
        assertEquals("book/b1", Destination.createBookDetailRoute("b1"))
        assertEquals("book/b1/read", Destination.createBookReaderRoute("b1"))
        assertEquals("audiobook/ab9", Destination.createAudiobookDetailRoute("ab9"))
        assertEquals("music/album/al1", Destination.createMusicAlbumRoute("al1"))
        assertEquals("music/artist/ar1", Destination.createMusicArtistRoute("ar1"))
        assertEquals(
            "favorites_category/Movies",
            Destination.createFavoritesCategoryRoute("Movies"),
        )
        assertEquals(
            "downloaded_category/Shows",
            Destination.createDownloadedCategoryRoute("Shows"),
        )
        assertEquals(Destination.SEARCH_ROUTE, Destination.createSearchRoute())
    }

    @Test
    fun settingsPaneFromPageKeyParsesKnownAndUnknownKeys() {
        assertEquals(
            SettingsPaneDestination.Downloads,
            SettingsPaneDestination.fromPageKey(SettingsPaneDestination.PAGE_DOWNLOADS),
        )
        assertEquals(
            SettingsPaneDestination.ServerManagement,
            SettingsPaneDestination.fromPageKey(SettingsPaneDestination.PAGE_SERVER_MANAGEMENT),
        )
        assertNull(SettingsPaneDestination.fromPageKey("unknown"))
        assertNull(SettingsPaneDestination.fromPageKey(null))
    }
}
