package com.makd.afinity.ui.home

import com.makd.afinity.data.repository.PlaybackRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTvFocusTest {

    private fun resolve(
        isOffline: Boolean = false,
        loadedPlaybackRows: Set<PlaybackRow> = PlaybackRow.entries.toSet(),
        showTvLauncherApps: Boolean = false,
        showContinueWatchingSlot: Boolean = false,
        hasContinueWatchingItems: Boolean = false,
        showContinueReadingSlot: Boolean = false,
        hasContinueReadingItems: Boolean = false,
        showContinueListeningSlot: Boolean = false,
        hasContinueListeningItems: Boolean = false,
        offlineNextUpNonEmpty: Boolean = false,
        offlineContinueReadingNonEmpty: Boolean = false,
        offlineContinueListeningNonEmpty: Boolean = false,
        downloadedRowKeys: List<String> = emptyList(),
        showNextUpSlot: Boolean = false,
        hasNextUpItems: Boolean = false,
        latestMoviesNonEmpty: Boolean = false,
        latestTvNonEmpty: Boolean = false,
        latestLibraryRowKeys: List<String> = emptyList(),
        fallbackOnlineRows: List<Pair<String, Boolean>> = emptyList(),
        showYearBanner: Boolean = false,
    ): HomeTvFocusTarget? =
        resolveInitialTvFocusTarget(
            isOffline = isOffline,
            loadedPlaybackRows = loadedPlaybackRows,
            showTvLauncherApps = showTvLauncherApps,
            showContinueWatchingSlot = showContinueWatchingSlot,
            hasContinueWatchingItems = hasContinueWatchingItems,
            showContinueReadingSlot = showContinueReadingSlot,
            hasContinueReadingItems = hasContinueReadingItems,
            showContinueListeningSlot = showContinueListeningSlot,
            hasContinueListeningItems = hasContinueListeningItems,
            offlineNextUpNonEmpty = offlineNextUpNonEmpty,
            offlineContinueReadingNonEmpty = offlineContinueReadingNonEmpty,
            offlineContinueListeningNonEmpty = offlineContinueListeningNonEmpty,
            downloadedRowKeys = downloadedRowKeys,
            showNextUpSlot = showNextUpSlot,
            hasNextUpItems = hasNextUpItems,
            latestMoviesNonEmpty = latestMoviesNonEmpty,
            latestTvNonEmpty = latestTvNonEmpty,
            latestLibraryRowKeys = latestLibraryRowKeys,
            fallbackOnlineRows = fallbackOnlineRows,
            showYearBanner = showYearBanner,
        )

    @Test
    fun `online prioritizes continue watching when populated`() {
        val target =
            resolve(
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
                showNextUpSlot = true,
                hasNextUpItems = true,
                latestLibraryRowKeys = listOf("movie_lib_1", "tv_lib_2"),
            )

        assertEquals(HomeTvFocusTarget("continue_watching", itemIndex = 1), target)
    }

    @Test
    fun `online waits while continue watching is still loading instead of jumping to latest movies`() {
        val target =
            resolve(
                loadedPlaybackRows = emptySet(),
                latestMoviesNonEmpty = true,
            )

        assertNull(target)
    }

    @Test
    fun `online selects next up when continue watching is loaded and empty`() {
        val target =
            resolve(
                showContinueWatchingSlot = false,
                hasContinueWatchingItems = false,
                showNextUpSlot = true,
                hasNextUpItems = true,
                latestLibraryRowKeys = listOf("movie_lib_1"),
            )

        assertEquals(HomeTvFocusTarget("next_up", itemIndex = 1), target)
    }

    @Test
    fun `online waits while next up is still loading`() {
        val target =
            resolve(
                loadedPlaybackRows = setOf(PlaybackRow.CONTINUE_WATCHING),
                latestMoviesNonEmpty = true,
            )

        assertNull(target)
    }

    @Test
    fun `online falls back to combined latest movies when library rows are empty`() {
        val target =
            resolve(
                latestMoviesNonEmpty = true,
                latestTvNonEmpty = true,
            )

        assertEquals(HomeTvFocusTarget("latest_movies_combined", itemIndex = 1), target)
    }

    @Test
    fun `online falls back to combined latest tv when latest movies and library rows are empty`() {
        val target =
            resolve(
                latestMoviesNonEmpty = false,
                latestTvNonEmpty = true,
            )

        assertEquals(HomeTvFocusTarget("latest_tv_combined", itemIndex = 1), target)
    }

    @Test
    fun `online selects first separate library row when available`() {
        val target =
            resolve(
                latestMoviesNonEmpty = true,
                latestLibraryRowKeys = listOf("movie_lib_movies", "tv_lib_shows"),
            )

        assertEquals(HomeTvFocusTarget("movie_lib_movies", itemIndex = 1), target)
    }

    @Test
    fun `item index accounts for tv launcher apps row above target`() {
        val target =
            resolve(
                showTvLauncherApps = true,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = false,
                showNextUpSlot = true,
                hasNextUpItems = true,
            )

        // Index 0: hero_carousel, 1: tv_launcher_apps,
        // 2: continue_watching (skeleton), 3: next_up
        assertEquals(HomeTvFocusTarget("next_up", itemIndex = 3), target)
    }

    @Test
    fun `item index accounts for year banner above target without prioritizing banner`() {
        val onlineTarget =
            resolve(
                showYearBanner = true,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
            )
        // Index 0: hero_carousel, 1: your_year_banner, 2: continue_watching
        assertEquals(HomeTvFocusTarget("continue_watching", itemIndex = 2), onlineTarget)

        val onlineWithLauncherTarget =
            resolve(
                showTvLauncherApps = true,
                showYearBanner = true,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
            )
        // Index 0: hero_carousel, 1: tv_launcher_apps, 2: your_year_banner, 3: continue_watching
        assertEquals(
            HomeTvFocusTarget("continue_watching", itemIndex = 3),
            onlineWithLauncherTarget,
        )

        val offlineTarget =
            resolve(
                isOffline = true,
                showYearBanner = true,
                downloadedRowKeys = listOf("downloaded_movies"),
            )
        // Index 0: hero_carousel, 1: your_year_banner, 2: downloaded_movies
        assertEquals(HomeTvFocusTarget("downloaded_movies", itemIndex = 2), offlineTarget)
    }

    @Test
    fun `online falls back to fallback rows then tv launcher apps`() {
        val fallbackTarget =
            resolve(
                showTvLauncherApps = true,
                fallbackOnlineRows =
                    listOf(
                        "podcast_lib_empty" to false,
                        "pending_1" to false,
                        "custom_1" to true,
                    ),
            )
        assertEquals(HomeTvFocusTarget("custom_1", itemIndex = 4), fallbackTarget)

        val launcherOnlyTarget = resolve(showTvLauncherApps = true)
        assertEquals(HomeTvFocusTarget("tv_launcher_apps", itemIndex = 1), launcherOnlyTarget)
    }

    @Test
    fun `offline prioritizes continue watching then next up then downloaded rows`() {
        assertEquals(
            HomeTvFocusTarget("continue_watching", itemIndex = 1),
            resolve(
                isOffline = true,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
                offlineNextUpNonEmpty = true,
                downloadedRowKeys = listOf("downloaded_movies"),
            ),
        )

        assertEquals(
            HomeTvFocusTarget("offline_next_up", itemIndex = 1),
            resolve(
                isOffline = true,
                offlineNextUpNonEmpty = true,
                downloadedRowKeys = listOf("downloaded_movies"),
            ),
        )

        assertEquals(
            HomeTvFocusTarget("downloaded_movies", itemIndex = 1),
            resolve(
                isOffline = true,
                downloadedRowKeys = listOf("downloaded_movies", "downloaded_shows"),
            ),
        )
    }

    @Test
    fun `resolveTopmostTvFocusRowKey prioritizes hero then tv launcher then first visible content row`() {
        assertEquals(
            HERO_CAROUSEL_ROW_KEY,
            resolveTopmostTvFocusRowKey(
                showCarousel = true,
                isOffline = false,
                showTvLauncherApps = true,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
                showContinueReadingSlot = false,
                hasContinueReadingItems = false,
                showContinueListeningSlot = false,
                hasContinueListeningItems = false,
                offlineNextUpNonEmpty = false,
                offlineContinueReadingNonEmpty = false,
                offlineContinueListeningNonEmpty = false,
                downloadedRowKeys = emptyList(),
                showNextUpSlot = true,
                hasNextUpItems = true,
                latestMoviesNonEmpty = true,
                latestTvNonEmpty = true,
                latestLibraryRowKeys = emptyList(),
                fallbackOnlineRows = emptyList(),
            ),
        )

        assertEquals(
            "tv_launcher_apps",
            resolveTopmostTvFocusRowKey(
                showCarousel = false,
                isOffline = false,
                showTvLauncherApps = true,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
                showContinueReadingSlot = false,
                hasContinueReadingItems = false,
                showContinueListeningSlot = false,
                hasContinueListeningItems = false,
                offlineNextUpNonEmpty = false,
                offlineContinueReadingNonEmpty = false,
                offlineContinueListeningNonEmpty = false,
                downloadedRowKeys = emptyList(),
                showNextUpSlot = false,
                hasNextUpItems = false,
                latestMoviesNonEmpty = false,
                latestTvNonEmpty = false,
                latestLibraryRowKeys = emptyList(),
                fallbackOnlineRows = emptyList(),
                showYearBanner = true,
            ),
        )

        assertEquals(
            YOUR_YEAR_BANNER_ROW_KEY,
            resolveTopmostTvFocusRowKey(
                showCarousel = false,
                isOffline = false,
                showTvLauncherApps = false,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
                showContinueReadingSlot = false,
                hasContinueReadingItems = false,
                showContinueListeningSlot = false,
                hasContinueListeningItems = false,
                offlineNextUpNonEmpty = false,
                offlineContinueReadingNonEmpty = false,
                offlineContinueListeningNonEmpty = false,
                downloadedRowKeys = emptyList(),
                showNextUpSlot = false,
                hasNextUpItems = false,
                latestMoviesNonEmpty = false,
                latestTvNonEmpty = false,
                latestLibraryRowKeys = emptyList(),
                fallbackOnlineRows = emptyList(),
                showYearBanner = true,
            ),
        )

        assertEquals(
            "continue_watching",
            resolveTopmostTvFocusRowKey(
                showCarousel = false,
                isOffline = false,
                showTvLauncherApps = false,
                showContinueWatchingSlot = true,
                hasContinueWatchingItems = true,
                showContinueReadingSlot = false,
                hasContinueReadingItems = false,
                showContinueListeningSlot = false,
                hasContinueListeningItems = false,
                offlineNextUpNonEmpty = false,
                offlineContinueReadingNonEmpty = false,
                offlineContinueListeningNonEmpty = false,
                downloadedRowKeys = emptyList(),
                showNextUpSlot = true,
                hasNextUpItems = true,
                latestMoviesNonEmpty = true,
                latestTvNonEmpty = true,
                latestLibraryRowKeys = emptyList(),
                fallbackOnlineRows = emptyList(),
            ),
        )

        assertEquals(
            "downloaded_shows",
            resolveTopmostTvFocusRowKey(
                showCarousel = false,
                isOffline = true,
                showTvLauncherApps = false,
                showContinueWatchingSlot = false,
                hasContinueWatchingItems = false,
                showContinueReadingSlot = false,
                hasContinueReadingItems = false,
                showContinueListeningSlot = false,
                hasContinueListeningItems = false,
                offlineNextUpNonEmpty = false,
                offlineContinueReadingNonEmpty = false,
                offlineContinueListeningNonEmpty = false,
                downloadedRowKeys = listOf("downloaded_shows"),
                showNextUpSlot = false,
                hasNextUpItems = false,
                latestMoviesNonEmpty = false,
                latestTvNonEmpty = false,
                latestLibraryRowKeys = emptyList(),
                fallbackOnlineRows = emptyList(),
            ),
        )

        assertEquals(
            "spotlight_1",
            resolveTopmostTvFocusRowKey(
                showCarousel = false,
                isOffline = false,
                showTvLauncherApps = false,
                showContinueWatchingSlot = false,
                hasContinueWatchingItems = false,
                showContinueReadingSlot = false,
                hasContinueReadingItems = false,
                showContinueListeningSlot = false,
                hasContinueListeningItems = false,
                offlineNextUpNonEmpty = false,
                offlineContinueReadingNonEmpty = false,
                offlineContinueListeningNonEmpty = false,
                downloadedRowKeys = emptyList(),
                showNextUpSlot = false,
                hasNextUpItems = false,
                latestMoviesNonEmpty = false,
                latestTvNonEmpty = false,
                latestLibraryRowKeys = emptyList(),
                fallbackOnlineRows = listOf("pending_1" to false, "spotlight_1" to true),
            ),
        )

        assertNull(
            resolveTopmostTvFocusRowKey(
                showCarousel = false,
                isOffline = false,
                showTvLauncherApps = false,
                showContinueWatchingSlot = false,
                hasContinueWatchingItems = false,
                showContinueReadingSlot = false,
                hasContinueReadingItems = false,
                showContinueListeningSlot = false,
                hasContinueListeningItems = false,
                offlineNextUpNonEmpty = false,
                offlineContinueReadingNonEmpty = false,
                offlineContinueListeningNonEmpty = false,
                downloadedRowKeys = emptyList(),
                showNextUpSlot = false,
                hasNextUpItems = false,
                latestMoviesNonEmpty = false,
                latestTvNonEmpty = false,
                latestLibraryRowKeys = emptyList(),
                fallbackOnlineRows = emptyList(),
            ),
        )
    }

    @Test
    fun `shouldAllowHomeTopBarFocus gates top bar focus to topmost row on TV`() {
        assertTrue(
            shouldAllowHomeTopBarFocus(
                isTelevision = false,
                isShowingHomeList = true,
                isTopBarFocused = false,
                focusedRowKey = "latest_movies_combined",
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
                isListLoading = false,
            ),
        )
        assertTrue(
            shouldAllowHomeTopBarFocus(
                isTelevision = true,
                isShowingHomeList = false,
                isTopBarFocused = false,
                focusedRowKey = null,
                topmostRowKey = null,
                isListLoading = true,
            ),
        )
        assertFalse(
            shouldAllowHomeTopBarFocus(
                isTelevision = true,
                isShowingHomeList = true,
                isTopBarFocused = false,
                focusedRowKey = null,
                topmostRowKey = null,
                isListLoading = true,
            ),
        )
        assertTrue(
            shouldAllowHomeTopBarFocus(
                isTelevision = true,
                isShowingHomeList = true,
                isTopBarFocused = false,
                focusedRowKey = null,
                topmostRowKey = null,
                isListLoading = false,
            ),
        )
        assertFalse(
            shouldAllowHomeTopBarFocus(
                isTelevision = true,
                isShowingHomeList = true,
                isTopBarFocused = false,
                focusedRowKey = "continue_watching",
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
                isListLoading = false,
            ),
        )
        assertFalse(
            shouldAllowHomeTopBarFocus(
                isTelevision = true,
                isShowingHomeList = true,
                isTopBarFocused = false,
                focusedRowKey = null,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
                isListLoading = false,
            ),
        )
        assertTrue(
            shouldAllowHomeTopBarFocus(
                isTelevision = true,
                isShowingHomeList = true,
                isTopBarFocused = false,
                focusedRowKey = HERO_CAROUSEL_ROW_KEY,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
                isListLoading = false,
            ),
        )
        assertTrue(
            shouldAllowHomeTopBarFocus(
                isTelevision = true,
                isShowingHomeList = true,
                isTopBarFocused = true,
                focusedRowKey = null,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
                isListLoading = false,
            ),
        )
    }

    @Test
    fun `shouldShowHomeScrollToTop stays false on TV regardless of scroll index`() {
        for (index in listOf(0, 1, 2, 3)) {
            assertFalse(
                shouldShowHomeScrollToTop(isTelevision = false, firstVisibleItemIndex = index),
            )
        }
        for (index in listOf(4, 10)) {
            assertTrue(
                shouldShowHomeScrollToTop(isTelevision = false, firstVisibleItemIndex = index),
            )
        }

        for (index in listOf(0, 3, 4, 10, 100)) {
            assertFalse(
                shouldShowHomeScrollToTop(isTelevision = true, firstVisibleItemIndex = index),
            )
        }
    }

    @Test
    fun `isHomeTvAtInitialPosition detects initial target item and rejects scrolled or unfocused states`() {
        val target = HomeTvFocusTarget("continue_watching", itemIndex = 1)
        val visible = listOf<Pair<Any, Int>>("hero_carousel" to 0, "continue_watching" to 420)

        assertTrue(
            isHomeTvAtInitialPosition(
                target = target,
                focusedRowKey = "continue_watching",
                hasTargetRowHandle = true,
                isTargetFirstItemFocused = true,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                viewportStartOffset = 0,
                visibleRows = visible,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )

        // Focused on target row, but horizontally on a later card
        assertFalse(
            isHomeTvAtInitialPosition(
                target = target,
                focusedRowKey = "continue_watching",
                hasTargetRowHandle = true,
                isTargetFirstItemFocused = false,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                viewportStartOffset = 0,
                visibleRows = visible,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )

        // Focused outside list (e.g. top bar or navigation drawer)
        assertFalse(
            isHomeTvAtInitialPosition(
                target = target,
                focusedRowKey = null,
                hasTargetRowHandle = true,
                isTargetFirstItemFocused = false,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                viewportStartOffset = 0,
                visibleRows = visible,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )

        // Focused on another row (e.g. hero_carousel or latest_movies)
        assertFalse(
            isHomeTvAtInitialPosition(
                target = target,
                focusedRowKey = HERO_CAROUSEL_ROW_KEY,
                hasTargetRowHandle = true,
                isTargetFirstItemFocused = false,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                viewportStartOffset = 0,
                visibleRows = visible,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )
        assertFalse(
            isHomeTvAtInitialPosition(
                target = target,
                focusedRowKey = "latest_movies",
                hasTargetRowHandle = true,
                isTargetFirstItemFocused = false,
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 120,
                viewportStartOffset = 0,
                visibleRows = visible,
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )

        // Target row partially scrolled above viewportStartOffset
        assertFalse(
            isHomeTvAtInitialPosition(
                target = target,
                focusedRowKey = "continue_watching",
                hasTargetRowHandle = true,
                isTargetFirstItemFocused = true,
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 40,
                viewportStartOffset = 0,
                visibleRows = listOf("continue_watching" to -40),
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )

        // Fallback when target is null
        assertTrue(
            isHomeTvAtInitialPosition(
                target = null,
                focusedRowKey = HERO_CAROUSEL_ROW_KEY,
                hasTargetRowHandle = false,
                isTargetFirstItemFocused = false,
                firstVisibleItemIndex = 0,
                firstVisibleItemScrollOffset = 0,
                viewportStartOffset = 0,
                visibleRows = listOf(HERO_CAROUSEL_ROW_KEY to 0),
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )
        assertFalse(
            isHomeTvAtInitialPosition(
                target = null,
                focusedRowKey = HERO_CAROUSEL_ROW_KEY,
                hasTargetRowHandle = false,
                isTargetFirstItemFocused = false,
                firstVisibleItemIndex = 1,
                firstVisibleItemScrollOffset = 0,
                viewportStartOffset = 0,
                visibleRows = emptyList(),
                topmostRowKey = HERO_CAROUSEL_ROW_KEY,
            ),
        )
    }

    @Test
    fun `resolveHomeTvResetScrollTarget prefers settled position and avoids overshoot from below`() {
        val target = HomeTvFocusTarget("continue_watching", itemIndex = 1)

        assertEquals(
            0 to 240,
            resolveHomeTvResetScrollTarget(
                target = target,
                currentFirstVisibleItemIndex = 5,
                settledInitialScrollPosition = 0 to 240,
            ),
        )

        // Scrolling up from below (or already at target.itemIndex) without a recorded settled
        // position uses target.itemIndex instead of target.itemIndex - 1 so BringIntoView doesn't
        // reverse downward.
        assertEquals(
            1 to 0,
            resolveHomeTvResetScrollTarget(
                target = target,
                currentFirstVisibleItemIndex = 4,
                settledInitialScrollPosition = null,
            ),
        )
        assertEquals(
            1 to 0,
            resolveHomeTvResetScrollTarget(
                target = target,
                currentFirstVisibleItemIndex = 1,
                settledInitialScrollPosition = null,
            ),
        )

        // Scrolling down from above without a recorded settled position uses target.itemIndex - 1.
        assertEquals(
            0 to 0,
            resolveHomeTvResetScrollTarget(
                target = target,
                currentFirstVisibleItemIndex = 0,
                settledInitialScrollPosition = null,
            ),
        )
    }
}
