package com.makd.afinity.ui.library

import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityFolder
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityPhoto
import com.makd.afinity.data.models.media.AfinityPhotoAlbum

internal fun dispatchLibraryGridClick(
    item: AfinityItem,
    onEpisodeClick: (AfinityEpisode) -> Unit,
    onFolderClick: (AfinityItem, Boolean) -> Unit,
    onItemClick: (AfinityItem) -> Unit,
) {
    when (item) {
        is AfinityEpisode -> onEpisodeClick(item)
        is AfinityFolder -> onFolderClick(item, false)
        else -> onItemClick(item)
    }
}

internal fun dispatchGalleryItemClick(
    item: AfinityItem,
    onPhotoClick: (AfinityPhoto) -> Unit,
    onFolderClick: (AfinityItem, Boolean) -> Unit,
    onItemClick: (AfinityItem) -> Unit,
) {
    when (item) {
        is AfinityPhoto -> onPhotoClick(item)
        is AfinityPhotoAlbum,
        is AfinityFolder -> onFolderClick(item, true)
        else -> onItemClick(item)
    }
}
