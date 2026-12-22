package com.makd.afinity.ui.search

import com.makd.afinity.data.models.media.AfinityItem

class SearchActions(
    val onBackClick: () -> Unit,
    val onItemClick: (AfinityItem) -> Unit,
    val onGenreClick: (String) -> Unit,
    val onSeriesClick: (String) -> Unit,
    val onPersonClick: (String) -> Unit,
    val onMusicAlbumClick: (String) -> Unit,
    val onMusicArtistClick: (String) -> Unit,
    val onMusicPlaylistClick: (String) -> Unit,
)
