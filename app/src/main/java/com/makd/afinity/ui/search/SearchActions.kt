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
)
