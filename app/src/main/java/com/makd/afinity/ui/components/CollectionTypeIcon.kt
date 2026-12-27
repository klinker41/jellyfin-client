package com.makd.afinity.ui.components

import androidx.annotation.DrawableRes
import com.makd.afinity.R
import com.makd.afinity.data.models.common.CollectionType

@get:DrawableRes
val CollectionType.iconRes: Int
    get() =
        when (this) {
            CollectionType.Movies -> R.drawable.ic_movie
            CollectionType.TvShows -> R.drawable.ic_tv
            CollectionType.Music -> R.drawable.ic_music
            CollectionType.Books -> R.drawable.ic_books
            CollectionType.HomeVideos,
            CollectionType.Photos -> R.drawable.ic_video
            CollectionType.MusicVideos -> R.drawable.ic_music_video
            CollectionType.Playlists -> R.drawable.ic_playlist
            CollectionType.LiveTv -> R.drawable.ic_live_tv_nav
            CollectionType.BoxSets -> R.drawable.ic_collection
            CollectionType.Mixed -> R.drawable.ic_mixed
            CollectionType.Unknown -> R.drawable.ic_folder
        }
