package com.makd.afinity.ui.home

import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityPerson
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.ui.downloads.DownloadedCategory

class HomeActions(
    val onItemClick: (AfinityItem) -> Unit,
    val onPlayClick: (AfinityItem) -> Unit,
    val onProfileClick: () -> Unit,
    val onSearchClick: () -> Unit,
    val onServerManagementClick: () -> Unit,
    val onDownloadedCategoryClick: (DownloadedCategory) -> Unit,
    val onMusicAlbumClick: (String) -> Unit,
    val onOpenMusicPlayer: () -> Unit,
    val onSeriesClick: (String) -> Unit,
    val onPersonClick: (AfinityPerson) -> Unit,
    val onPodcastEpisodeClick: (String) -> Unit = {},
    val onPlayAudiobook: (AfinityAudiobook) -> Unit = onItemClick,
    val onPlayPodcast: (AfinityTrack) -> Unit = {},
    val onOpenYourYear: (Int) -> Unit = {},
)
