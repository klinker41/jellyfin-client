package com.makd.afinity.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.makd.afinity.navigation.FavoritesKey
import com.makd.afinity.navigation.HomeKey
import com.makd.afinity.navigation.LibraryContentKey
import com.makd.afinity.ui.components.AfinityScreen
import com.makd.afinity.ui.components.AfinityScreenMode
import com.makd.afinity.ui.components.AfinityTopBar
import com.makd.afinity.ui.components.LocalTvTopTabs
import com.makd.afinity.ui.components.MediaItemGridCard
import com.makd.afinity.ui.components.TvTopTab
import com.makd.afinity.ui.components.TvTopTabs
import com.makd.afinity.ui.components.TvTopTabsRow
import com.makd.afinity.ui.home.components.NextUpSection
import com.makd.afinity.ui.home.components.OptimizedContinueWatchingSection
import com.makd.afinity.ui.home.components.OptimizedLatestMoviesSection
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.ScreenshotPreviewFixtures
import com.makd.afinity.ui.preview.ScreenshotPreviewHost
import com.makd.afinity.ui.preview.ScreenshotTvPreview
import com.makd.afinity.ui.preview.previewWidthSizeClass
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.tv.home.TvHeroCarousel

@PreviewTest
@ScreenshotTvPreview
@Composable
fun HomeTvFullScreenScreenshotTest() {
    ScreenshotPreviewHost(modifier = Modifier.fillMaxSize(), isTelevision = true) {
        val widthClass = previewWidthSizeClass()
        val heroMovie =
            PreviewData.movie(progress = 0f).copy(
                runtimeTicks = 0L,
                overview =
                    "A noble family becomes embroiled in a war for control over the galaxy's most valuable asset.",
            )
        val heroShow =
            PreviewData.show().copy(
                overview =
                    "Mark leads a team of office workers whose memories have been surgically divided between work and personal lives.",
            )
        val pendingFocus = remember { mutableStateOf(false) }
        val tvTabs = remember {
            val home = TvTopTab(HomeKey, "Home")
            TvTopTabs(
                tabs =
                    listOf(
                        home,
                        TvTopTab(
                            LibraryContentKey(
                                libraryId = "movies",
                                libraryName = "Movies",
                            ),
                            "Movies",
                        ),
                        TvTopTab(
                            LibraryContentKey(
                                libraryId = "shows",
                                libraryName = "Shows",
                            ),
                            "Shows",
                        ),
                        TvTopTab(FavoritesKey, "Favorites"),
                    ),
                selected = home,
                pendingFocus = pendingFocus,
                onNavigate = { true },
            )
        }
        val playFocusRequester = remember { FocusRequester() }

        CompositionLocalProvider(LocalTvTopTabs provides tvTabs) {
            AfinityScreen(
                mode = AfinityScreenMode.Immersive,
                topBar = { backgroundOpacity ->
                    AfinityTopBar(
                        title = { TvTopTabsRow(tvTabs) },
                        backgroundOpacity = backgroundOpacity,
                    )
                },
                modifier = Modifier.fillMaxSize(),
            ) { _ ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item(key = "hero") {
                        TvHeroCarousel(
                            items = listOf(heroMovie, heroShow),
                            onPlayClick = {},
                            onPlayTrailerClick = {},
                            onMoreInformationClick = {},
                            isScrolling = { false },
                            isCalm = { false },
                            playFocusRequester = playFocusRequester,
                            slideSeconds = 0,
                        )
                    }

                    item(key = "continue_watching") {
                        OptimizedContinueWatchingSection(
                            items = ScreenshotPreviewFixtures.episodes.take(2) + heroMovie,
                            onItemClick = {},
                            widthSizeClass = widthClass,
                        )
                    }

                    item(key = "next_up") {
                        NextUpSection(
                            episodes = ScreenshotPreviewFixtures.episodes,
                            onEpisodeClick = {},
                            widthSizeClass = widthClass,
                        )
                    }

                    item(key = "scifi_row") {
                        OptimizedLatestMoviesSection(
                            title = "Sci-Fi Essentials",
                            items = PreviewData.posterRow,
                            onItemClick = {},
                            widthSizeClass = widthClass,
                        )
                    }
                }
            }
        }
    }
}

@PreviewTest
@ScreenshotTvPreview
@Composable
fun HomeTvRowsScreenshotTest() {
    ScreenshotPreviewHost(modifier = Modifier.fillMaxSize(), isTelevision = true) {
        val widthClass = previewWidthSizeClass()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "scifi_row") {
                OptimizedLatestMoviesSection(
                    title = "Sci-Fi Essentials",
                    items = PreviewData.posterRow,
                    onItemClick = {},
                    widthSizeClass = widthClass,
                )
            }

            item(key = "next_up") {
                NextUpSection(
                    episodes = ScreenshotPreviewFixtures.episodes,
                    onEpisodeClick = {},
                    widthSizeClass = widthClass,
                )
            }
        }
    }
}

@PreviewTest
@ScreenshotTvPreview
@Composable
fun HomeTvGridScreenshotTest() {
    ScreenshotPreviewHost(modifier = Modifier.fillMaxSize(), isTelevision = true) {
        LazyVerticalGrid(
            columns = CardDimensions.gridCells(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = CardDimensions.RowGutter, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(CardDimensions.RowGap),
            verticalArrangement = Arrangement.spacedBy(CardDimensions.GridRowGap),
        ) {
            items(PreviewData.posterRow + PreviewData.posterRow) { item ->
                MediaItemGridCard(item = item, onClick = {})
            }
        }
    }
}
