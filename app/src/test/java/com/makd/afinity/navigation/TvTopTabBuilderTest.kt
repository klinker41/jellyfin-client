package com.makd.afinity.navigation

import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.media.AfinityCollection
import com.makd.afinity.data.models.media.AfinityImages
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class TvTopTabBuilderTest {

    private fun library(name: String, type: CollectionType) =
        AfinityCollection(
            id = UUID.randomUUID(),
            name = name,
            type = type,
            images = AfinityImages(),
            providerIds = emptyMap(),
            externalUrls = null,
        )

    @Test
    fun ordersHomeThenLibrariesThenLiveTvThenFavorites() {
        val movies = library("Movies", CollectionType.Movies)
        val music = library("Music", CollectionType.Music)
        val shows = library("Shows", CollectionType.TvShows)

        val tabs =
            buildTvTopTabs(
                homeLabel = "Home",
                liveTvLabel = "Live TV",
                favoritesLabel = "Favorites",
                libraries = listOf(movies, music, shows),
                isOffline = false,
                hasLiveTvAccess = true,
                favoritesCount = 3,
            )

        assertEquals(
            listOf("Home", "Movies", "Music", "Shows", "Live TV", "Favorites"),
            tabs.map { it.label },
        )
        assertEquals(
            listOf(
                HomeKey,
                Destination.libraryKey(movies),
                Destination.libraryKey(music),
                Destination.libraryKey(shows),
                LiveTvKey,
                FavoritesKey,
            ),
            tabs.map { it.key },
        )
    }

    @Test
    fun hidesLiveTvAndFavoritesWhenOfflineOrUnavailable() {
        val movies = library("Movies", CollectionType.Movies)

        val offlineTabs =
            buildTvTopTabs(
                homeLabel = "Home",
                liveTvLabel = "Live TV",
                favoritesLabel = "Favorites",
                libraries = listOf(movies),
                isOffline = true,
                hasLiveTvAccess = true,
                favoritesCount = 5,
            )
        assertEquals(listOf("Home", "Movies"), offlineTabs.map { it.label })

        val noExtrasTabs =
            buildTvTopTabs(
                homeLabel = "Home",
                liveTvLabel = "Live TV",
                favoritesLabel = "Favorites",
                libraries = listOf(movies),
                isOffline = false,
                hasLiveTvAccess = false,
                favoritesCount = 0,
            )
        assertEquals(listOf("Home", "Movies"), noExtrasTabs.map { it.label })
    }
}
