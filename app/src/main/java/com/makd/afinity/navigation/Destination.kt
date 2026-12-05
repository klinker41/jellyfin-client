package com.makd.afinity.navigation

import androidx.annotation.StringRes
import androidx.navigation.NavController
import com.makd.afinity.R
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.media.AfinityCollection
import java.net.URLEncoder

enum class Destination(
    val route: String,
    @param:StringRes val titleRes: Int,
    val selectedIconRes: Int,
    val unselectedIconRes: Int,
) {
    HOME(
        route = "home",
        titleRes = R.string.nav_home,
        selectedIconRes = R.drawable.ic_home_filled,
        unselectedIconRes = R.drawable.ic_home,
    ),
    LIBRARIES(
        route = "libraries",
        titleRes = R.string.libraries_title,
        selectedIconRes = R.drawable.ic_folder_filled,
        unselectedIconRes = R.drawable.ic_folder,
    ),
    LIVE_TV(
        route = "live_tv",
        titleRes = R.string.livetv_title,
        selectedIconRes = R.drawable.ic_live_tv_filled_nav,
        unselectedIconRes = R.drawable.ic_live_tv_nav,
    ),
    FAVORITES(
        route = "favorites",
        titleRes = R.string.favorites_title,
        selectedIconRes = R.drawable.ic_favorite_filled,
        unselectedIconRes = R.drawable.ic_favorite,
    ),
    WATCHLIST(
        route = "watchlist",
        titleRes = R.string.watchlist_title,
        selectedIconRes = R.drawable.ic_bookmarks_filled,
        unselectedIconRes = R.drawable.ic_bookmarks,
    );

    companion object {
        const val LIBRARY_CONTENT_ROUTE = "library_content/{libraryId}/{libraryName}"
        const val STUDIO_CONTENT_ROUTE = "studio_content/{studioName}"
        const val FOLDER_CONTENT_ROUTE = "folder_content/{folderId}/{folderName}?gallery={gallery}"
        const val CUSTOM_SECTION_CONTENT_ROUTE = "custom_section_content/{sectionId}"
        const val ITEM_DETAIL_ROUTE = "item_detail/{itemId}?itemType={itemType}&seriesId={seriesId}"
        const val EPISODE_LIST_ROUTE = "episodes/{seasonId}/{seasonName}"
        const val PERSON_ROUTE = "person/{personId}"
        const val SEARCH_ROUTE = "search"
        const val GENRE_RESULTS_ROUTE = "genre_results/{genre}"
        const val SETTINGS_ROUTE = "settings"
        const val DOWNLOAD_SETTINGS_ROUTE = "download_settings"
        const val STORAGE_SETTINGS_ROUTE = "storage_settings"
        const val PLAYER_OPTIONS_ROUTE = "player_options"
        const val APPEARANCE_OPTIONS_ROUTE = "appearance_options"
        const val CUSTOM_SECTIONS_ROUTE = "custom_sections"
        const val LICENSES_ROUTE = "licenses"
        const val LOGS_ROUTE = "logs"

        fun createLogsRoute(): String {
            return LOGS_ROUTE
        }

        const val LIVE_TV_GUIDE_ROUTE = "live_tv/guide"
        const val LIVE_TV_CHANNELS_ROUTE = "live_tv/channels"
        const val LIVE_TV_RECORDINGS_ROUTE = "live_tv/recordings"
        const val LIVE_TV_PROGRAM_ROUTE = "live_tv/program/{programId}"

        fun createLiveTvProgramRoute(programId: String): String {
            return "live_tv/program/$programId"
        }

        const val LIVE_TV_CHANNEL_ROUTE = "live_tv/channel/{channelId}"

        fun createLiveTvChannelRoute(channelId: String): String {
            return "live_tv/channel/$channelId"
        }

        const val FAVORITES_CATEGORY_ROUTE = "favorites_category/{category}"
        const val WATCHLIST_CATEGORY_ROUTE = "watchlist_category/{category}"
        const val DOWNLOADED_CATEGORY_ROUTE = "downloaded_category/{category}"
        const val SERVER_MANAGEMENT_ROUTE = "server_management"
        const val ADD_EDIT_SERVER_ROUTE = "add_edit_server?serverId={serverId}"

        const val SPLASH_ROUTE = "splash"
        const val LOGIN_ROUTE = "login?serverUrl={serverUrl}"

        const val MUSIC_LIBRARY_ROUTE = "music/library/{libraryId}/{libraryName}"
        const val MUSIC_BROWSE_ROUTE = "music/library/{libraryId}/{libraryName}/browse/{tab}"
        const val BOOK_DETAIL_ROUTE = "book/{itemId}"
        const val BOOK_READER_ROUTE = "book/{itemId}/read"
        const val PHOTO_VIEWER_ROUTE =
            "photo_viewer/{parentId}/{startId}?sortBy={sortBy}&desc={desc}"
        const val AUDIOBOOK_DETAIL_ROUTE = "audiobook/{itemId}"
        const val PODCAST_EPISODE_DETAIL_ROUTE = "podcast/episode/{itemId}"
        const val MUSIC_ALBUM_ROUTE = "music/album/{albumId}"
        const val MUSIC_ARTIST_ROUTE = "music/artist/{artistId}"
        const val PLAYLIST_ROUTE = "playlist/{playlistId}?audioOnly={audioOnly}"
        const val MUSIC_PLAYER_ROUTE = "music/player"
        const val MUSIC_GENRE_ROUTE =
            "music/genre/{genreName}?imageUrl={imageUrl}&genreId={genreId}&libraryId={libraryId}"

        fun createMusicGenreRoute(
            genreName: String,
            imageUrl: String? = null,
            genreId: java.util.UUID? = null,
            libraryId: java.util.UUID? = null,
        ): String {
            val encodedName = genreName.replace("/", "%2F")
            val params = buildList {
                if (imageUrl != null) add("imageUrl=${URLEncoder.encode(imageUrl, "UTF-8")}")
                if (genreId != null) add("genreId=$genreId")
                if (libraryId != null) add("libraryId=$libraryId")
            }
            return if (params.isEmpty()) "music/genre/$encodedName"
            else "music/genre/$encodedName?${params.joinToString("&")}"
        }

        fun createMusicLibraryRoute(libraryId: String, libraryName: String): String =
            "music/library/$libraryId/${libraryName.replace("/", "%2F")}"

        fun createMusicBrowseRoute(libraryId: String, libraryName: String, tab: String): String =
            "music/library/$libraryId/${libraryName.replace("/", "%2F")}/browse/$tab"

        fun createBookDetailRoute(itemId: String): String = "book/$itemId"

        fun createBookReaderRoute(itemId: String): String = "book/$itemId/read"

        fun createPhotoViewerRoute(
            parentId: String,
            startId: String,
            sortBy: String,
            descending: Boolean,
        ): String = "photo_viewer/$parentId/$startId?sortBy=$sortBy&desc=$descending"

        fun createAudiobookDetailRoute(itemId: String): String = "audiobook/$itemId"

        fun createPodcastEpisodeDetailRoute(itemId: String): String = "podcast/episode/$itemId"

        fun createMusicAlbumRoute(albumId: String): String = "music/album/$albumId"

        fun createMusicArtistRoute(artistId: String): String = "music/artist/$artistId"

        fun createPlaylistRoute(playlistId: String, audioOnly: Boolean = false): String =
            "playlist/$playlistId?audioOnly=$audioOnly"

        const val AUDIOBOOKSHELF_PLAYER_ROUTE =
            "audiobookshelf/player/{itemId}?startPosition={startPosition}&source={source}&autoPlay={autoPlay}"

        const val AUDIOBOOK_SOURCE_JELLYFIN = "jellyfin"

        fun createAudiobookshelfPlayerRoute(
            itemId: String,
            startPosition: Double? = null,
            source: String? = AUDIOBOOK_SOURCE_JELLYFIN,
            autoPlay: Boolean = false,
        ): String {
            val params = buildList {
                if (startPosition != null) add("startPosition=$startPosition")
                if (source != null) add("source=$source")
                if (autoPlay) add("autoPlay=true")
            }
            return if (params.isNotEmpty()) {
                "audiobookshelf/player/$itemId?${params.joinToString("&")}"
            } else {
                "audiobookshelf/player/$itemId"
            }
        }

        fun createPersonRoute(personId: String): String {
            return "person/$personId"
        }

        fun createPlayerRoute(
            itemId: String,
            mediaSourceId: String,
            audioStreamIndex: Int? = null,
            subtitleStreamIndex: Int? = null,
            startPositionMs: Long = 0L,
        ): String {
            var route = "player/$itemId/$mediaSourceId"
            val params = mutableListOf<String>()

            if (audioStreamIndex != null) params.add("audioStreamIndex=$audioStreamIndex")
            if (subtitleStreamIndex != null) params.add("subtitleStreamIndex=$subtitleStreamIndex")
            if (startPositionMs > 0) params.add("startPositionMs=$startPositionMs")

            if (params.isNotEmpty()) {
                route += "?" + params.joinToString("&")
            }

            return route
        }

        fun createLibraryContentRoute(libraryId: String, libraryName: String): String {
            return "library_content/$libraryId/${libraryName.replace("/", "%2F")}"
        }

        fun createLibraryRoute(library: AfinityCollection): String =
            if (library.type == CollectionType.Music) {
                createMusicLibraryRoute(
                    libraryId = library.id.toString(),
                    libraryName = library.name,
                )
            } else {
                createLibraryContentRoute(
                    libraryId = library.id.toString(),
                    libraryName = library.name,
                )
            }

        fun createStudioContentRoute(studioName: String): String {
            return "studio_content/${studioName.replace("/", "%2F")}"
        }

        fun createFolderContentRoute(
            folderId: String,
            folderName: String,
            gallery: Boolean = false,
        ): String {
            val route = "folder_content/$folderId/${URLEncoder.encode(folderName, "UTF-8")}"
            return if (gallery) "$route?gallery=true" else route
        }

        fun createCustomSectionContentRoute(sectionId: String): String {
            return "custom_section_content/$sectionId"
        }

        fun createItemDetailRoute(
            itemId: String,
            itemType: String? = null,
            seriesId: String? = null,
        ): String {
            val params = buildList {
                if (itemType != null) add("itemType=$itemType")
                if (seriesId != null) add("seriesId=$seriesId")
            }
            return if (params.isNotEmpty()) {
                "item_detail/$itemId?${params.joinToString("&")}"
            } else {
                "item_detail/$itemId"
            }
        }

        fun createEpisodeListRoute(seasonId: String, seasonName: String, seriesId: String): String {
            return createItemDetailRoute(
                itemId = seasonId,
                itemType = "Season",
                seriesId = seriesId,
            )
        }

        fun createSearchRoute(): String {
            return SEARCH_ROUTE
        }

        fun createGenreResultsRoute(genre: String): String {
            return "genre_results/${genre.replace("/", "%2F")}"
        }

        fun createSettingsRoute(): String {
            return SETTINGS_ROUTE
        }

        fun createDownloadSettingsRoute(): String {
            return DOWNLOAD_SETTINGS_ROUTE
        }

        fun createPlayerOptionsRoute(): String {
            return PLAYER_OPTIONS_ROUTE
        }

        fun createAppearanceOptionsRoute(): String {
            return APPEARANCE_OPTIONS_ROUTE
        }

        fun createCustomSectionsRoute(): String {
            return CUSTOM_SECTIONS_ROUTE
        }

        fun createLicensesRoute(): String {
            return LICENSES_ROUTE
        }

        fun createFavoritesCategoryRoute(category: String): String {
            return "favorites_category/$category"
        }

        fun createDownloadedCategoryRoute(category: String): String {
            return "downloaded_category/$category"
        }

        fun createWatchlistCategoryRoute(category: String): String {
            return "watchlist_category/$category"
        }

        fun createServerManagementRoute(): String {
            return SERVER_MANAGEMENT_ROUTE
        }

        fun createAddEditServerRoute(serverId: String? = null): String {
            return if (serverId != null) {
                "add_edit_server?serverId=$serverId"
            } else {
                "add_edit_server"
            }
        }

        fun createLoginRoute(serverUrl: String? = null): String {
            return if (serverUrl != null) {
                "login?serverUrl=$serverUrl"
            } else {
                "login"
            }
        }
    }
}

fun NavController.navigateHome() {
    navigate(Destination.HOME.route) {
        popUpTo(Destination.HOME.route) { inclusive = false }
        launchSingleTop = true
    }
}
