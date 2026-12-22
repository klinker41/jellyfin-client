package com.makd.afinity.navigation

import com.makd.afinity.data.models.media.AfinityCollection
import com.makd.afinity.ui.components.TvTopTab

internal fun buildTvTopTabs(
    homeLabel: String,
    liveTvLabel: String,
    favoritesLabel: String,
    libraries: List<AfinityCollection>,
    isOffline: Boolean,
    hasLiveTvAccess: Boolean,
    favoritesCount: Int,
): List<TvTopTab> = buildList {
    add(TvTopTab(key = HomeKey, label = homeLabel))
    libraries.forEach { library ->
        add(TvTopTab(key = Destination.libraryKey(library), label = library.name))
    }
    if (!isOffline && hasLiveTvAccess) {
        add(TvTopTab(key = LiveTvKey, label = liveTvLabel))
    }
    if (!isOffline && favoritesCount != 0) {
        add(TvTopTab(key = FavoritesKey, label = favoritesLabel))
    }
}
