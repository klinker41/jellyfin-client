package com.makd.afinity.ui.search

import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityPerson
import com.makd.afinity.data.models.music.AfinityArtist

class SearchActions(
    val onBackClick: () -> Unit,
    val onItemClick: (AfinityItem) -> Unit,
    val onGenreClick: (String) -> Unit,
    val onSeriesClick: (String) -> Unit,
    val onPersonClick: (AfinityPerson) -> Unit,
    val onMusicAlbumClick: (String) -> Unit,
    val onMusicArtistClick: (AfinityArtist) -> Unit,
    val onMusicPlaylistClick: (String) -> Unit,
) {
    fun rememberingSearch(rememberSearch: () -> Unit): SearchActions {
        fun <T> ((T) -> Unit).afterRemembering(): (T) -> Unit = { value ->
            rememberSearch()
            this(value)
        }
        return SearchActions(
            onBackClick = onBackClick,
            onItemClick = onItemClick.afterRemembering(),
            onGenreClick = onGenreClick,
            onSeriesClick = onSeriesClick,
            onPersonClick = onPersonClick,
            onMusicAlbumClick = onMusicAlbumClick.afterRemembering(),
            onMusicArtistClick = onMusicArtistClick.afterRemembering(),
            onMusicPlaylistClick = onMusicPlaylistClick.afterRemembering(),
        )
    }
}
