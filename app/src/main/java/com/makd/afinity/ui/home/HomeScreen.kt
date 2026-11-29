@file:UnstableApi

package com.makd.afinity.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.makd.afinity.R
import com.makd.afinity.R.drawable.ic_launcher_monochrome
import com.makd.afinity.data.manager.UnreachableReason
import com.makd.afinity.data.models.CustomSectionCardStyle
import com.makd.afinity.data.models.GenreType
import com.makd.afinity.data.models.HomeRow
import com.makd.afinity.data.models.media.AfinityAudiobook
import com.makd.afinity.data.models.media.AfinityBook
import com.makd.afinity.data.models.media.AfinityCollection
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.data.podcasts.mergeContinueListening
import com.makd.afinity.navigation.LocalPlayerOffset
import com.makd.afinity.tvlauncher.LocalTvLauncherStatus
import com.makd.afinity.tvlauncher.ui.TvAppsRowSection
import com.makd.afinity.tvlauncher.ui.TvLauncherFallbackPanel
import com.makd.afinity.tvlauncher.ui.TvLauncherTopBarActions
import com.makd.afinity.ui.components.AfinityScreen
import com.makd.afinity.ui.components.AfinityScreenMode
import com.makd.afinity.ui.components.AfinityTopAppBar
import com.makd.afinity.ui.components.AppBarProfile
import com.makd.afinity.ui.components.EpisodeOverlayHandler
import com.makd.afinity.ui.components.FullScreenEmpty
import com.makd.afinity.ui.components.FullScreenError
import com.makd.afinity.ui.components.FullScreenLoading
import com.makd.afinity.ui.components.HeroCarousel
import com.makd.afinity.ui.components.afinityTopAppBarHeight
import com.makd.afinity.ui.components.heroCarouselLayoutHeight
import com.makd.afinity.ui.components.rememberCardRowListState
import com.makd.afinity.ui.components.rememberTopBarBlurState
import com.makd.afinity.ui.components.topBarBlurBackdrop
import com.makd.afinity.ui.components.topBarBlurSource
import com.makd.afinity.ui.downloads.DownloadedCategory
import com.makd.afinity.ui.home.components.AudiobookRowSection
import com.makd.afinity.ui.home.components.ContinueListeningRowSection
import com.makd.afinity.ui.home.components.ContinueReadingSection
import com.makd.afinity.ui.home.components.DownloadedAudiobooksSection
import com.makd.afinity.ui.home.components.DownloadedMusicAlbumsSection
import com.makd.afinity.ui.home.components.DownloadedMusicTracksSection
import com.makd.afinity.ui.home.components.FranchisesSection
import com.makd.afinity.ui.home.components.GenreSection
import com.makd.afinity.ui.home.components.HighestRatedSection
import com.makd.afinity.ui.home.components.ItemsRowSection
import com.makd.afinity.ui.home.components.LatestGalleryRowSection
import com.makd.afinity.ui.home.components.LatestMusicVideoRowSection
import com.makd.afinity.ui.home.components.LatestPodcastRowSection
import com.makd.afinity.ui.home.components.LibrariesSection
import com.makd.afinity.ui.home.components.MovieRecommendationSection
import com.makd.afinity.ui.home.components.NextUpSection
import com.makd.afinity.ui.home.components.OptimizedContinueWatchingSection
import com.makd.afinity.ui.home.components.OptimizedLatestMoviesSection
import com.makd.afinity.ui.home.components.OptimizedLatestTvSeriesSection
import com.makd.afinity.ui.home.components.PendingSection
import com.makd.afinity.ui.home.components.PersonFromMovieSection
import com.makd.afinity.ui.home.components.PersonSection
import com.makd.afinity.ui.home.components.PopularStudiosSection
import com.makd.afinity.ui.home.components.RowSkeleton
import com.makd.afinity.ui.home.components.ShowGenreSection
import com.makd.afinity.ui.home.components.SpotlightCarousel
import com.makd.afinity.ui.home.components.UpcomingEpisodesSection
import com.makd.afinity.ui.main.MainUiState
import com.makd.afinity.ui.music.library.startMusicService
import com.makd.afinity.ui.music.player.MusicPlayerViewModel
import com.makd.afinity.ui.podcast.resumePositionMs
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.theme.CardDimensions.landscapeWidth
import com.makd.afinity.ui.theme.CardDimensions.portraitWidth
import com.makd.afinity.ui.utils.LocalIsTelevision
import com.makd.afinity.ui.utils.LocalTopBarButtonsFocusable
import com.makd.afinity.ui.utils.rememberTopBarScrollProgress
import com.makd.afinity.ui.utils.topBarScrollKey
import com.makd.afinity.util.ReportHomeDrawn
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    mainUiState: MainUiState,
    onItemClick: (AfinityItem) -> Unit,
    onPlayClick: (AfinityItem) -> Unit,
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    onServerManagementClick: () -> Unit,
    onLibraryClick: (AfinityCollection) -> Unit,
    onDownloadedCategoryClick: (DownloadedCategory) -> Unit,
    onMusicAlbumClick: (String) -> Unit,
    onOpenMusicPlayer: () -> Unit,
    onStudioClick: (String) -> Unit,
    onFranchiseClick: (String) -> Unit,
    onCustomSectionClick: (String) -> Unit,
    onSeriesClick: (String) -> Unit,
    onPersonClick: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
    playerViewModel: MusicPlayerViewModel = hiltViewModel(),
    onPodcastEpisodeClick: (String) -> Unit = {},
    onPlayAudiobook: (AfinityAudiobook) -> Unit = onItemClick,
    onAbsItemClick: (String) -> Unit = {},
    onMenuClick: (() -> Unit)? = null,
    hideLibrariesSection: Boolean = false,
    homeScrollToTopTrigger: Long = 0L,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFetchingRandom by viewModel.isFetchingRandomItem.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val playerOffset = LocalPlayerOffset.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val randomNoneMessage = stringResource(R.string.random_item_none)
    val isTvLauncherUiActive =
        LocalIsTelevision.current && LocalTvLauncherStatus.current.isLauncherUiActive

    ReportHomeDrawn {
        !uiState.isLoading &&
            (uiState.heroLoaded ||
                uiState.libraries.isNotEmpty() ||
                (uiState.isOffline && uiState.offlineContentLoaded) ||
                uiState.heroCarouselItems.isNotEmpty() ||
                uiState.latestMovies.isNotEmpty() ||
                uiState.latestTvSeries.isNotEmpty() ||
                uiState.continueWatching.isNotEmpty() ||
                uiState.error != null)
    }

    val lazyListState = rememberLazyListState()
    val scrollToTopScope = rememberCoroutineScope()
    val topBarFocusState = rememberHomeTvTopBarFocusState()
    var lastHandledNonTvHomeTrigger by rememberSaveable {
        mutableLongStateOf(homeScrollToTopTrigger)
    }
    LaunchedEffect(homeScrollToTopTrigger, topBarFocusState.isTelevision) {
        if (
            !topBarFocusState.isTelevision && homeScrollToTopTrigger != lastHandledNonTvHomeTrigger
        ) {
            lastHandledNonTvHomeTrigger = homeScrollToTopTrigger
            if (
                lazyListState.firstVisibleItemIndex > 0 ||
                    lazyListState.firstVisibleItemScrollOffset > 0
            ) {
                lazyListState.animateScrollToItem(0)
            }
        }
    }
    val showScrollToTop by
        remember(lazyListState, topBarFocusState.isTelevision) {
            computedStateOf {
                shouldShowHomeScrollToTop(
                    isTelevision = topBarFocusState.isTelevision,
                    firstVisibleItemIndex = lazyListState.firstVisibleItemIndex,
                )
            }
        }
    val continueWatchingScrollState = rememberCardRowListState()
    val nextUpMerged =
        !uiState.isOffline &&
            uiState.mergeContinueWatchingNextUp &&
            HomeRow.NEXT_UP !in uiState.hiddenRows
    val continueWatchingItems =
        when {
            uiState.isOffline -> uiState.offlineContinueWatching
            nextUpMerged ->
                remember(uiState.continueWatching, uiState.nextUp, uiState.continueWatchingOrder) {
                    uiState.continueWatchingOrder.interleave(
                        uiState.continueWatching,
                        uiState.nextUp,
                    )
                }
            else -> uiState.continueWatching
        }
    val continueListeningEntries =
        remember(uiState.continueListening, uiState.continueListeningPodcasts) {
            mergeContinueListening(
                uiState.continueListening,
                uiState.continueListeningPodcasts,
            )
        }
    LaunchedEffect(continueWatchingItems.firstOrNull()?.id) {
        if (continueWatchingItems.isNotEmpty()) {
            if (
                continueWatchingScrollState.firstVisibleItemIndex == 0 &&
                    !continueWatchingScrollState.isScrollInProgress
            ) {
                continueWatchingScrollState.scrollToItem(0)
            }
        }
    }

    val heroEnabled = !uiState.isOffline && HomeRow.HERO_CAROUSEL !in uiState.hiddenRows
    val showCarousel = heroEnabled && uiState.heroCarouselItems.isNotEmpty()
    val heroPending = heroEnabled && !uiState.heroLoaded
    val topBarBlurProgress =
        rememberTopBarScrollProgress(lazyListState, hasHeroSlot = showCarousel || heroPending)
    val topBarBlurState =
        rememberTopBarBlurState(
            progress = { topBarBlurProgress.value },
            scrollKey = { lazyListState.topBarScrollKey() },
        )

    DisposableEffect(Unit) { onDispose { viewModel.clearSelectedEpisode() } }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onScreenResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val latestLibraryRows =
        remember(
            uiState.libraries,
            uiState.separateMovieLibrarySections,
            uiState.separateTvLibrarySections,
            uiState.separateMixedLibrarySections,
            uiState.hiddenRows,
        ) {
            buildLatestLibraryRows(
                libraries = uiState.libraries,
                movieSections =
                    if (HomeRow.LATEST_MOVIES in uiState.hiddenRows) emptyList()
                    else uiState.separateMovieLibrarySections,
                tvSections =
                    if (HomeRow.LATEST_TV in uiState.hiddenRows) emptyList()
                    else uiState.separateTvLibrarySections,
                mixedSections =
                    if (uiState.hiddenRows.containsAll(LATEST_ROWS)) emptyList()
                    else uiState.separateMixedLibrarySections,
            )
        }

    AfinityScreen(
        topBar = { backgroundOpacity ->
            CompositionLocalProvider(
                LocalTopBarButtonsFocusable provides topBarFocusState.canFocusTopBar,
            ) {
                AfinityTopAppBar(
                    title = {
                        if (onMenuClick == null && widthSizeClass == WindowWidthSizeClass.Compact) {
                            Box(
                                modifier =
                                    Modifier.size(36.dp)
                                        .background(Color.Black.copy(alpha = 0.3f), CircleShape)
                                        .clip(CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = ic_launcher_monochrome),
                                    contentDescription = stringResource(R.string.cd_app_logo),
                                    modifier = Modifier.size(52.dp).fillMaxSize(),
                                    colorFilter =
                                        ColorFilter.tint(MaterialTheme.colorScheme.primary),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                    },
                    modifier =
                        Modifier.topBarBlurBackdrop(
                                topBarBlurState,
                                containerColor = MaterialTheme.colorScheme.background,
                            )
                            .onFocusChanged { topBarFocusState.onTopBarFocusChanged(it.hasFocus) },
                    onMenuClick = onMenuClick,
                    onSearchClick = onSearchClick,
                    onRandomClick = {
                        scrollToTopScope.launch {
                            val item = viewModel.getRandomUnwatchedItem()
                            if (item != null) {
                                onItemClick(item)
                            } else {
                                snackbarHostState.showSnackbar(randomNoneMessage)
                            }
                        }
                    },
                    profile =
                        AppBarProfile(
                            onClick = onProfileClick,
                            name = mainUiState.userName,
                            imageUrl = mainUiState.userProfileImageUrl,
                        ),
                    backgroundOpacity = backgroundOpacity,
                    actions = {
                        if (isTvLauncherUiActive) {
                            TvLauncherTopBarActions()
                        }
                    },
                    isFetchingRandom = isFetchingRandom,
                )
            }
        },
        modifier = modifier,
        mode = AfinityScreenMode.Immersive,
    ) {
        val offlineAndEmpty =
            uiState.isOffline &&
                uiState.offlineContentLoaded &&
                uiState.offlineContinueWatching.isEmpty() &&
                uiState.offlineNextUp.isEmpty() &&
                uiState.downloadedMovies.isEmpty() &&
                uiState.downloadedShows.isEmpty() &&
                uiState.downloadedVideos.isEmpty() &&
                uiState.downloadedBooks.isEmpty() &&
                uiState.downloadedJellyfinAudiobooks.isEmpty() &&
                uiState.downloadedAudiobooks.isEmpty() &&
                uiState.downloadedPodcastEpisodes.isEmpty() &&
                uiState.downloadedMusicAlbums.isEmpty() &&
                uiState.downloadedMusicTracks.isEmpty()

        uiState.error?.let { error ->
            SideEffect {
                topBarFocusState.syncListState(
                    isShowingHomeList = false,
                    topmostRowKey = null,
                    isListLoading = false,
                )
            }
            if (isTvLauncherUiActive) {
                TvLauncherFallbackPanel(
                    title = stringResource(R.string.home_error_title),
                    message = error,
                    actionText = stringResource(R.string.action_retry),
                    onActionClick = { viewModel.retryInitialLoad() },
                    modifier = Modifier.background(MaterialTheme.colorScheme.background),
                )
            } else {
                FullScreenError(
                    message = error,
                    modifier = Modifier.background(MaterialTheme.colorScheme.background),
                    actionText = stringResource(R.string.action_retry),
                    onActionClick = { viewModel.retryInitialLoad() },
                )
            }
        }
            ?: run {
                if (uiState.isOffline && !uiState.offlineContentLoaded) {
                    SideEffect {
                        topBarFocusState.syncListState(
                            isShowingHomeList = false,
                            topmostRowKey = null,
                            isListLoading = false,
                        )
                    }
                    FullScreenLoading(
                        modifier = Modifier.background(MaterialTheme.colorScheme.background),
                    )
                    return@run
                }
                if (offlineAndEmpty) {
                    SideEffect {
                        topBarFocusState.syncListState(
                            isShowingHomeList = false,
                            topmostRowKey = null,
                            isListLoading = false,
                        )
                    }
                    val noRoute = uiState.offlineReason == UnreachableReason.NO_ROUTE
                    val emptyTitle =
                        stringResource(
                            if (noRoute) R.string.offline_no_route_title
                            else R.string.offline_empty_title,
                        )
                    val emptyMessage =
                        stringResource(
                            if (noRoute) R.string.offline_no_route_message
                            else R.string.offline_empty_message,
                        )
                    if (isTvLauncherUiActive) {
                        TvLauncherFallbackPanel(
                            title = emptyTitle,
                            message = emptyMessage,
                            actionText =
                                stringResource(
                                    if (noRoute) R.string.offline_no_route_action
                                    else R.string.action_retry,
                                ),
                            onActionClick =
                                if (noRoute) onServerManagementClick
                                else {
                                    { viewModel.retryInitialLoad() }
                                },
                            modifier = Modifier.background(MaterialTheme.colorScheme.background),
                        )
                    } else {
                        FullScreenEmpty(
                            icon = painterResource(R.drawable.ic_server_off),
                            title = emptyTitle,
                            message = emptyMessage,
                            actionText =
                                if (noRoute) stringResource(R.string.offline_no_route_action)
                                else null,
                            onActionClick = if (noRoute) onServerManagementClick else null,
                            modifier = Modifier.background(MaterialTheme.colorScheme.background),
                        )
                    }
                    return@run
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    LocalDensity.current
                    val statusBarHeight =
                        WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    val bottomPadding =
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val heroHeight = heroCarouselLayoutHeight()

                    val baseModifier =
                        Modifier.fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                            )

                    val showLibrariesSection =
                        !uiState.isOffline &&
                            uiState.libraries.isNotEmpty() &&
                            !hideLibrariesSection &&
                            HomeRow.LIBRARIES !in uiState.hiddenRows
                    val showContinueWatching =
                        if (uiState.isOffline) {
                            continueWatchingItems.isNotEmpty() &&
                                HomeRow.CONTINUE_WATCHING !in uiState.hiddenRows
                        } else {
                            uiState.showsFixedRow(
                                HomeRow.CONTINUE_WATCHING,
                                hasItems = continueWatchingItems.isNotEmpty(),
                                loaded = HomeRow.CONTINUE_WATCHING in uiState.loadedPlaybackRows,
                            )
                        }
                    val showContinueReadingSlot =
                        !uiState.isOffline &&
                            uiState.showsFixedRow(
                                HomeRow.CONTINUE_READING,
                                hasItems = uiState.continueReading.isNotEmpty(),
                                loaded = HomeRow.CONTINUE_READING in uiState.loadedPlaybackRows,
                            )
                    val showContinueListeningSlot =
                        !uiState.isOffline &&
                            uiState.showsFixedRow(
                                HomeRow.CONTINUE_LISTENING,
                                hasItems = continueListeningEntries.isNotEmpty(),
                                loaded = HomeRow.CONTINUE_LISTENING in uiState.loadedPlaybackRows,
                            )
                    val showNextUpSlot =
                        !uiState.isOffline &&
                            !nextUpMerged &&
                            uiState.showsFixedRow(
                                HomeRow.NEXT_UP,
                                hasItems = uiState.nextUp.isNotEmpty(),
                                loaded = HomeRow.NEXT_UP in uiState.loadedPlaybackRows,
                            )
                    val showUpcomingSlot =
                        !uiState.isOffline &&
                            uiState.showsFixedRow(
                                HomeRow.UPCOMING_EPISODES,
                                hasItems = uiState.upcomingEpisodes.isNotEmpty(),
                                loaded = uiState.upcomingLoaded,
                            )
                    val showHighestRatedSlot =
                        !uiState.isOffline &&
                            uiState.showsFixedRow(
                                HomeRow.CRITICS_CHOICE,
                                hasItems = uiState.highestRated.isNotEmpty(),
                                loaded = uiState.highestRatedLoaded,
                            )
                    val showFranchisesSlot =
                        !uiState.isOffline &&
                            uiState.showsFixedRow(
                                HomeRow.FRANCHISES,
                                hasItems = uiState.franchises.isNotEmpty(),
                                loaded = uiState.franchisesLoaded,
                            )
                    val showWatchAgainSlot =
                        !uiState.isOffline &&
                            uiState.showsFixedRow(
                                HomeRow.WATCH_AGAIN,
                                hasItems = uiState.watchAgain.isNotEmpty(),
                                loaded = uiState.watchAgainLoaded,
                            )
                    val showPopularStudiosSlot =
                        !uiState.isOffline &&
                            uiState.showsFixedRow(
                                HomeRow.POPULAR_STUDIOS,
                                hasItems = uiState.popularStudios.isNotEmpty(),
                                loaded = uiState.popularStudiosLoaded,
                            )
                    val latestLibraryRowKeys =
                        remember(latestLibraryRows) {
                            latestLibraryRows.map { row ->
                                when (row) {
                                    is LatestLibraryRow.Movies -> "movie_lib_${row.library.id}"
                                    is LatestLibraryRow.Shows -> "tv_lib_${row.library.id}"
                                    is LatestLibraryRow.Mixed -> "mixed_lib_${row.library.id}"
                                }
                            }
                        }

                    val focusPlan =
                        rememberHomeTvFocusPlan(
                            showCarousel = showCarousel,
                            heroPending = heroPending,
                            uiState = uiState,
                            isTvLauncherUiActive = isTvLauncherUiActive,
                            showLibrariesSection = showLibrariesSection,
                            showContinueWatching = showContinueWatching,
                            hasContinueWatchingItems = continueWatchingItems.isNotEmpty(),
                            showContinueReadingSlot = showContinueReadingSlot,
                            showContinueListeningSlot = showContinueListeningSlot,
                            hasContinueListeningItems = continueListeningEntries.isNotEmpty(),
                            showNextUpSlot = showNextUpSlot,
                            showUpcomingSlot = showUpcomingSlot,
                            showHighestRatedSlot = showHighestRatedSlot,
                            showFranchisesSlot = showFranchisesSlot,
                            showWatchAgainSlot = showWatchAgainSlot,
                            showPopularStudiosSlot = showPopularStudiosSlot,
                            nextUpMerged = nextUpMerged,
                            latestLibraryRowKeys = latestLibraryRowKeys,
                        )
                    SideEffect {
                        topBarFocusState.syncListState(
                            isShowingHomeList = true,
                            topmostRowKey = focusPlan.topmostRowKey,
                            isListLoading = focusPlan.isListLoading,
                        )
                    }
                    val tvFocus =
                        rememberHomeTvFocusState(
                            target = focusPlan.target,
                            topBarFocusState = topBarFocusState,
                        )
                    var isHeroFocused by remember { mutableStateOf(false) }

                    HomeTvInitialFocusEffect(lazyListState = lazyListState, tvFocus = tvFocus)
                    HomeTvResetToInitialEffect(
                        homeResetTrigger = homeScrollToTopTrigger,
                        lazyListState = lazyListState,
                        tvFocus = tvFocus,
                        topmostRowKey = focusPlan.topmostRowKey,
                    )
                    HomeTvReturnFocusEffect(tvFocus = tvFocus)
                    HomeTvHeroFocusScrollEffect(
                        isHeroFocused = isHeroFocused,
                        lazyListState = lazyListState,
                    )

                    LazyColumn(
                        state = lazyListState,
                        modifier =
                            Modifier.fillMaxSize()
                                .topBarBlurSource(topBarBlurState)
                                .then(
                                    if (tvFocus.isTelevision) {
                                        Modifier.focusRequester(tvFocus.listFocusRequester)
                                            .focusGroup()
                                    } else {
                                        Modifier
                                    },
                                ),
                        contentPadding =
                            PaddingValues(
                                top =
                                    if (!heroEnabled) statusBarHeight + afinityTopAppBarHeight()
                                    else 0.dp,
                                bottom = max(bottomPadding, playerOffset) + 16.dp,
                            ),
                    ) {
                        item(key = "hero_carousel", contentType = "hero_carousel") {
                            if (showCarousel) {
                                HeroCarousel(
                                    items = uiState.heroCarouselItems,
                                    slideSeconds = uiState.heroSettings.slideSeconds,
                                    indicator = uiState.heroSettings.indicator,
                                    isScrollingProvider = { lazyListState.isScrollInProgress },
                                    onWatchNowClick = onPlayClick,
                                    onPlayTrailerClick = { item ->
                                        viewModel.onPlayTrailerClick(context, item)
                                    },
                                    onMoreInformationClick = onItemClick,
                                    modifier =
                                        Modifier.then(
                                                if (tvFocus.isTelevision) {
                                                    Modifier.tvHeroPinBringIntoViewToTop()
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .onFocusChanged {
                                                isHeroFocused = it.hasFocus
                                                if (tvFocus.isTelevision) {
                                                    if (it.hasFocus) {
                                                        tvFocus.onRowFocused(HERO_CAROUSEL_ROW_KEY)
                                                    } else {
                                                        tvFocus.onRowUnfocused(
                                                            HERO_CAROUSEL_ROW_KEY,
                                                        )
                                                    }
                                                }
                                            },
                                )
                            } else if (heroPending) {
                                Spacer(modifier = Modifier.fillMaxWidth().height(heroHeight))
                            }
                        }

                        if (isTvLauncherUiActive) {
                            item(key = "tv_launcher_apps", contentType = "tv_apps_row") {
                                HomeTvRowBox(
                                    rowKey = "tv_launcher_apps",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    TvAppsRowSection()
                                }
                            }
                        }

                        if (showLibrariesSection) {
                            item(key = "libraries_section", contentType = "libraries_section") {
                                HomeTvRowBox(
                                    rowKey = "libraries_section",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    LibrariesSection(
                                        libraries = uiState.libraries,
                                        onLibraryClick = onLibraryClick,
                                        widthSizeClass = widthSizeClass,
                                    )
                                }
                            }
                        }

                        if (showContinueWatching) {
                            item(key = "continue_watching", contentType = "landscape_media_row") {
                                HomeTvRowBox(
                                    rowKey = "continue_watching",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (continueWatchingItems.isNotEmpty()) {
                                        OptimizedContinueWatchingSection(
                                            items = continueWatchingItems,
                                            onItemClick = { item ->
                                                if (item is AfinityEpisode) {
                                                    viewModel.selectEpisode(item)
                                                } else {
                                                    onItemClick(item)
                                                }
                                            },
                                            widthSizeClass = widthSizeClass,
                                            scrollState = continueWatchingScrollState,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_continue_watching),
                                            cardWidth = widthSizeClass.landscapeWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_LANDSCAPE,
                                        )
                                    }
                                }
                            }
                        }

                        if (showContinueReadingSlot) {
                            item(key = "continue_reading", contentType = "portrait_media_row") {
                                HomeTvRowBox(
                                    rowKey = "continue_reading",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (uiState.continueReading.isNotEmpty()) {
                                        ContinueReadingSection(
                                            books = uiState.continueReading,
                                            onBookClick = onItemClick,
                                            widthSizeClass = widthSizeClass,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_continue_reading),
                                            cardWidth = widthSizeClass.portraitWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_PORTRAIT,
                                            metadataHeight = CardDimensions.subtitleLine,
                                        )
                                    }
                                }
                            }
                        }

                        if (showContinueListeningSlot) {
                            item(key = "continue_listening", contentType = "square_media_row") {
                                HomeTvRowBox(
                                    rowKey = "continue_listening",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (continueListeningEntries.isNotEmpty()) {
                                        ContinueListeningRowSection(
                                            title =
                                                stringResource(R.string.home_continue_listening),
                                            entries = continueListeningEntries,
                                            onAudiobookClick = { book ->
                                                val index = continueListeningEntries.indexOfFirst {
                                                    it.id == book.id
                                                }
                                                viewModel.startContinueListening(
                                                    continueListeningEntries,
                                                    index,
                                                )
                                                onPlayAudiobook(book)
                                            },
                                            onPodcastClick = { episode ->
                                                val index = continueListeningEntries.indexOfFirst {
                                                    it.id == episode.id
                                                }
                                                viewModel.startContinueListening(
                                                    continueListeningEntries,
                                                    index,
                                                )
                                                playerViewModel.playOrResumeTrack(
                                                    track = episode,
                                                    startPositionMs = episode.resumePositionMs(),
                                                    onBeforeNewQueue = {
                                                        startMusicService(context)
                                                    },
                                                )
                                                onOpenMusicPlayer()
                                            },
                                            widthSizeClass = widthSizeClass,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title =
                                                stringResource(R.string.home_continue_listening),
                                            cardWidth = widthSizeClass.portraitWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_SQUARE,
                                            metadataHeight = CardDimensions.subtitleLine,
                                        )
                                    }
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.offlineNextUp.isNotEmpty()) {
                            item(key = "offline_next_up", contentType = "landscape_media_row") {
                                HomeTvRowBox(
                                    rowKey = "offline_next_up",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    NextUpSection(
                                        episodes = uiState.offlineNextUp,
                                        onEpisodeClick = { episode ->
                                            viewModel.selectEpisode(episode)
                                        },
                                        widthSizeClass = widthSizeClass,
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.offlineContinueReading.isNotEmpty()) {
                            item(
                                key = "offline_continue_reading",
                                contentType = "portrait_media_row",
                            ) {
                                HomeTvRowBox(
                                    rowKey = "offline_continue_reading",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    ContinueReadingSection(
                                        books = uiState.offlineContinueReading,
                                        onBookClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.offlineContinueListening.isNotEmpty()) {
                            item(
                                key = "offline_continue_listening",
                                contentType = "square_media_row",
                            ) {
                                HomeTvRowBox(
                                    rowKey = "offline_continue_listening",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    AudiobookRowSection(
                                        title = stringResource(R.string.home_continue_listening),
                                        books = uiState.offlineContinueListening,
                                        onBookClick = { book ->
                                            val index =
                                                uiState.offlineContinueListening.indexOfFirst {
                                                    it.id == book.id
                                                }
                                            viewModel.startContinueListeningAudiobooks(
                                                uiState.offlineContinueListening,
                                                index,
                                            )
                                            onPlayAudiobook(book)
                                        },
                                        widthSizeClass = widthSizeClass,
                                        showProgress = true,
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedMovies.isNotEmpty()) {
                            item(key = "downloaded_movies", contentType = "portrait_media_row") {
                                HomeTvRowBox(
                                    rowKey = "downloaded_movies",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    OptimizedLatestTvSeriesSection(
                                        title = stringResource(R.string.home_downloaded_movies),
                                        items = uiState.downloadedMovies,
                                        onItemClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                        unavailableItemIds = uiState.unavailableDownloadIds,
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.MOVIES)
                                        },
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedShows.isNotEmpty()) {
                            item(key = "downloaded_shows", contentType = "portrait_media_row") {
                                HomeTvRowBox(
                                    rowKey = "downloaded_shows",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    OptimizedLatestTvSeriesSection(
                                        title = stringResource(R.string.home_downloaded_shows),
                                        items = uiState.downloadedShows,
                                        onItemClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                        unavailableItemIds = uiState.unavailableDownloadIds,
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.SHOWS)
                                        },
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedVideos.isNotEmpty()) {
                            item(key = "downloaded_videos", contentType = "landscape_media_row") {
                                HomeTvRowBox(
                                    rowKey = "downloaded_videos",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    OptimizedLatestTvSeriesSection(
                                        title = stringResource(R.string.home_downloaded_videos),
                                        items = uiState.downloadedVideos,
                                        onItemClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                        unavailableItemIds = uiState.unavailableDownloadIds,
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.VIDEOS)
                                        },
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedBooks.isNotEmpty()) {
                            item(key = "downloaded_books", contentType = "portrait_media_row") {
                                HomeTvRowBox(
                                    rowKey = "downloaded_books",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    OptimizedLatestTvSeriesSection(
                                        title = stringResource(R.string.home_downloaded_books),
                                        items = uiState.downloadedBooks,
                                        onItemClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.BOOKS)
                                        },
                                    )
                                }
                            }
                        }

                        if (
                            uiState.isOffline && uiState.downloadedJellyfinAudiobooks.isNotEmpty()
                        ) {
                            item(
                                key = "downloaded_jellyfin_audiobooks",
                                contentType = "square_media_row",
                            ) {
                                HomeTvRowBox(
                                    rowKey = "downloaded_jellyfin_audiobooks",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    AudiobookRowSection(
                                        title =
                                            stringResource(
                                                if (uiState.downloadedAudiobooks.isNotEmpty())
                                                    R.string.home_downloaded_jellyfin_audiobooks
                                                else R.string.home_downloaded_audiobooks,
                                            ),
                                        books = uiState.downloadedJellyfinAudiobooks,
                                        onBookClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                        showProgress = true,
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(
                                                DownloadedCategory.JELLYFIN_AUDIOBOOKS,
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedAudiobooks.isNotEmpty()) {
                            item(key = "downloaded_audiobooks", contentType = "square_media_row") {
                                HomeTvRowBox(
                                    rowKey = "downloaded_audiobooks",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    DownloadedAudiobooksSection(
                                        title = stringResource(R.string.home_downloaded_audiobooks),
                                        items = uiState.downloadedAudiobooks,
                                        onItemClick = { onAbsItemClick(it.libraryItemId) },
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.AUDIOBOOKS)
                                        },
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedPodcastEpisodes.isNotEmpty()) {
                            item(key = "downloaded_podcasts", contentType = "square_media_row") {
                                HomeTvRowBox(
                                    rowKey = "downloaded_podcasts",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    DownloadedAudiobooksSection(
                                        title = stringResource(R.string.home_downloaded_episodes),
                                        items = uiState.downloadedPodcastEpisodes,
                                        onItemClick = { onAbsItemClick(it.libraryItemId) },
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.PODCASTS)
                                        },
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedMusicAlbums.isNotEmpty()) {
                            item(
                                key = "downloaded_music_albums",
                                contentType = "square_media_row",
                            ) {
                                HomeTvRowBox(
                                    rowKey = "downloaded_music_albums",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    DownloadedMusicAlbumsSection(
                                        title = stringResource(R.string.home_downloaded_albums),
                                        albums = uiState.downloadedMusicAlbums,
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.ALBUMS)
                                        },
                                        onAlbumClick = { album ->
                                            onMusicAlbumClick(album.id.toString())
                                        },
                                    )
                                }
                            }
                        }

                        if (uiState.isOffline && uiState.downloadedMusicTracks.isNotEmpty()) {
                            item(
                                key = "downloaded_music_tracks",
                                contentType = "square_media_row",
                            ) {
                                HomeTvRowBox(
                                    rowKey = "downloaded_music_tracks",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    DownloadedMusicTracksSection(
                                        title = stringResource(R.string.home_downloaded_tracks),
                                        tracks = uiState.downloadedMusicTracks,
                                        onViewAllClick = {
                                            onDownloadedCategoryClick(DownloadedCategory.TRACKS)
                                        },
                                        onTrackClick = { track ->
                                            val tracks = uiState.downloadedMusicTracks
                                            val index = tracks.indexOf(track).coerceAtLeast(0)
                                            startMusicService(context)
                                            playerViewModel.playQueue(tracks, index)
                                            onOpenMusicPlayer()
                                        },
                                    )
                                }
                            }
                        }

                        if (showNextUpSlot) {
                            item(key = "next_up", contentType = "landscape_media_row") {
                                HomeTvRowBox(
                                    rowKey = "next_up",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (uiState.nextUp.isNotEmpty()) {
                                        NextUpSection(
                                            episodes = uiState.nextUp,
                                            onEpisodeClick = { episode ->
                                                viewModel.selectEpisode(episode)
                                            },
                                            widthSizeClass = widthSizeClass,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_next_up),
                                            cardWidth = widthSizeClass.landscapeWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_LANDSCAPE,
                                        )
                                    }
                                }
                            }
                        }

                        if (!uiState.isOffline && uiState.combineLibrarySections) {
                            if (
                                HomeRow.LATEST_MOVIES !in uiState.hiddenRows &&
                                    uiState.latestMovies.isNotEmpty()
                            ) {
                                item(
                                    key = "latest_movies_combined",
                                    contentType = "portrait_media_row",
                                ) {
                                    HomeTvRowBox(
                                        rowKey = "latest_movies_combined",
                                        tvFocus = tvFocus,
                                        modifier = baseModifier.padding(top = 24.dp),
                                    ) {
                                        OptimizedLatestMoviesSection(
                                            items = uiState.latestMovies,
                                            onItemClick = onItemClick,
                                            widthSizeClass = widthSizeClass,
                                            unavailableItemIds = uiState.unavailableDownloadIds,
                                        )
                                    }
                                }
                            }

                            if (
                                HomeRow.LATEST_TV !in uiState.hiddenRows &&
                                    uiState.latestTvSeries.isNotEmpty()
                            ) {
                                item(
                                    key = "latest_tv_combined",
                                    contentType = "portrait_media_row",
                                ) {
                                    HomeTvRowBox(
                                        rowKey = "latest_tv_combined",
                                        tvFocus = tvFocus,
                                        modifier = baseModifier.padding(top = 24.dp),
                                    ) {
                                        OptimizedLatestTvSeriesSection(
                                            items = uiState.latestTvSeries,
                                            onItemClick = onItemClick,
                                            widthSizeClass = widthSizeClass,
                                        )
                                    }
                                }
                            }
                        }

                        if (!uiState.isOffline && !uiState.combineLibrarySections) {
                            items(
                                items = latestLibraryRows,
                                key = { row ->
                                    when (row) {
                                        is LatestLibraryRow.Movies -> "movie_lib_${row.library.id}"
                                        is LatestLibraryRow.Shows -> "tv_lib_${row.library.id}"
                                        is LatestLibraryRow.Mixed -> "mixed_lib_${row.library.id}"
                                    }
                                },
                                contentType = { row -> row::class },
                            ) { row ->
                                val rowKey =
                                    when (row) {
                                        is LatestLibraryRow.Movies -> "movie_lib_${row.library.id}"
                                        is LatestLibraryRow.Shows -> "tv_lib_${row.library.id}"
                                        is LatestLibraryRow.Mixed -> "mixed_lib_${row.library.id}"
                                    }
                                HomeTvRowBox(
                                    rowKey = rowKey,
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    when (row) {
                                        is LatestLibraryRow.Movies ->
                                            OptimizedLatestMoviesSection(
                                                title = row.library.name,
                                                items = row.items,
                                                onItemClick = onItemClick,
                                                widthSizeClass = widthSizeClass,
                                                unavailableItemIds = uiState.unavailableDownloadIds,
                                            )

                                        is LatestLibraryRow.Shows ->
                                            OptimizedLatestTvSeriesSection(
                                                title = row.library.name,
                                                items = row.items,
                                                onItemClick = onItemClick,
                                                widthSizeClass = widthSizeClass,
                                            )

                                        is LatestLibraryRow.Mixed ->
                                            OptimizedLatestMoviesSection(
                                                title = row.library.name,
                                                items = row.items,
                                                onItemClick = onItemClick,
                                                widthSizeClass = widthSizeClass,
                                                unavailableItemIds = uiState.unavailableDownloadIds,
                                            )
                                    }
                                }
                            }
                        }

                        if (!uiState.isOffline && HomeRow.LATEST_BOOKS !in uiState.hiddenRows) {
                            items(
                                items = uiState.latestBookSections,
                                key = { (library, _) -> "book_lib_${library.id}" },
                                contentType = { "book_library_row" },
                            ) { (library, books) ->
                                HomeTvRowBox(
                                    rowKey = "book_lib_${library.id}",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    OptimizedLatestTvSeriesSection(
                                        title = library.name,
                                        items = books,
                                        onItemClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                        subtitleFor = AfinityBook::authorLine,
                                    )
                                }
                            }
                        }

                        if (
                            !uiState.isOffline && HomeRow.LATEST_AUDIOBOOKS !in uiState.hiddenRows
                        ) {
                            items(
                                items = uiState.latestAudiobookSections,
                                key = { (library, _) -> "audiobook_lib_${library.id}" },
                                contentType = { "audiobook_library_row" },
                            ) { (library, books) ->
                                val alsoHasBooks = library.id in uiState.bookLibraryIds
                                HomeTvRowBox(
                                    rowKey = "audiobook_lib_${library.id}",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    AudiobookRowSection(
                                        title =
                                            if (alsoHasBooks)
                                                stringResource(
                                                    R.string.home_latest_audiobooks_in_fmt,
                                                    library.name,
                                                )
                                            else library.name,
                                        books = books,
                                        onBookClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                        showProgress = false,
                                    )
                                }
                            }
                        }

                        if (!uiState.isOffline && HomeRow.LATEST_PODCASTS !in uiState.hiddenRows) {
                            items(
                                items = uiState.latestPodcastSections,
                                key = { (library, _) -> "podcast_lib_${library.id}" },
                                contentType = { "podcast_library_row" },
                            ) { (library, episodes) ->
                                val unplayed = remember(episodes) { episodes.filter { !it.played } }
                                if (unplayed.isNotEmpty()) {
                                    HomeTvRowBox(
                                        rowKey = "podcast_lib_${library.id}",
                                        tvFocus = tvFocus,
                                        modifier = baseModifier.padding(top = 24.dp),
                                    ) {
                                        LatestPodcastRowSection(
                                            title = library.name,
                                            episodes = unplayed,
                                            onEpisodeClick = { episode ->
                                                onPodcastEpisodeClick(episode.id.toString())
                                            },
                                            widthSizeClass = widthSizeClass,
                                        )
                                    }
                                }
                            }
                        }

                        if (
                            !uiState.isOffline && HomeRow.LATEST_HOME_VIDEOS !in uiState.hiddenRows
                        ) {
                            items(
                                items = uiState.latestHomeVideoSections,
                                key = { (library, _) -> "home_video_lib_${library.id}" },
                                contentType = { "home_video_library_row" },
                            ) { (library, entries) ->
                                HomeTvRowBox(
                                    rowKey = "home_video_lib_${library.id}",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    LatestGalleryRowSection(
                                        title = library.name,
                                        items = entries,
                                        onItemClick = onItemClick,
                                        widthSizeClass = widthSizeClass,
                                    )
                                }
                            }
                        }

                        if (
                            !uiState.isOffline && HomeRow.LATEST_MUSIC_VIDEOS !in uiState.hiddenRows
                        ) {
                            items(
                                items = uiState.latestMusicVideoSections,
                                key = { (library, _) -> "music_video_lib_${library.id}" },
                                contentType = { "music_video_library_row" },
                            ) { (library, videos) ->
                                HomeTvRowBox(
                                    rowKey = "music_video_lib_${library.id}",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    LatestMusicVideoRowSection(
                                        title = library.name,
                                        videos = videos,
                                        onVideoClick = onItemClick,
                                    )
                                }
                            }
                        }

                        if (showUpcomingSlot) {
                            item(key = "upcoming_episodes", contentType = "landscape_media_row") {
                                HomeTvRowBox(
                                    rowKey = "upcoming_episodes",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (uiState.upcomingEpisodes.isNotEmpty()) {
                                        UpcomingEpisodesSection(
                                            items = uiState.upcomingEpisodes,
                                            onItemClick = { episode ->
                                                viewModel.selectEpisode(episode)
                                            },
                                            widthSizeClass = widthSizeClass,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_upcoming_episodes),
                                            cardWidth = widthSizeClass.landscapeWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_LANDSCAPE,
                                        )
                                    }
                                }
                            }
                        }

                        if (showHighestRatedSlot) {
                            item(key = "highest_rated", contentType = "portrait_media_row") {
                                HomeTvRowBox(
                                    rowKey = "highest_rated",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (uiState.highestRated.isNotEmpty()) {
                                        HighestRatedSection(
                                            items = uiState.highestRated,
                                            onItemClick = onItemClick,
                                            widthSizeClass = widthSizeClass,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_critics_choice),
                                            cardWidth = widthSizeClass.portraitWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_PORTRAIT,
                                        )
                                    }
                                }
                            }
                        }

                        if (showFranchisesSlot) {
                            item(key = "franchises", contentType = "franchises_row") {
                                HomeTvRowBox(
                                    rowKey = "franchises",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (uiState.franchises.isNotEmpty()) {
                                        FranchisesSection(
                                            franchises = uiState.franchises,
                                            onFranchiseClick = { franchise ->
                                                onFranchiseClick(franchise.id)
                                            },
                                            widthSizeClass = widthSizeClass,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_franchises),
                                            cardWidth = widthSizeClass.landscapeWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_LANDSCAPE,
                                            showText = false,
                                        )
                                    }
                                }
                            }
                        }

                        if (showWatchAgainSlot) {
                            item(key = "watch_again", contentType = "portrait_media_row") {
                                HomeTvRowBox(
                                    rowKey = "watch_again",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (uiState.watchAgain.isNotEmpty()) {
                                        ItemsRowSection(
                                            title = stringResource(R.string.home_watch_again),
                                            items = uiState.watchAgain,
                                            sectionKey = "watch_again",
                                            onItemClick = onItemClick,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_watch_again),
                                            cardWidth = widthSizeClass.portraitWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_PORTRAIT,
                                        )
                                    }
                                }
                            }
                        }

                        if (showPopularStudiosSlot) {
                            item(key = "popular_studios", contentType = "studios_row") {
                                HomeTvRowBox(
                                    rowKey = "popular_studios",
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    if (uiState.popularStudios.isNotEmpty()) {
                                        PopularStudiosSection(
                                            studios = uiState.popularStudios,
                                            onStudioClick = { studio ->
                                                onStudioClick(studio.name)
                                            },
                                            widthSizeClass = widthSizeClass,
                                        )
                                    } else {
                                        RowSkeleton(
                                            title = stringResource(R.string.home_popular_studios),
                                            cardWidth = widthSizeClass.landscapeWidth,
                                            aspectRatio = CardDimensions.ASPECT_RATIO_LANDSCAPE,
                                            showText = false,
                                        )
                                    }
                                }
                            }
                        }

                        if (!uiState.isOffline && uiState.pinnedSections.isNotEmpty()) {
                            items(
                                items = uiState.pinnedSections,
                                key = { section -> section.key },
                                contentType = { section ->
                                    when (section) {
                                        is HomeSection.Items -> section::class to section.cardStyle
                                        is HomeSection.Pending ->
                                            section::class to section.cardStyle
                                        else -> section::class
                                    }
                                },
                            ) { section ->
                                HomeTvRowBox(
                                    rowKey = section.key,
                                    tvFocus = tvFocus,
                                    modifier = baseModifier.padding(top = 24.dp),
                                ) {
                                    when (section) {
                                        is HomeSection.Pending -> {
                                            PendingSection(
                                                title = section.title,
                                                cardStyle = section.cardStyle,
                                                onVisible = {
                                                    viewModel.onSectionVisible(section.key)
                                                },
                                                onHidden = {
                                                    viewModel.onSectionHidden(section.key)
                                                },
                                            )
                                        }

                                        is HomeSection.Items -> {
                                            if (
                                                section.cardStyle ==
                                                    CustomSectionCardStyle.SPOTLIGHT
                                            ) {
                                                SpotlightCarousel(
                                                    title = section.title,
                                                    items = section.items,
                                                    onItemClick = onItemClick,
                                                    onPlayClick = onPlayClick,
                                                )
                                            } else {
                                                ItemsRowSection(
                                                    title = section.title,
                                                    items = section.items,
                                                    sectionKey = section.key,
                                                    onItemClick = { item ->
                                                        if (item is AfinityEpisode) {
                                                            viewModel.selectEpisode(item)
                                                        } else {
                                                            onItemClick(item)
                                                        }
                                                    },
                                                    cardStyle = section.cardStyle,
                                                    onViewAllClick =
                                                        section.customSectionId?.let { id ->
                                                            { onCustomSectionClick(id) }
                                                        },
                                                )
                                            }
                                        }

                                        else -> Unit
                                    }
                                }
                            }
                        }

                        if (!uiState.isOffline && uiState.combinedSections.isNotEmpty()) {
                            items(
                                items = uiState.combinedSections,
                                key = { section -> section.key },
                                contentType = { section ->
                                    when (section) {
                                        is HomeSection.Items -> section::class to section.cardStyle
                                        is HomeSection.Pending ->
                                            section::class to section.cardStyle
                                        else -> section::class
                                    }
                                },
                            ) { section ->
                                val hideSection =
                                    section is HomeSection.Genre &&
                                        when (section.genreItem.type) {
                                            GenreType.MOVIE ->
                                                uiState.genreMovies[section.genreItem.name]
                                                    ?.isEmpty() == true
                                            GenreType.SHOW ->
                                                uiState.genreShows[section.genreItem.name]
                                                    ?.isEmpty() == true
                                        }
                                HomeTvRowBox(
                                    rowKey = section.key,
                                    tvFocus = tvFocus,
                                    modifier =
                                        if (hideSection) Modifier
                                        else baseModifier.padding(top = 24.dp),
                                ) {
                                    when (section) {
                                        is HomeSection.Pending -> {
                                            PendingSection(
                                                title = section.title,
                                                cardStyle = section.cardStyle,
                                                onVisible = {
                                                    viewModel.onSectionVisible(section.key)
                                                },
                                                onHidden = {
                                                    viewModel.onSectionHidden(section.key)
                                                },
                                            )
                                        }

                                        is HomeSection.Person -> {
                                            PersonSection(
                                                section = section.section,
                                                onItemClick = onItemClick,
                                                widthSizeClass = widthSizeClass,
                                            )
                                        }

                                        is HomeSection.Movie -> {
                                            MovieRecommendationSection(
                                                section = section.section,
                                                onItemClick = onItemClick,
                                                widthSizeClass = widthSizeClass,
                                            )
                                        }

                                        is HomeSection.PersonFromMovie -> {
                                            PersonFromMovieSection(
                                                section = section.section,
                                                onItemClick = onItemClick,
                                                widthSizeClass = widthSizeClass,
                                            )
                                        }

                                        is HomeSection.Spotlight -> {
                                            SpotlightCarousel(
                                                title = section.title,
                                                items = section.items,
                                                onItemClick = onItemClick,
                                                onPlayClick = onPlayClick,
                                            )
                                        }

                                        is HomeSection.Items -> {
                                            ItemsRowSection(
                                                title = section.title,
                                                items = section.items,
                                                sectionKey = section.key,
                                                onItemClick = onItemClick,
                                                cardStyle = section.cardStyle,
                                            )
                                        }

                                        is HomeSection.Ranked -> {
                                            HighestRatedSection(
                                                title = section.title,
                                                items = section.items,
                                                onItemClick = onItemClick,
                                                widthSizeClass = widthSizeClass,
                                            )
                                        }

                                        is HomeSection.Genre -> {
                                            when (section.genreItem.type) {
                                                GenreType.MOVIE -> {
                                                    GenreSection(
                                                        genre = section.genreItem.name,
                                                        movies =
                                                            uiState.genreMovies[
                                                                    section.genreItem.name]
                                                                ?: emptyList(),
                                                        loaded =
                                                            uiState.genreMovies.containsKey(
                                                                section.genreItem.name,
                                                            ),
                                                        onVisible = {
                                                            viewModel.onSectionVisible(section.key)
                                                        },
                                                        onHidden = {
                                                            viewModel.onSectionHidden(section.key)
                                                        },
                                                        onItemClick = onItemClick,
                                                        widthSizeClass = widthSizeClass,
                                                    )
                                                }

                                                GenreType.SHOW -> {
                                                    ShowGenreSection(
                                                        genre = section.genreItem.name,
                                                        shows =
                                                            uiState.genreShows[
                                                                    section.genreItem.name]
                                                                ?: emptyList(),
                                                        loaded =
                                                            uiState.genreShows.containsKey(
                                                                section.genreItem.name,
                                                            ),
                                                        onVisible = {
                                                            viewModel.onSectionVisible(section.key)
                                                        },
                                                        onHidden = {
                                                            viewModel.onSectionHidden(section.key)
                                                        },
                                                        onItemClick = onItemClick,
                                                        widthSizeClass = widthSizeClass,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showScrollToTop,
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut(),
                        modifier =
                            Modifier.align(Alignment.BottomEnd)
                                .windowInsetsPadding(
                                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                                )
                                .padding(
                                    end = 16.dp,
                                    bottom = max(bottomPadding, playerOffset) + 16.dp,
                                ),
                    ) {
                        FloatingActionButton(
                            onClick = {
                                scrollToTopScope.launch {
                                    if (lazyListState.firstVisibleItemIndex > 3) {
                                        lazyListState.scrollToItem(3)
                                    }
                                    lazyListState.animateScrollToItem(0)
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_keyboard_arrow_up),
                                contentDescription = stringResource(R.string.cd_scroll_to_top),
                            )
                        }
                    }
                }
            }

        val selectedEpisode by viewModel.selectedEpisode.collectAsStateWithLifecycle()
        val selectedEpisodeWatchlistStatus by
            viewModel.selectedEpisodeWatchlistStatus.collectAsStateWithLifecycle()
        val selectedEpisodeDownloadInfo by
            viewModel.selectedEpisodeDownloadInfo.collectAsStateWithLifecycle()
        val isDownloadAllowedByServer by
            viewModel.isDownloadAllowedByServer.collectAsStateWithLifecycle()
        val canDownloadOnNetwork by viewModel.canDownloadOnNetwork.collectAsStateWithLifecycle()

        EpisodeOverlayHandler(
            selectedEpisode = selectedEpisode,
            watchlistStatus = selectedEpisodeWatchlistStatus,
            downloadInfo = selectedEpisodeDownloadInfo,
            isDownloadAllowedByServer = isDownloadAllowedByServer,
            canDownloadOnNetwork = canDownloadOnNetwork,
            onClearSelection = { viewModel.clearSelectedEpisode() },
            onToggleFavorite = { episode -> viewModel.toggleEpisodeFavorite(episode) },
            onToggleWatchlist = { episode -> viewModel.toggleEpisodeWatchlist(episode) },
            onToggleWatched = { episode -> viewModel.toggleEpisodeWatched(episode) },
            onNavigateToSeries = onSeriesClick,
            onNavigateToPerson = onPersonClick,
            isOffline = uiState.isOffline,
        )
    }
}

private val LATEST_ROWS = setOf(HomeRow.LATEST_MOVIES, HomeRow.LATEST_TV)

private sealed interface LatestLibraryRow {
    val library: AfinityCollection

    data class Movies(override val library: AfinityCollection, val items: List<AfinityMovie>) :
        LatestLibraryRow

    data class Shows(override val library: AfinityCollection, val items: List<AfinityShow>) :
        LatestLibraryRow

    data class Mixed(override val library: AfinityCollection, val items: List<AfinityItem>) :
        LatestLibraryRow
}

private fun buildLatestLibraryRows(
    libraries: List<AfinityCollection>,
    movieSections: List<Pair<AfinityCollection, List<AfinityMovie>>>,
    tvSections: List<Pair<AfinityCollection, List<AfinityShow>>>,
    mixedSections: List<Pair<AfinityCollection, List<AfinityItem>>>,
): List<LatestLibraryRow> {
    val serverOrder = libraries.withIndex().associate { (index, library) -> library.id to index }
    val rows: List<LatestLibraryRow> =
        movieSections.map { (library, items) -> LatestLibraryRow.Movies(library, items) } +
            tvSections.map { (library, items) -> LatestLibraryRow.Shows(library, items) } +
            mixedSections.map { (library, items) -> LatestLibraryRow.Mixed(library, items) }
    return rows.sortedBy { serverOrder[it.library.id] ?: Int.MAX_VALUE }
}

private fun HomeUiState.showsFixedRow(row: HomeRow, hasItems: Boolean, loaded: Boolean): Boolean =
    row !in hiddenRows && (hasItems || (!loaded && row in filledRows))
