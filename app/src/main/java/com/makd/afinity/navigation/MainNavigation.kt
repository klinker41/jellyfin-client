@file:UnstableApi

package com.makd.afinity.navigation

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.media3.common.util.UnstableApi
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.makd.afinity.AuthenticationState
import com.makd.afinity.R
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.models.common.SortBy
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.AfinityBook
import com.makd.afinity.data.models.media.AfinityBoxSet
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.AfinityPhoto
import com.makd.afinity.data.models.media.AfinityPhotoAlbum
import com.makd.afinity.data.models.media.AfinitySeason
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.data.models.media.AfinityVideo
import com.makd.afinity.data.models.media.AfinityVideoPlaylist
import com.makd.afinity.data.models.media.BookFormat
import com.makd.afinity.data.websocket.WebSocketState
import com.makd.afinity.ui.audiobook.AudiobookDetailScreen
import com.makd.afinity.ui.audiobook.AudiobookDetailViewModel
import com.makd.afinity.ui.audiobookshelf.player.AudiobookshelfPlayerScreen
import com.makd.afinity.ui.audiobookshelf.player.AudiobookshelfPlayerViewModel
import com.makd.afinity.ui.book.BookDetailScreen
import com.makd.afinity.ui.book.BookDetailViewModel
import com.makd.afinity.ui.components.AFinitySnackbar
import com.makd.afinity.ui.components.AccountSwitchOverlay
import com.makd.afinity.ui.components.AfinitySplashScreen
import com.makd.afinity.ui.components.AppModalNavigationDrawer
import com.makd.afinity.ui.components.AppNavigationDrawerContent
import com.makd.afinity.ui.components.AppPinnedNavigationDrawer
import com.makd.afinity.ui.components.CoverMotion
import com.makd.afinity.ui.components.LocalAccountSwitchMotion
import com.makd.afinity.ui.components.LocalCoverMotion
import com.makd.afinity.ui.components.LocalNetworkPermissionGrantButton
import com.makd.afinity.ui.components.LocalPinnedDrawerStartInset
import com.makd.afinity.ui.components.PinnedDrawerContentContainer
import com.makd.afinity.ui.components.PinnedDrawerStartOccupancy
import com.makd.afinity.ui.components.TransientSnackbar
import com.makd.afinity.ui.components.UnsupportedServerDialog
import com.makd.afinity.ui.components.afinityDialogProperties
import com.makd.afinity.ui.components.pinnedDrawerBlurSource
import com.makd.afinity.ui.components.rememberAfinitySheetState
import com.makd.afinity.ui.components.rememberPinnedDrawerBlurState
import com.makd.afinity.ui.components.shouldHidePinnedDrawerForKey
import com.makd.afinity.ui.components.shouldPinNavigationDrawer
import com.makd.afinity.ui.downloads.DownloadedCategory
import com.makd.afinity.ui.downloads.DownloadedCategoryScreen
import com.makd.afinity.ui.favorites.FavoritesCategory
import com.makd.afinity.ui.favorites.FavoritesCategoryScreen
import com.makd.afinity.ui.favorites.FavoritesScreen
import com.makd.afinity.ui.home.HomeActions
import com.makd.afinity.ui.home.HomeScreen
import com.makd.afinity.ui.home.HomeViewModel
import com.makd.afinity.ui.item.ItemDetailActions
import com.makd.afinity.ui.item.ItemDetailScreen
import com.makd.afinity.ui.item.ItemDetailViewModel
import com.makd.afinity.ui.library.LibraryContentScreen
import com.makd.afinity.ui.library.LibraryContentViewModel
import com.makd.afinity.ui.livetv.channel.LiveTvChannelViewModel
import com.makd.afinity.ui.livetv.program.LiveTvProgramViewModel
import com.makd.afinity.ui.login.LoginScreen
import com.makd.afinity.ui.login.LoginViewModel
import com.makd.afinity.ui.main.MainViewModel
import com.makd.afinity.ui.music.album.MusicAlbumScreen
import com.makd.afinity.ui.music.album.MusicAlbumViewModel
import com.makd.afinity.ui.music.artist.MusicArtistScreen
import com.makd.afinity.ui.music.artist.MusicArtistViewModel
import com.makd.afinity.ui.music.genre.MusicGenreScreen
import com.makd.afinity.ui.music.genre.MusicGenreViewModel
import com.makd.afinity.ui.music.library.LibraryFilter
import com.makd.afinity.ui.music.library.MusicBrowseScreen
import com.makd.afinity.ui.music.library.MusicLibraryScreen
import com.makd.afinity.ui.music.library.MusicLibraryViewModel
import com.makd.afinity.ui.music.player.MusicPlayerScreen
import com.makd.afinity.ui.person.PersonScreen
import com.makd.afinity.ui.person.PersonViewModel
import com.makd.afinity.ui.photo.PhotoViewerScreen
import com.makd.afinity.ui.photo.PhotoViewerViewModel
import com.makd.afinity.ui.player.PlayerLauncher
import com.makd.afinity.ui.player.components.rememberPlayerSheetState
import com.makd.afinity.ui.playlist.PlaylistScreen
import com.makd.afinity.ui.playlist.PlaylistViewModel
import com.makd.afinity.ui.podcast.PodcastEpisodeDetailScreen
import com.makd.afinity.ui.podcast.PodcastEpisodeDetailViewModel
import com.makd.afinity.ui.reader.PageReaderScreen
import com.makd.afinity.ui.reader.PageReaderViewModel
import com.makd.afinity.ui.reader.epub.EpubReaderActivity
import com.makd.afinity.ui.rewind.year.YourYearScreen
import com.makd.afinity.ui.rewind.year.YourYearViewModel
import com.makd.afinity.ui.search.GenreResultsScreen
import com.makd.afinity.ui.search.SearchActions
import com.makd.afinity.ui.search.SearchScreen
import com.makd.afinity.ui.settings.SessionSwitcherBottomSheet
import com.makd.afinity.ui.settings.SettingsPaneDestination
import com.makd.afinity.ui.settings.SettingsScreen
import com.makd.afinity.ui.settings.SettingsSectionScreen
import com.makd.afinity.ui.settings.servers.AddEditServerScreen
import com.makd.afinity.ui.settings.servers.AddEditServerViewModel
import com.makd.afinity.ui.tv.apps.TvAllAppsScreen
import com.makd.afinity.ui.tv.audio.LocalTvNowPlaying
import com.makd.afinity.ui.tv.audio.TvAudiobookPlayerScreen
import com.makd.afinity.ui.tv.audio.TvMusicPlayerScreen
import com.makd.afinity.ui.tv.components.LocalTvCardActions
import com.makd.afinity.ui.tv.components.rememberTvCardActions
import com.makd.afinity.ui.tv.home.TvHomeScreen
import com.makd.afinity.ui.tv.item.TvItemDetailScreen
import com.makd.afinity.ui.tv.livetv.TvGuideScreen
import com.makd.afinity.ui.tv.login.TvLoginScreen
import com.makd.afinity.ui.tv.navigation.TvNavigationFrame
import com.makd.afinity.ui.tv.search.TvSearchScreen
import com.makd.afinity.ui.tv.settings.TvSettingsScreen
import com.makd.afinity.ui.tv.settings.TvSettingsSectionScreen
import com.makd.afinity.ui.utils.LocalIsTelevision
import com.makd.afinity.util.ReportAppStartupReady
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import timber.log.Timber

val LocalPlayerOffset = compositionLocalOf { 0.dp }
val LocalSideSheetEnabled = staticCompositionLocalOf { true }
val LocalShowRatings = staticCompositionLocalOf { true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainNavigation(
    offlineModeManager: OfflineModeManager,
    widthSizeClass: WindowWidthSizeClass,
    authState: AuthenticationState,
    modifier: Modifier = Modifier,
    mainViewModel: MainViewModel = hiltViewModel(),
    viewModel: MainNavigationViewModel = hiltViewModel(),
) {
    val mainUiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val appLoadingState by viewModel.appLoadingState.collectAsStateWithLifecycle()
    val favoritesCount by viewModel.favoritesCount.collectAsStateWithLifecycle()
    val hasLiveTvAccess by viewModel.hasLiveTvAccess.collectAsStateWithLifecycle()
    val isOffline by offlineModeManager.isOffline.collectAsStateWithLifecycle(initialValue = false)
    val connectionType by offlineModeManager.connectionType.collectAsStateWithLifecycle()
    val hasActiveAudioPlayback by viewModel.hasActiveAudioPlayback.collectAsStateWithLifecycle()
    val libraries by viewModel.libraries.collectAsStateWithLifecycle()
    val serverName by viewModel.serverName.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val railState = rememberWideNavigationRailState()
    val context = LocalContext.current
    val accountSwitch by viewModel.accountSwitch.collectAsStateWithLifecycle()
    val lastAccountKey by viewModel.lastAccountKey.collectAsStateWithLifecycle()
    val accountSwitchMotion = LocalAccountSwitchMotion.current
    val isTelevision = LocalIsTelevision.current
    val screenChange: () -> ContentTransform = {
        if (accountSwitchMotion?.isScreenGone == true) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            navigationFade(isTelevision)
        }
    }
    val navigationState = rememberNavigationState()
    val navigator = remember(navigationState) { Navigator(navigationState) }
    val currentKey = navigator.currentKey
    val homeViewModelStoreOwner = remember { ViewModelStoreOwnerHolder() }
    val coroutineScope = rememberCoroutineScope()
    val pendingNavigationRoute by viewModel.pendingNavigationRoute.collectAsStateWithLifecycle()

    val isPreAuth = currentKey == null || currentKey is SplashKey || currentKey is LoginKey
    val screenKey =
        if (isTelevision) currentKey else navigator.visibleKeys.lastOrNull { !it.isAudioPlayer() }
    val playerSheet =
        rememberPlayerSheetState(
            initiallyOpen = !isTelevision && currentKey?.isAudioPlayer() == true,
        )

    LaunchedEffect(authState, currentKey) {
        if (
            authState is AuthenticationState.NotAuthenticated &&
                currentKey != null &&
                currentKey !is LoginKey
        ) {
            Timber.d("Not authenticated → login")
            navigator.resetToAuth(LoginKey())
        }
    }

    LaunchedEffect(pendingNavigationRoute, isPreAuth) {
        if (isPreAuth) return@LaunchedEffect
        pendingNavigationRoute?.let { key ->
            if (key is SettingsSectionKey) navigator.openSettings(key.section)
            else navigator.navigateSingleTop(key)
            viewModel.consumePendingNavigation()
        }
    }

    ContinueListeningNavigationEffect(
        continueListeningQueue = viewModel.continueListeningQueue,
        navigator = navigator,
    )
    val snackbarHostState = remember { SnackbarHostState() }
    val transientSnackbar =
        remember(snackbarHostState) { TransientSnackbar(coroutineScope, snackbarHostState) }
    val webSocketState by mainViewModel.webSocketState.collectAsStateWithLifecycle()
    val serverRestartingMessage = stringResource(R.string.websocket_server_restarting)
    val serverShutdownMessage = stringResource(R.string.websocket_server_shutdown)
    val openCollectionLabel = stringResource(R.string.collection_open)

    LaunchedEffect(webSocketState, isPreAuth) {
        if (isPreAuth) {
            snackbarHostState.currentSnackbarData?.dismiss()
            return@LaunchedEffect
        }
        when (webSocketState) {
            WebSocketState.SERVER_RESTARTING ->
                snackbarHostState.showSnackbar(
                    message = serverRestartingMessage,
                    duration = SnackbarDuration.Long,
                )
            WebSocketState.SERVER_SHUTDOWN ->
                snackbarHostState.showSnackbar(
                    message = serverShutdownMessage,
                    duration = SnackbarDuration.Indefinite,
                )
            else -> snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    val shouldPinDrawer = !isTelevision && shouldPinNavigationDrawer(navigationDrawerEnabled = true)
    val homeLabel = stringResource(R.string.nav_home)
    val liveTvLabel = stringResource(R.string.livetv_title)
    val favoritesLabel = stringResource(R.string.favorites_title)
    val tvTabs =
        remember(
            isTelevision,
            homeLabel,
            liveTvLabel,
            favoritesLabel,
            libraries,
            isOffline,
            hasLiveTvAccess,
            favoritesCount,
        ) {
            if (!isTelevision) emptyList()
            else
                buildTvTopTabs(
                    homeLabel = homeLabel,
                    liveTvLabel = liveTvLabel,
                    favoritesLabel = favoritesLabel,
                    libraries = libraries,
                    isOffline = isOffline,
                    hasLiveTvAccess = hasLiveTvAccess,
                    favoritesCount = favoritesCount,
                )
        }
    var homeScrollToTopTrigger by rememberSaveable { mutableLongStateOf(0L) }
    val latestIsPreAuth by rememberUpdatedState(isPreAuth)
    val latestShouldPinDrawer by rememberUpdatedState(shouldPinDrawer)

    LaunchedEffect(Unit) {
        viewModel.homeRequested.collect {
            if (!latestShouldPinDrawer) {
                railState.collapse()
            }
            if (!latestIsPreAuth) {
                if (navigator.currentKey != HomeKey) {
                    navigator.navigateHome()
                }
                homeScrollToTopTrigger++
            }
        }
    }

    val onMenuClick: (() -> Unit)? =
        if (!isTelevision && !shouldPinDrawer) {
            { coroutineScope.launch { railState.expand() } }
        } else null
    val libraryMenuClick = onMenuClick
    val isOnLibraryEntry = screenKey is LibraryContentKey || screenKey is MusicLibraryKey
    val selectedLibraryId =
        (screenKey as? LibraryContentKey)?.libraryId ?: (screenKey as? MusicLibraryKey)?.libraryId
    val isPinnedDrawerVisible =
        shouldPinDrawer &&
            !shouldHidePinnedDrawerForKey(screenKey) &&
            authState is AuthenticationState.Authenticated
    val pinnedDrawerStartInset = if (isPinnedDrawerVisible) PinnedDrawerStartOccupancy else 0.dp

    LaunchedEffect(shouldPinDrawer) {
        if (shouldPinDrawer) {
            railState.collapse()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.sessionCleared.collect {
            Timber.d("Session cleared, returning to HOME")
            navigator.resetToMain(HomeKey)
        }
    }

    LaunchedEffect(isOffline, isPreAuth) {
        if (isOffline && !isPreAuth) {
            if (currentKey != HomeKey) {
                Timber.d("Switching to offline mode, navigating to HOME")
                navigator.navigate(HomeKey)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        val isOnAudiobookshelfPlayer = currentKey is AudiobookshelfPlayerKey
        val isOnMusicPlayer = currentKey == MusicPlayerKey
        val isOnBookReader = screenKey is BookReaderKey
        val isOnPhotoViewer = screenKey is PhotoViewerKey
        val isOnRewind = screenKey is YourYearKey
        val isOnAnyTvPlayer =
            isOnAudiobookshelfPlayer ||
                isOnMusicPlayer ||
                isOnBookReader ||
                isOnPhotoViewer ||
                isOnRewind
        val hasMiniPlayer =
            !isTelevision && !isPreAuth && !isOnBookReader && !isOnPhotoViewer && !isOnRewind
        val isMiniPlayerEligible = hasMiniPlayer && hasActiveAudioPlayback
        val tvNowPlaying =
            if (isTelevision && !isOnAnyTvPlayer) {
                rememberTvNowPlaying(
                    audiobookshelfPlaybackManager = viewModel.audiobookshelfPlaybackManager,
                    musicPlaybackManager = viewModel.musicPlaybackManager,
                    audiobookshelfPlayer = viewModel.audiobookshelfPlayer,
                    castManager = viewModel.castManager,
                    navigator = navigator,
                )
            } else null
        val density = LocalDensity.current
        val tvCardActions = rememberTvCardActions { navigator.navigateToSeries(it) }
        var miniPlayerCardHeight by remember { mutableStateOf(80.dp) }
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val targetOffset =
            if (isMiniPlayerEligible) {
                miniPlayerCardHeight + navBarBottom
            } else {
                0.dp
            }
        val globalPlayerOffset by
            animateDpAsState(
                targetValue = targetOffset,
                label = "globalPlayerOffset",
            )
        val drawerBody: @Composable () -> Unit = {
            CompositionLocalProvider(
                LocalPlayerOffset provides globalPlayerOffset,
                LocalPinnedDrawerStartInset provides pinnedDrawerStartInset,
                LocalTvNowPlaying provides tvNowPlaying,
                LocalTvCardActions provides tvCardActions,
                LocalSideSheetEnabled provides true,
            ) {
                SharedTransitionLayout {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val audioPlayerMetadata = if (isTelevision) emptyMap() else playerSheet()
                        val entryProvider = entryProvider {
                            entry<SplashKey> {
                                LaunchedEffect(authState) {
                                    if (authState is AuthenticationState.Authenticated) {
                                        Timber.d("Splash: authenticated → home")
                                        navigator.resetToMain(HomeKey)
                                    }
                                }

                                Box(modifier = Modifier.fillMaxSize())
                            }

                            entry<HomeKey> {
                                val homeOwner = LocalViewModelStoreOwner.current
                                SideEffect { homeViewModelStoreOwner.owner = homeOwner }
                                val homeActions =
                                    remember(navigator, viewModel, context, coroutineScope) {
                                        HomeActions(
                                            onItemClick = { item ->
                                                navigator.navigateToItem(item)
                                            },
                                            onPlayClick = { item ->
                                                coroutineScope.launch {
                                                    try {
                                                        val playableItem =
                                                            viewModel.resolvePlayableItem(item)

                                                        if (playableItem == null) {
                                                            Timber.w(
                                                                "Could not resolve playable item for: ${item.name}",
                                                            )
                                                            return@launch
                                                        }

                                                        if (
                                                            playableItem !is AfinityMovie &&
                                                                playableItem !is AfinityEpisode &&
                                                                playableItem !is AfinityVideo &&
                                                                playableItem !is AfinityMusicVideo
                                                        ) {
                                                            navigator.navigateToItem(item)
                                                            return@launch
                                                        }

                                                        val position =
                                                            playableItem.playbackPositionTicks
                                                        val resumeMs =
                                                            if (
                                                                !playableItem.played &&
                                                                    position > 0 &&
                                                                    (playableItem.runtimeTicks <=
                                                                        0 ||
                                                                        position <
                                                                            playableItem
                                                                                .runtimeTicks)
                                                            ) {
                                                                position / 10_000L
                                                            } else {
                                                                0L
                                                            }

                                                        PlayerLauncher.launch(
                                                            context = context,
                                                            itemId = playableItem.id,
                                                            mediaSourceId =
                                                                playableItem.sources
                                                                    .firstOrNull()
                                                                    ?.id ?: "",
                                                            audioStreamIndex = null,
                                                            subtitleStreamIndex = null,
                                                            startPositionMs = resumeMs,
                                                        )
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (e: Exception) {
                                                        Timber.e(
                                                            e,
                                                            "Failed to handle play click for: ${item.name}",
                                                        )
                                                    }
                                                }
                                            },
                                            onProfileClick = { navigator.navigateToSettings() },
                                            onSearchClick = { navigator.navigateToSearch() },
                                            onServerManagementClick = {
                                                navigator.openSettings(
                                                    SettingsPaneDestination.ServerManagement,
                                                )
                                            },
                                            onDownloadedCategoryClick = { category ->
                                                navigator.navigate(
                                                    DownloadedCategoryKey(category.name),
                                                )
                                            },
                                            onMusicAlbumClick = { albumId ->
                                                navigator.navigateToMusicAlbum(albumId)
                                            },
                                            onOpenMusicPlayer = {
                                                navigator.navigateToMusicPlayer()
                                            },
                                            onSeriesClick = { seriesId ->
                                                navigator.navigateToSeries(seriesId)
                                            },
                                            onPersonClick = { personId ->
                                                navigator.navigateToPerson(personId)
                                            },
                                            onPodcastEpisodeClick = { episodeId ->
                                                navigator.navigate(
                                                    PodcastEpisodeDetailKey(episodeId),
                                                )
                                            },
                                            onPlayAudiobook = { book ->
                                                navigator.navigate(
                                                    AudiobookshelfPlayerKey(
                                                        itemId =
                                                            book.playableParts
                                                                .first()
                                                                .id
                                                                .toString(),
                                                        source =
                                                            Destination.AUDIOBOOK_SOURCE_JELLYFIN,
                                                        autoPlay = true,
                                                    ),
                                                )
                                            },
                                            onPlayPodcast = { episode ->
                                                navigator.navigate(
                                                    AudiobookshelfPlayerKey(
                                                        itemId = episode.id.toString(),
                                                        source =
                                                            Destination.AUDIOBOOK_SOURCE_PODCAST,
                                                        autoPlay = true,
                                                    ),
                                                )
                                            },
                                            onOpenYourYear = { year ->
                                                navigator.navigate(YourYearKey(year))
                                            },
                                        )
                                    }
                                key(lastAccountKey) {
                                    if (isTelevision) {
                                        TvHomeScreen(
                                            mainUiState = mainUiState,
                                            actions = homeActions,
                                            onAllAppsClick = { navigator.navigate(TvAppsKey) },
                                            snackbarHostState = snackbarHostState,
                                            widthSizeClass = widthSizeClass,
                                            scrollToTopTrigger = homeScrollToTopTrigger,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        HomeScreen(
                                            mainUiState = mainUiState,
                                            actions = homeActions,
                                            snackbarHostState = snackbarHostState,
                                            widthSizeClass = widthSizeClass,
                                            onMenuClick = onMenuClick,
                                            homeScrollToTopTrigger = homeScrollToTopTrigger,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }

                            entry<LibraryContentKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val libraryContentViewModel =
                                    hiltViewModel<
                                        LibraryContentViewModel,
                                        LibraryContentViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                LibraryContentScreen(
                                    onBackClick = up.onBack,
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onFolderClick = { folder, gallery ->
                                        navigator.navigate(
                                            FolderContentKey(
                                                folderId = folder.id.toString(),
                                                folderName = folder.name,
                                                gallery = gallery,
                                            ),
                                        )
                                    },
                                    onSeriesClick = { seriesId ->
                                        navigator.navigateToSeries(seriesId)
                                    },
                                    onPersonClick = { personId ->
                                        navigator.navigateToPerson(personId)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    viewModel = libraryContentViewModel,
                                    onMenuClick = libraryMenuClick,
                                    isTopLevel = isTelevision,
                                    onPhotoClick = { photo, sortBy, descending ->
                                        navigator.navigateToPhoto(photo, sortBy, descending)
                                    },
                                )
                            }

                            entry<FolderContentKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val libraryContentViewModel =
                                    hiltViewModel<
                                        LibraryContentViewModel,
                                        LibraryContentViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                LibraryContentScreen(
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onFolderClick = { folder, gallery ->
                                        navigator.navigate(
                                            FolderContentKey(
                                                folderId = folder.id.toString(),
                                                folderName = folder.name,
                                                gallery = gallery,
                                            ),
                                        )
                                    },
                                    onSeriesClick = { seriesId ->
                                        navigator.navigateToSeries(seriesId)
                                    },
                                    onPersonClick = { personId ->
                                        navigator.navigateToPerson(personId)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    viewModel = libraryContentViewModel,
                                    onPhotoClick = { photo, sortBy, descending ->
                                        navigator.navigateToPhoto(photo, sortBy, descending)
                                    },
                                )
                            }

                            entry<PhotoViewerKey> { key ->
                                val photoViewerViewModel =
                                    hiltViewModel<
                                        PhotoViewerViewModel,
                                        PhotoViewerViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                PhotoViewerScreen(
                                    onBack = { navigator.popIfTop(key) },
                                    viewModel = photoViewerViewModel,
                                )
                            }

                            entry<ItemDetailKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val itemDetailViewModel =
                                    hiltViewModel<
                                        ItemDetailViewModel,
                                        ItemDetailViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                val itemDetailActions =
                                    remember(
                                        navigator,
                                        key,
                                        context,
                                        coroutineScope,
                                        snackbarHostState,
                                        openCollectionLabel,
                                    ) {
                                        ItemDetailActions(
                                            onPlayClick = { item, selection ->
                                                PlayerLauncher.launch(
                                                    context = context,
                                                    itemId = item.id,
                                                    mediaSourceId =
                                                        selection?.mediaSourceId
                                                            ?: item.sources.firstOrNull()?.id
                                                            ?: "",
                                                    audioStreamIndex = selection?.audioStreamIndex,
                                                    subtitleStreamIndex =
                                                        selection?.subtitleStreamIndex,
                                                    startPositionMs =
                                                        selection?.startPositionMs ?: 0L,
                                                    explicitStart =
                                                        selection?.explicitStart == true,
                                                )
                                            },
                                            onItemClick = { item ->
                                                navigator.navigateToItem(item)
                                            },
                                            onSeriesClick = { seriesId ->
                                                navigator.navigateToSeries(seriesId)
                                            },
                                            onSeasonClick = { season ->
                                                navigator.navigateToSeason(season)
                                            },
                                            onPersonClick = { personId ->
                                                navigator.navigateToPerson(personId)
                                            },
                                            onMusicArtistClick = { artistId ->
                                                navigator.navigateToMusicArtist(artistId)
                                            },
                                            onMusicAlbumClick = { albumId ->
                                                navigator.navigateToMusicAlbum(albumId)
                                            },
                                            onItemDeleted = { navigator.popIfTop(key) },
                                            onShowSnackbar = { message ->
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(message)
                                                }
                                            },
                                            onCollectionCreated = { collectionId, message ->
                                                coroutineScope.launch {
                                                    val result =
                                                        snackbarHostState.showSnackbar(
                                                            message = message,
                                                            actionLabel = openCollectionLabel,
                                                            duration = SnackbarDuration.Long,
                                                        )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        navigator.navigate(
                                                            ItemDetailKey(collectionId),
                                                        )
                                                    }
                                                }
                                            },
                                        )
                                    }
                                if (isTelevision) {
                                    TvItemDetailScreen(
                                        actions = itemDetailActions,
                                        onBackClick = up.onBack,
                                        onHomeClick = up.onHome,
                                        viewModel = itemDetailViewModel,
                                        widthSizeClass = widthSizeClass,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    ItemDetailScreen(
                                        onMusicArtistClick = itemDetailActions.onMusicArtistClick,
                                        onMusicAlbumClick = itemDetailActions.onMusicAlbumClick,
                                        onItemClick = itemDetailActions.onItemClick,
                                        onSeriesClick = itemDetailActions.onSeriesClick,
                                        onSeasonClick = itemDetailActions.onSeasonClick,
                                        onPersonClick = itemDetailActions.onPersonClick,
                                        onItemDeleted = itemDetailActions.onItemDeleted,
                                        onShowSnackbar = itemDetailActions.onShowSnackbar,
                                        onCollectionCreated = itemDetailActions.onCollectionCreated,
                                        onBackClick = up.onBack,
                                        onHomeClick = up.onHome,
                                        onPlayClick = itemDetailActions.onPlayClick,
                                        modifier = Modifier.fillMaxSize(),
                                        widthSizeClass = widthSizeClass,
                                        viewModel = itemDetailViewModel,
                                    )
                                }
                            }

                            entry<PersonKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val personViewModel =
                                    hiltViewModel<PersonViewModel, PersonViewModel.Factory> {
                                        it.create(key)
                                    }
                                PersonScreen(
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    onShowSnackbar = { message ->
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(message)
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    widthSizeClass = widthSizeClass,
                                    viewModel = personViewModel,
                                )
                            }

                            entry<FavoritesKey> {
                                FavoritesScreen(
                                    onMenuClick = onMenuClick,
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onPersonClick = { personId ->
                                        navigator.navigateToPerson(personId)
                                    },
                                    onViewAllClick = { category ->
                                        navigator.navigate(FavoritesCategoryKey(category.name))
                                    },
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onBrowseMediaClick = { navigator.browseHome() },
                                    onSeriesClick = { seriesId ->
                                        navigator.navigateToSeries(seriesId)
                                    },
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onMusicArtistClick = { artistId ->
                                        navigator.navigateToMusicArtist(artistId)
                                    },
                                    onMusicPlaylistClick = { playlistId ->
                                        navigator.navigateToMusicPlaylist(playlistId)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    mainUiState = mainUiState,
                                    widthSizeClass = widthSizeClass,
                                )
                            }

                            entry<LiveTvKey> {
                                com.makd.afinity.ui.livetv.LiveTvScreen(
                                    onMenuClick = onMenuClick,
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onGuideClick = { navigator.navigate(LiveTvGuideKey) },
                                    onChannelsClick = { navigator.navigate(LiveTvChannelsKey) },
                                    onRecordingsClick = { navigator.navigate(LiveTvRecordingsKey) },
                                    onProgramClick = { programId ->
                                        navigator.navigateToLiveTvProgram(programId)
                                    },
                                    mainUiState = mainUiState,
                                    modifier = Modifier.fillMaxSize(),
                                    widthSizeClass = widthSizeClass,
                                )
                            }

                            entry<LiveTvGuideKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                if (isTelevision) {
                                    TvGuideScreen(
                                        onBackClick = up.onBack,
                                        mainUiState = mainUiState,
                                        onSearchClick = { navigator.navigateToSearch() },
                                        onProfileClick = { navigator.navigateToSettings() },
                                        onChannelClick = { channelId ->
                                            navigator.navigateToLiveTvChannel(channelId)
                                        },
                                        onProgramClick = { programId ->
                                            navigator.navigateToLiveTvProgram(programId)
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    com.makd.afinity.ui.livetv.guide.LiveTvGuideScreen(
                                        onBackClick = up.onBack,
                                        mainUiState = mainUiState,
                                        onSearchClick = { navigator.navigateToSearch() },
                                        onProfileClick = { navigator.navigateToSettings() },
                                        onChannelClick = { channelId ->
                                            navigator.navigateToLiveTvChannel(channelId)
                                        },
                                        onProgramClick = { programId ->
                                            navigator.navigateToLiveTvProgram(programId)
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        widthSizeClass = widthSizeClass,
                                    )
                                }
                            }

                            entry<LiveTvChannelsKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                com.makd.afinity.ui.livetv.channels.LiveTvChannelsScreen(
                                    onBackClick = up.onBack,
                                    mainUiState = mainUiState,
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onChannelClick = { channelId ->
                                        navigator.navigateToLiveTvChannel(channelId)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            entry<LiveTvRecordingsKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                com.makd.afinity.ui.livetv.recordings.LiveTvRecordingsScreen(
                                    onBackClick = up.onBack,
                                    mainUiState = mainUiState,
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onProgramClick = { programId ->
                                        navigator.navigateToLiveTvProgram(programId)
                                    },
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onSeriesClick = { seriesId ->
                                        navigator.navigateToSeries(seriesId)
                                    },
                                    onPersonClick = { personId ->
                                        navigator.navigateToPerson(personId)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            entry<LiveTvProgramKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val liveTvProgramViewModel =
                                    hiltViewModel<
                                        LiveTvProgramViewModel,
                                        LiveTvProgramViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                com.makd.afinity.ui.livetv.program.LiveTvProgramScreen(
                                    onChannelClick = { channelId ->
                                        navigator.navigateToLiveTvChannel(channelId)
                                    },
                                    onProgramClick = { programId ->
                                        navigator.navigateToLiveTvProgram(programId)
                                    },
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    modifier = Modifier.fillMaxSize(),
                                    widthSizeClass = widthSizeClass,
                                    viewModel = liveTvProgramViewModel,
                                )
                            }

                            entry<LiveTvChannelKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val liveTvChannelViewModel =
                                    hiltViewModel<
                                        LiveTvChannelViewModel,
                                        LiveTvChannelViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                com.makd.afinity.ui.livetv.channel.LiveTvChannelScreen(
                                    onProgramClick = { programId ->
                                        navigator.navigateToLiveTvProgram(programId)
                                    },
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    modifier = Modifier.fillMaxSize(),
                                    viewModel = liveTvChannelViewModel,
                                )
                            }

                            entry<FavoritesCategoryKey> { key ->
                                val category = FavoritesCategory.valueOf(key.category)
                                val up = rememberUpNavigation(navigator, key)
                                FavoritesCategoryScreen(
                                    onBackClick = up.onBack,
                                    category = category,
                                    mainUiState = mainUiState,
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onPersonClick = { personId ->
                                        navigator.navigateToPerson(personId)
                                    },
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onSeriesClick = { seriesId ->
                                        navigator.navigateToSeries(seriesId)
                                    },
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onMusicArtistClick = { artistId ->
                                        navigator.navigateToMusicArtist(artistId)
                                    },
                                    onMusicPlaylistClick = { playlistId ->
                                        navigator.navigateToMusicPlaylist(playlistId)
                                    },
                                    widthSizeClass = widthSizeClass,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            entry<DownloadedCategoryKey> { key ->
                                val category = DownloadedCategory.valueOf(key.category)
                                val homeOwner = homeViewModelStoreOwner.owner
                                val homeViewModel: HomeViewModel =
                                    if (homeOwner != null) {
                                        hiltViewModel(homeOwner)
                                    } else {
                                        hiltViewModel()
                                    }
                                val up = rememberUpNavigation(navigator, key)
                                DownloadedCategoryScreen(
                                    onBackClick = up.onBack,
                                    category = category,
                                    mainUiState = mainUiState,
                                    homeViewModel = homeViewModel,
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onOpenMusicPlayer = { navigator.navigateToMusicPlayer() },
                                    widthSizeClass = widthSizeClass,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            entry<TvAppsKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                TvAllAppsScreen(
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            entry<SearchKey> {
                                val onBackClick = dropUnlessResumed { navigator.goBack() }
                                val searchActions =
                                    remember(navigator, onBackClick) {
                                        SearchActions(
                                            onBackClick = onBackClick,
                                            onItemClick = { item ->
                                                navigator.navigateToItem(item)
                                            },
                                            onGenreClick = { genre ->
                                                navigator.navigate(GenreResultsKey(genre))
                                            },
                                            onSeriesClick = { seriesId ->
                                                navigator.navigateToSeries(seriesId)
                                            },
                                            onPersonClick = { personId ->
                                                navigator.navigateToPerson(personId)
                                            },
                                            onMusicAlbumClick = { albumId ->
                                                navigator.navigateToMusicAlbum(albumId)
                                            },
                                            onMusicArtistClick = { artistId ->
                                                navigator.navigateToMusicArtist(artistId)
                                            },
                                            onMusicPlaylistClick = { playlistId ->
                                                navigator.navigate(PlaylistKey(playlistId))
                                            },
                                        )
                                    }
                                PinnedDrawerContentContainer(
                                    backgroundColor = MaterialTheme.colorScheme.background,
                                ) {
                                    if (isTelevision) {
                                        TvSearchScreen(
                                            actions = searchActions,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        SearchScreen(
                                            actions = searchActions,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }

                            entry<GenreResultsKey> { key ->
                                GenreResultsScreen(
                                    genre = key.genre,
                                    onBackClick = dropUnlessResumed { navigator.goBack() },
                                    onItemClick = { item -> navigator.navigateToItem(item) },
                                    modifier = Modifier.fillMaxSize(),
                                    widthSizeClass = widthSizeClass,
                                )
                            }

                            entry<SettingsKey>(metadata = settingsListPane()) {
                                val openSection =
                                    navigator.visibleKeys
                                        .filterIsInstance<SettingsSectionKey>()
                                        .lastOrNull()
                                        ?.section
                                PinnedDrawerContentContainer(
                                    backgroundColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    if (isTelevision) {
                                        TvSettingsScreen(
                                            openSection = openSection,
                                            onBackClick =
                                                dropUnlessResumed { navigator.closeSettings() },
                                            onSectionClick = { section ->
                                                navigator.openSettings(section)
                                            },
                                        )
                                    } else {
                                        SettingsScreen(
                                            openSection = openSection,
                                            onBackClick =
                                                dropUnlessResumed { navigator.closeSettings() },
                                            onSectionClick = { section ->
                                                navigator.openSettings(section)
                                            },
                                            onOpenYourYear = { year ->
                                                navigator.navigate(YourYearKey(year))
                                            },
                                        )
                                    }
                                }
                            }

                            entry<SettingsSectionKey>(metadata = settingsDetailPane()) { key ->
                                PinnedDrawerContentContainer(
                                    backgroundColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    if (isTelevision) {
                                        TvSettingsSectionScreen(
                                            section = key.section,
                                            onBackClick = { navigator.popIfTop(key) },
                                            onAddServerClick = {
                                                navigator.navigate(AddEditServerKey())
                                            },
                                            onEditServerClick = { serverId ->
                                                navigator.navigate(AddEditServerKey(serverId))
                                            },
                                            onAddAccountClick = { serverUrl ->
                                                navigator.navigate(LoginKey(serverUrl = serverUrl))
                                            },
                                        )
                                    } else {
                                        SettingsSectionScreen(
                                            section = key.section,
                                            onBackClick = { navigator.popIfTop(key) },
                                            onAddServerClick = {
                                                navigator.navigate(AddEditServerKey())
                                            },
                                            onEditServerClick = { serverId ->
                                                navigator.navigate(AddEditServerKey(serverId))
                                            },
                                            onAddAccountClick = { serverUrl ->
                                                navigator.navigate(LoginKey(serverUrl = serverUrl))
                                            },
                                        )
                                    }
                                }
                            }

                            entry<AddEditServerKey>(metadata = settingsDetailPane()) { key ->
                                PinnedDrawerContentContainer(
                                    backgroundColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    Box(modifier = Modifier.fillMaxSize().settingsDetailInsets()) {
                                        AddEditServerScreen(
                                            onBackClick = { navigator.popIfTop(key) },
                                            viewModel =
                                                hiltViewModel<
                                                    AddEditServerViewModel,
                                                    AddEditServerViewModel.Factory,
                                                > {
                                                    it.create(key)
                                                },
                                        )
                                    }
                                }
                            }

                            entry<LoginKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val loginViewModel =
                                    hiltViewModel<LoginViewModel, LoginViewModel.Factory> {
                                        it.create(key)
                                    }
                                val onLoginSuccess: () -> Unit = {
                                    Timber.d("Login success → home")
                                    navigator.resetToMain(HomeKey)
                                }
                                if (isTelevision) {
                                    TvLoginScreen(
                                        viewModel = loginViewModel,
                                        openedForServer = !key.serverUrl.isNullOrBlank(),
                                        onLoginSuccess = onLoginSuccess,
                                        onLeave = up.onBack,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    LoginScreen(
                                        viewModel = loginViewModel,
                                        onBackClick = if (up.hasPrevious) up.onBack else null,
                                        onLoginSuccess = onLoginSuccess,
                                        modifier = Modifier.fillMaxSize(),
                                        widthSizeClass = widthSizeClass,
                                    )
                                }
                            }

                            entry<MusicLibraryKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val musicLibraryViewModel =
                                    hiltViewModel<
                                        MusicLibraryViewModel,
                                        MusicLibraryViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                MusicLibraryScreen(
                                    onBackClick = up.onBack,
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onMusicArtistClick = { artistId ->
                                        navigator.navigateToMusicArtist(artistId)
                                    },
                                    onBrowseClick = { libraryId, libraryName, tab ->
                                        navigator.navigate(
                                            MusicBrowseKey(
                                                libraryId = libraryId,
                                                libraryName = libraryName,
                                                tab = tab,
                                            ),
                                        )
                                    },
                                    onOpenMusicPlayer = { navigator.navigateToMusicPlayer() },
                                    onPodcastEpisodeClick = { episodeId ->
                                        navigator.navigate(PodcastEpisodeDetailKey(episodeId))
                                    },
                                    viewModel = musicLibraryViewModel,
                                    onMenuClick = libraryMenuClick,
                                    isTopLevel = isTelevision,
                                )
                            }

                            entry<MusicBrowseKey> { key ->
                                val tab =
                                    LibraryFilter.entries.firstOrNull { it.name == key.tab }
                                        ?: LibraryFilter.Albums
                                val up = rememberUpNavigation(navigator, key)
                                val musicLibraryViewModel =
                                    hiltViewModel<
                                        MusicLibraryViewModel,
                                        MusicLibraryViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                MusicBrowseScreen(
                                    onBackClick = up.onBack,
                                    tab = tab,
                                    onProfileClick = { navigator.navigateToSettings() },
                                    onSearchClick = { navigator.navigateToSearch() },
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onMusicArtistClick = { artistId ->
                                        navigator.navigateToMusicArtist(artistId)
                                    },
                                    onMusicPlaylistClick = { playlistId ->
                                        navigator.navigateToMusicPlaylist(playlistId)
                                    },
                                    onMusicGenreClick = { genre, libraryId ->
                                        navigator.navigate(
                                            MusicGenreKey(
                                                genreName = genre.name,
                                                imageUrl = genre.imageUrl,
                                                genreId = genre.id?.toString(),
                                                libraryId = libraryId.toString(),
                                            ),
                                        )
                                    },
                                    onOpenMusicPlayer = { navigator.navigateToMusicPlayer() },
                                    onPodcastEpisodeClick = { episodeId ->
                                        navigator.navigate(PodcastEpisodeDetailKey(episodeId))
                                    },
                                    viewModel = musicLibraryViewModel,
                                )
                            }

                            entry<AudiobookDetailKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val audiobookDetailViewModel =
                                    hiltViewModel<
                                        AudiobookDetailViewModel,
                                        AudiobookDetailViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                AudiobookDetailScreen(
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    onPersonClick = { personId ->
                                        navigator.navigateToPerson(personId.toString())
                                    },
                                    onPlayClick = { book, startSeconds ->
                                        navigator.navigate(
                                            AudiobookshelfPlayerKey(
                                                itemId = book.playableParts.first().id.toString(),
                                                startPosition = startSeconds,
                                                source = Destination.AUDIOBOOK_SOURCE_JELLYFIN,
                                            ),
                                        )
                                    },
                                    widthSizeClass = widthSizeClass,
                                    viewModel = audiobookDetailViewModel,
                                )
                            }

                            entry<PodcastEpisodeDetailKey> { key ->
                                val podcastEpisodeDetailViewModel =
                                    hiltViewModel<
                                        PodcastEpisodeDetailViewModel,
                                        PodcastEpisodeDetailViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                PodcastEpisodeDetailScreen(
                                    onHomeClick = { navigator.navigateHome() },
                                    onShowClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId.toString())
                                    },
                                    onPlayEpisode = { episode, startSeconds ->
                                        navigator.navigate(
                                            AudiobookshelfPlayerKey(
                                                itemId = episode.id.toString(),
                                                startPosition = startSeconds,
                                                source = Destination.AUDIOBOOK_SOURCE_PODCAST,
                                                autoPlay = true,
                                            ),
                                        )
                                    },
                                    viewModel = podcastEpisodeDetailViewModel,
                                )
                            }

                            entry<BookDetailKey> { key ->
                                val bookContext = LocalContext.current
                                val up = rememberUpNavigation(navigator, key)
                                val bookDetailViewModel =
                                    hiltViewModel<
                                        BookDetailViewModel,
                                        BookDetailViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                BookDetailScreen(
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    onPersonClick = { personId ->
                                        navigator.navigateToPerson(personId.toString())
                                    },
                                    onBookClick = { book -> navigator.navigateToItem(book) },
                                    onReadClick = { book ->
                                        if (book.format == BookFormat.EPUB) {
                                            bookContext.startActivity(
                                                EpubReaderActivity.intent(bookContext, book.id),
                                            )
                                        } else {
                                            navigator.navigate(BookReaderKey(book.id.toString()))
                                        }
                                    },
                                    widthSizeClass = widthSizeClass,
                                    viewModel = bookDetailViewModel,
                                )
                            }

                            entry<BookReaderKey> { key ->
                                val readerContext = LocalContext.current
                                val pageReaderViewModel =
                                    hiltViewModel<
                                        PageReaderViewModel,
                                        PageReaderViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                PageReaderScreen(
                                    viewModel = pageReaderViewModel,
                                    onBack = { navigator.popIfTop(key) },
                                    onOpenBook = { next ->
                                        if (next.format == BookFormat.EPUB) {
                                            navigator.popIfTop(key)
                                            readerContext.startActivity(
                                                EpubReaderActivity.intent(readerContext, next.id),
                                            )
                                        } else {
                                            navigator.replaceTop(BookReaderKey(next.id.toString()))
                                        }
                                    },
                                )
                            }

                            entry<MusicAlbumKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val musicAlbumViewModel =
                                    hiltViewModel<
                                        MusicAlbumViewModel,
                                        MusicAlbumViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                MusicAlbumScreen(
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onMusicArtistClick = { artistId ->
                                        navigator.navigateToMusicArtist(artistId)
                                    },
                                    onMusicVideoClick = { videoId ->
                                        navigator.navigate(ItemDetailKey(videoId))
                                    },
                                    onPodcastEpisodeClick = { episodeId ->
                                        navigator.navigate(PodcastEpisodeDetailKey(episodeId))
                                    },
                                    onPlayPodcast = { episode ->
                                        navigator.navigate(
                                            AudiobookshelfPlayerKey(
                                                itemId = episode.id.toString(),
                                                source = Destination.AUDIOBOOK_SOURCE_PODCAST,
                                                autoPlay = true,
                                            ),
                                        )
                                    },
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    onNavigateUp = { navigator.popIfTop(key) },
                                    viewModel = musicAlbumViewModel,
                                )
                            }

                            entry<MusicArtistKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val musicArtistViewModel =
                                    hiltViewModel<
                                        MusicArtistViewModel,
                                        MusicArtistViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                MusicArtistScreen(
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onMusicVideoClick = { videoId ->
                                        navigator.navigate(ItemDetailKey(videoId))
                                    },
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    onNavigateUp = { navigator.popIfTop(key) },
                                    viewModel = musicArtistViewModel,
                                )
                            }

                            entry<PlaylistKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val playlistViewModel =
                                    hiltViewModel<PlaylistViewModel, PlaylistViewModel.Factory> {
                                        it.create(key)
                                    }
                                PlaylistScreen(
                                    onPlaylistDeleted = { navigator.popIfTop(key) },
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    viewModel = playlistViewModel,
                                )
                            }

                            entry<MusicGenreKey> { key ->
                                val up = rememberUpNavigation(navigator, key)
                                val musicGenreViewModel =
                                    hiltViewModel<
                                        MusicGenreViewModel,
                                        MusicGenreViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                MusicGenreScreen(
                                    onMusicAlbumClick = { albumId ->
                                        navigator.navigateToMusicAlbum(albumId)
                                    },
                                    onMusicArtistClick = { artistId ->
                                        navigator.navigateToMusicArtist(artistId)
                                    },
                                    onBackClick = up.onBack,
                                    onHomeClick = up.onHome,
                                    viewModel = musicGenreViewModel,
                                )
                            }

                            entry<AudiobookshelfPlayerKey>(metadata = audioPlayerMetadata) { key ->
                                val audiobookshelfPlayerViewModel =
                                    hiltViewModel<
                                        AudiobookshelfPlayerViewModel,
                                        AudiobookshelfPlayerViewModel.Factory,
                                    > {
                                        it.create(key)
                                    }
                                if (isTelevision) {
                                    TvAudiobookPlayerScreen(
                                        viewModel = audiobookshelfPlayerViewModel,
                                        onNavigateBack = dropUnlessResumed { navigator.goBack() },
                                    )
                                } else {
                                    AudiobookshelfPlayerScreen(
                                        sheet = playerSheet,
                                        viewModel = audiobookshelfPlayerViewModel,
                                        onNavigateBack = dropUnlessResumed { navigator.goBack() },
                                    )
                                }
                            }

                            entry<YourYearKey> { key ->
                                val yourYearViewModel =
                                    hiltViewModel<YourYearViewModel, YourYearViewModel.Factory> {
                                        it.create(key)
                                    }
                                YourYearScreen(
                                    viewModel = yourYearViewModel,
                                    onClose = dropUnlessResumed { navigator.goBack() },
                                    onShowMessage = { message -> transientSnackbar.show(message) },
                                    onOpenAudiobooks = null,
                                )
                            }

                            entry<MusicPlayerKey>(metadata = audioPlayerMetadata) {
                                val playerLifecycleOwner = LocalLifecycleOwner.current
                                val onNavigateToAlbum: (String) -> Unit = { albumId ->
                                    if (playerLifecycleOwner.isResumed()) {
                                        navigator.leaveMusicPlayerForAlbum(albumId)
                                    }
                                }
                                val onNavigateToArtist: (String) -> Unit = { artistId ->
                                    if (playerLifecycleOwner.isResumed()) {
                                        navigator.leaveMusicPlayerForArtist(artistId)
                                    }
                                }
                                if (isTelevision) {
                                    TvMusicPlayerScreen(
                                        onNavigateBack = dropUnlessResumed { navigator.goBack() },
                                        onNavigateToAlbum = onNavigateToAlbum,
                                        onNavigateToArtist = onNavigateToArtist,
                                    )
                                } else {
                                    MusicPlayerScreen(
                                        sheet = playerSheet,
                                        onNavigateBack = dropUnlessResumed { navigator.goBack() },
                                        onNavigateToAlbum = onNavigateToAlbum,
                                        onNavigateToArtist = onNavigateToArtist,
                                    )
                                }
                            }
                        }

                        val settingsSceneStrategy = rememberSettingsSceneStrategy()
                        val coverMotion =
                            remember(this@SharedTransitionLayout, isTelevision) {
                                CoverMotion(this@SharedTransitionLayout, isTelevision)
                            }
                        val entries = navigationState.toDecoratedEntries(entryProvider)
                        SideEffect {
                            playerSheet.publish(entries.lastOrNull()?.takeIf { it.isPlayerSheet })
                        }
                        CompositionLocalProvider(LocalCoverMotion provides coverMotion) {
                            NavDisplay(
                                entries = entries.filterNot { it.isPlayerSheet },
                                modifier = Modifier.fillMaxSize(),
                                sceneStrategies = listOf(settingsSceneStrategy),
                                sharedTransitionScope = this@SharedTransitionLayout,
                                transitionSpec = { screenChange() },
                                popTransitionSpec = { screenChange() },
                                predictivePopTransitionSpec = { screenChange() },
                                onBack = {
                                    if (
                                        isTelevision &&
                                            settingsSceneStrategy.listFocus.hasFocus &&
                                            navigator.currentKey is SettingsSectionKey
                                    ) {
                                        navigator.closeSettings()
                                    } else {
                                        navigator.goBack()
                                    }
                                },
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            snackbar = { data -> AFinitySnackbar(data) },
                            modifier =
                                Modifier.align(Alignment.BottomCenter)
                                    .padding(
                                        start = pinnedDrawerStartInset,
                                        bottom = max(globalPlayerOffset, navBarBottom) + 8.dp,
                                    ),
                        )

                        if (!isTelevision) {
                            MiniPlayerSlot(
                                sheet = playerSheet,
                                modifier =
                                    Modifier.align(Alignment.BottomCenter)
                                        .padding(start = pinnedDrawerStartInset)
                                        .navigationBarsPadding()
                                        .onSizeChanged { size ->
                                            if (playerSheet.miniHeight > 0) {
                                                miniPlayerCardHeight =
                                                    with(density) { size.height.toDp() }
                                            }
                                        },
                            )
                        }
                    }
                }
            }
        }

        val pinnedDrawerBlurState =
            rememberPinnedDrawerBlurState(enabled = { isPinnedDrawerVisible })
        val renderDrawerContent: @Composable (Boolean) -> Unit = { isPinned ->
            AppNavigationDrawerContent(
                currentKey = screenKey,
                userName = mainUiState.userName,
                userProfileImageUrl = mainUiState.userProfileImageUrl,
                serverName = serverName,
                connectionType = connectionType,
                isAdmin = isAdmin,
                isOffline = isOffline,
                favoritesCount = favoritesCount,
                hasLiveTvAccess = hasLiveTvAccess,
                libraries = libraries,
                selectedLibraryId = selectedLibraryId,
                onDestinationClick = { destination ->
                    if (!isPinned) {
                        coroutineScope.launch { railState.collapse() }
                    }
                    if (isOnLibraryEntry) navigator.truncateCurrent()
                    navigator.navigate(destination.key)
                },
                onLibraryClick = { library ->
                    if (!isPinned) {
                        coroutineScope.launch { railState.collapse() }
                    }
                    if (library.id.toString() != selectedLibraryId) {
                        navigator.navigateFromHome(Destination.libraryKey(library))
                    }
                },
                onSettingsClick = {
                    if (!isPinned) {
                        coroutineScope.launch { railState.collapse() }
                    }
                    navigator.openSettings()
                },
                onAddAccountClick = { server ->
                    if (!isPinned) {
                        coroutineScope.launch { railState.collapse() }
                    }
                    navigator.navigate(LoginKey(serverUrl = server.address))
                },
                onCloseDrawer = {
                    if (!isPinned) {
                        coroutineScope.launch { railState.collapse() }
                    }
                },
                isPinned = isPinned,
                onSystemSettingsClick = null,
            )
        }

        if (isTelevision) {
            TvNavigationFrame(
                tabs = tvTabs,
                selectedKey = screenKey ?: HomeKey,
                accountKey = lastAccountKey,
                isHomeShown = { navigator.currentKey == HomeKey },
                onTabClick = { tab ->
                    when (val key = tab.key) {
                        HomeKey -> navigator.navigateHome()
                        is LibraryContentKey,
                        is MusicLibraryKey -> navigator.navigateFromHome(key)
                        else -> navigator.navigate(key)
                    }
                    true
                },
                onAddAccount = { server ->
                    navigator.navigate(LoginKey(serverUrl = server.address))
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                drawerBody()
            }
        } else {
            BehindPlayerSheet(sheet = playerSheet) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier =
                            Modifier.fillMaxSize().pinnedDrawerBlurSource(pinnedDrawerBlurState),
                    ) {
                        drawerBody()
                    }

                    if (isPinnedDrawerVisible) {
                        AppPinnedNavigationDrawer(
                            blurState = pinnedDrawerBlurState,
                            modifier = Modifier.align(Alignment.TopStart),
                        ) {
                            renderDrawerContent(true)
                        }
                    } else if (!shouldPinDrawer) {
                        AppModalNavigationDrawer(state = railState) { renderDrawerContent(false) }
                    }
                }
            }
            CompositionLocalProvider(LocalSideSheetEnabled provides true) {
                AudioPlayerSheetOverlay(
                    sheet = playerSheet,
                    hasMiniPlayer = hasMiniPlayer,
                    audiobookshelfPlaybackManager = viewModel.audiobookshelfPlaybackManager,
                    musicPlaybackManager = viewModel.musicPlaybackManager,
                    audiobookshelfPlayer = viewModel.audiobookshelfPlayer,
                    castManager = viewModel.castManager,
                    navigator = navigator,
                    onClose = { navigator.goBack() },
                )
            }
            PlayerSheetSnackbar(
                sheet = playerSheet,
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        val isAuthenticating = authState !is AuthenticationState.Authenticated

        ReportAppStartupReady {
            currentKey is LoginKey ||
                (currentKey !is SplashKey && !isAuthenticating && !appLoadingState.isLoading)
        }

        AnimatedVisibility(
            visible =
                accountSwitch == null &&
                    currentKey !is LoginKey &&
                    (isAuthenticating || appLoadingState.isLoading),
            enter = fadeIn(animationSpec = tween(400)),
            exit = fadeOut(animationSpec = tween(400)),
        ) {
            AfinitySplashScreen(
                statusText =
                    if (isAuthenticating) {
                        stringResource(R.string.splash_status_authenticating)
                    } else {
                        appLoadingState.loadingPhase.ifEmpty {
                            stringResource(R.string.status_loading)
                        }
                    },
                progress = if (isAuthenticating) null else appLoadingState.loadingProgress,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    AccountSwitchOverlay(
        switch = accountSwitch,
        isHomeComing = {
            val key = navigator.currentKey
            key == null || key is SplashKey || key is LoginKey || key == HomeKey
        },
        onFinished = viewModel::finishAccountSwitch,
        onFailed = { accountName ->
            val message = context.getString(R.string.tv_profile_switch_failed_fmt, accountName)
            if (isTelevision) {
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            } else {
                coroutineScope.launch { snackbarHostState.showSnackbar(message) }
            }
        },
    )

    if (!isPreAuth) {
        val needsLocalNetworkPermission by
            mainViewModel.needsLocalNetworkPermission.collectAsStateWithLifecycle()

        if (needsLocalNetworkPermission && accountSwitch == null) {
            AlertDialog(
                properties = afinityDialogProperties(),
                onDismissRequest = mainViewModel::dismissLocalNetworkPermissionPrompt,
                title = { Text(text = stringResource(R.string.local_network_permission_title)) },
                text = {
                    Text(text = stringResource(R.string.local_network_permission_offline_body))
                },
                confirmButton = {
                    LocalNetworkPermissionGrantButton(
                        onGranted = mainViewModel::onLocalNetworkPermissionGranted,
                    )
                },
                dismissButton = {
                    TextButton(onClick = mainViewModel::dismissLocalNetworkPermissionPrompt) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                },
            )
        }

        val unsupportedServerVersion by
            viewModel.unsupportedServerVersion.collectAsStateWithLifecycle()

        val onEscapeRoute =
            currentKey?.isSettingsDetail() == true &&
                navigator.visibleKeys
                    .filterIsInstance<SettingsSectionKey>()
                    .lastOrNull()
                    ?.section == SettingsPaneDestination.ServerManagement

        if (unsupportedServerVersion != null && !onEscapeRoute) {
            var showSessionSwitcher by rememberSaveable { mutableStateOf(false) }
            val sessionSwitcherSheetState = rememberAfinitySheetState()

            if (accountSwitch == null) {
                UnsupportedServerDialog(
                    version = unsupportedServerVersion,
                    onSwitchAccount = { showSessionSwitcher = true },
                    onServerSettings = {
                        navigator.openSettings(SettingsPaneDestination.ServerManagement)
                    },
                )
            }

            if (showSessionSwitcher) {
                SessionSwitcherBottomSheet(
                    onDismiss = { showSessionSwitcher = false },
                    onAddAccountClick = { server ->
                        showSessionSwitcher = false
                        navigator.navigate(LoginKey(serverUrl = server.address))
                    },
                    sheetState = sessionSwitcherSheetState,
                )
            }
        }
    }
}

private class ViewModelStoreOwnerHolder(var owner: ViewModelStoreOwner? = null)

private const val FADE_MILLIS = 700
private const val TV_FADE_MILLIS = 220

internal fun navigationFade(isTelevision: Boolean): ContentTransform {
    val millis = if (isTelevision) TV_FADE_MILLIS else FADE_MILLIS
    return fadeIn(animationSpec = tween(millis)) togetherWith fadeOut(animationSpec = tween(millis))
}

private fun LifecycleOwner.isResumed(): Boolean =
    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

private fun Navigator.leaveMusicPlayerForAlbum(albumId: String) {
    leaveMusicPlayerFor(MusicAlbumKey(albumId))
}

private fun Navigator.leaveMusicPlayerForArtist(artistId: String) {
    leaveMusicPlayerFor(MusicArtistKey(artistId))
}

private fun Navigator.leaveMusicPlayerFor(target: NavKey) {
    val keys = visibleKeys
    if (keys.size > 1 && keys[keys.size - 2] == target) {
        goBack()
    } else {
        replaceTop(target)
    }
}

private fun Navigator.navigateToSearch() {
    navigate(SearchKey)
}

private fun Navigator.navigateToSettings() {
    openSettings()
}

private fun Navigator.navigateToPerson(personId: String) {
    navigate(PersonKey(personId))
}

private fun Navigator.navigateToSeries(seriesId: String) {
    navigate(ItemDetailKey(itemId = seriesId, itemType = "Series"))
}

private fun Navigator.browseHome() {
    navigate(HomeKey)
}

private fun Navigator.navigateToLiveTvProgram(programId: String) {
    navigate(LiveTvProgramKey(programId))
}

private fun Navigator.navigateToLiveTvChannel(channelId: String) {
    navigate(LiveTvChannelKey(channelId))
}

private fun Navigator.navigateToMusicPlayer() {
    navigate(MusicPlayerKey)
}

private fun Navigator.navigateToMusicAlbum(albumId: String) {
    navigate(MusicAlbumKey(albumId))
}

private fun Navigator.navigateToMusicArtist(artistId: String) {
    navigate(MusicArtistKey(artistId))
}

private fun Navigator.navigateToMusicPlaylist(playlistId: String) {
    navigate(PlaylistKey(playlistId, audioOnly = true))
}

private fun Navigator.navigateToSeason(season: AfinitySeason) {
    navigate(
        ItemDetailKey(
            itemId = season.id.toString(),
            itemType = "Season",
            seriesId = season.seriesId.toString(),
        ),
    )
}

private fun Navigator.navigateToPhoto(
    photo: AfinityPhoto,
    sortBy: SortBy = SortBy.NAME,
    descending: Boolean = false,
) {
    val parentId = photo.parentId ?: photo.albumId ?: return
    navigate(
        PhotoViewerKey(
            parentId = parentId.toString(),
            startId = photo.id.toString(),
            sortBy = sortBy.name,
            descending = descending,
        ),
    )
}

private fun Navigator.navigateToItem(item: AfinityItem) {
    if (item is AfinityPhoto) {
        navigateToPhoto(item)
        return
    }
    if (item is AfinityPhotoAlbum) {
        navigate(FolderContentKey(item.id.toString(), item.name, gallery = true))
        return
    }
    if (item is AfinityVideoPlaylist) {
        navigate(PlaylistKey(item.id.toString()))
        return
    }
    if (item is AfinityBook) {
        navigate(BookDetailKey(item.id.toString()))
        return
    }
    if (item is AfinityAudiobook) {
        val partId = item.playableParts.first().id
        navigate(AudiobookDetailKey(partId.toString()))
        return
    }
    navigate(
        ItemDetailKey(
            itemId = item.id.toString(),
            itemType =
                when (item) {
                    is AfinityShow -> "Series"
                    is AfinitySeason -> "Season"
                    is AfinityMovie -> "Movie"
                    is AfinityBoxSet -> "BoxSet"
                    is AfinityVideo -> "Video"
                    is AfinityMusicVideo -> "MusicVideo"
                    else -> null
                },
            seriesId = (item as? AfinitySeason)?.seriesId?.toString(),
        ),
    )
}
