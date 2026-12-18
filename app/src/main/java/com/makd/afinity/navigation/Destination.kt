package com.makd.afinity.navigation

import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import com.makd.afinity.R
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.media.AfinityCollection

enum class Destination(
    val key: NavKey,
    @param:StringRes val titleRes: Int,
    val selectedIconRes: Int,
    val unselectedIconRes: Int,
) {
    HOME(
        key = HomeKey,
        titleRes = R.string.nav_home,
        selectedIconRes = R.drawable.ic_home_filled,
        unselectedIconRes = R.drawable.ic_home,
    ),
    LIVE_TV(
        key = LiveTvKey,
        titleRes = R.string.livetv_title,
        selectedIconRes = R.drawable.ic_live_tv_filled_nav,
        unselectedIconRes = R.drawable.ic_live_tv_nav,
    ),
    FAVORITES(
        key = FavoritesKey,
        titleRes = R.string.favorites_title,
        selectedIconRes = R.drawable.ic_favorite_filled,
        unselectedIconRes = R.drawable.ic_favorite,
    );

    companion object {
        const val AUDIOBOOK_SOURCE_JELLYFIN = "jellyfin"
        const val AUDIOBOOK_SOURCE_PODCAST = "podcast"

        fun libraryKey(library: AfinityCollection): NavKey =
            if (library.type == CollectionType.Music) {
                MusicLibraryKey(libraryId = library.id.toString(), libraryName = library.name)
            } else {
                LibraryContentKey(libraryId = library.id.toString(), libraryName = library.name)
            }
    }
}
