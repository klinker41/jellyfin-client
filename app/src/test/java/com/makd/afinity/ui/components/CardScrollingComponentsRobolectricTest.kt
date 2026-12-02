package com.makd.afinity.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.makd.afinity.R
import com.makd.afinity.ui.home.HERO_CAROUSEL_ROW_KEY
import com.makd.afinity.ui.home.HomeTvFocusState
import com.makd.afinity.ui.home.HomeTvHeroFocusScrollBridge
import com.makd.afinity.ui.home.rememberHomeTvFocusState
import com.makd.afinity.ui.preview.PreviewHost
import com.makd.afinity.ui.theme.ThemeMode
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CardScrollingComponentsRobolectricTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun `MediaMetadataRow renders year, ratings, separators, and truncates narrow widths`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val imdbDesc = context.getString(R.string.cd_imdb)
        val rtDesc = context.getString(R.string.cd_rotten_tomatoes)

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.width(260.dp).testTag("full_row")) {
                        MediaMetadataRow(
                            year = 2025,
                            communityRating = 8.4f,
                            criticRating = 91f,
                            showSeparators = true,
                        )
                    }
                    Box(modifier = Modifier.width(260.dp).testTag("no_sep_rotten")) {
                        MediaMetadataRow(
                            year = 2021,
                            communityRating = 5.2f,
                            criticRating = 42f,
                            showSeparators = false,
                        )
                    }
                    Box(modifier = Modifier.width(56.dp).testTag("narrow_row")) {
                        MediaMetadataRow(
                            year = 2024,
                            communityRating = 7.9f,
                            criticRating = 88f,
                            showSeparators = true,
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2025").assertIsDisplayed()
        composeTestRule.onNodeWithText("8.4").assertIsDisplayed()
        composeTestRule.onNodeWithText("91%").assertIsDisplayed()
        composeTestRule.onNodeWithText("2021").assertIsDisplayed()
        composeTestRule.onNodeWithText("5.2").assertIsDisplayed()
        composeTestRule.onNodeWithText("42%").assertIsDisplayed()
        composeTestRule.onNodeWithText("2024").assertIsDisplayed()
        composeTestRule
            .onNode(hasText("…") and hasAnyAncestor(hasTestTag("narrow_row")))
            .assertIsDisplayed()
        composeTestRule
            .onNode(hasText("…") and hasAnyAncestor(hasTestTag("full_row")))
            .assertIsNotDisplayed()
        composeTestRule
            .onNode(hasText("…") and hasAnyAncestor(hasTestTag("no_sep_rotten")))
            .assertIsNotDisplayed()
        composeTestRule
            .onNode(hasText("88%") and hasAnyAncestor(hasTestTag("narrow_row")))
            .assertIsNotDisplayed()
        assertTrue(
            composeTestRule
                .onAllNodes(androidx.compose.ui.test.hasContentDescription(imdbDesc))
                .fetchSemanticsNodes()
                .isNotEmpty(),
        )
        assertTrue(
            composeTestRule
                .onAllNodes(androidx.compose.ui.test.hasContentDescription(rtDesc))
                .fetchSemanticsNodes()
                .isNotEmpty(),
        )
    }

    @Test
    fun `PlayedBadge renders in both bounded and unbounded widths`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val watchedDesc = context.getString(R.string.cd_watched)

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                Column {
                    Box(modifier = Modifier.size(width = 140.dp, height = 210.dp)) {
                        PlayedBadge(
                            modifier = Modifier.align(Alignment.TopEnd).testTag("bounded_badge"),
                        )
                    }
                    Box {
                        PlayedBadge(
                            modifier = Modifier.testTag("unbounded_badge"),
                            contentDescription = "Watched Unbounded",
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(watchedDesc).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Watched Unbounded").assertIsDisplayed()
    }

    @Test
    fun `CardPill and MediaCountBadge match bounded cardWidth and fallback behavior`() {
        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                Column {
                    Box(modifier = Modifier.size(width = 120.dp, height = 160.dp)) {
                        MediaCountBadge(text = "14", cardWidth = 120.dp)
                    }
                    Box(modifier = Modifier.size(width = 56.dp, height = 80.dp)) {
                        MediaCountBadge(text = "7", cardWidth = 56.dp)
                    }
                    Box(modifier = Modifier.size(width = 56.dp, height = 80.dp)) {
                        CardPill(
                            text = "9",
                            containerColor = Color.Blue,
                            contentColor = Color.White,
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("14").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("7").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("9").assertIsDisplayed()
    }

    @Test
    fun `rememberMediaGridState and rememberHomeListState initialize and scroll`() {
        lateinit var gridState: LazyGridState
        lateinit var listState: LazyListState
        lateinit var scope: CoroutineScope

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                gridState = rememberMediaGridState()
                listState = rememberHomeListState()
                scope = rememberCoroutineScope()
                Column(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = gridState,
                        modifier = Modifier.fillMaxWidth().height(240.dp),
                    ) {
                        items(60) { index ->
                            Text("Grid $index", modifier = Modifier.height(60.dp))
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().height(240.dp),
                    ) {
                        items(40) { index ->
                            Text("Row $index", modifier = Modifier.height(60.dp))
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            scope.launch {
                gridState.scrollToItem(24)
                listState.scrollToItem(15)
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(24, gridState.firstVisibleItemIndex)
        assertEquals(15, listState.firstVisibleItemIndex)
    }

    @Test
    fun `CardIconBadge respects explicit smaller and larger size constraints`() {
        var smallSize = IntSize.Zero
        var largeSize = IntSize.Zero
        var expectedSmallPx = 0
        var expectedLargePx = 0

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                val density = LocalDensity.current
                expectedSmallPx = with(density) { 12.dp.roundToPx() }
                expectedLargePx = with(density) { 40.dp.roundToPx() }
                Column {
                    PlayedBadge(
                        modifier = Modifier.size(12.dp).onSizeChanged { smallSize = it },
                        contentDescription = "Small Badge",
                    )
                    PlayedBadge(
                        modifier = Modifier.size(40.dp).onSizeChanged { largeSize = it },
                        contentDescription = "Large Badge",
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(IntSize(expectedSmallPx, expectedSmallPx), smallSize)
        assertEquals(IntSize(expectedLargePx, expectedLargePx), largeSize)
        composeTestRule.onNodeWithContentDescription("Small Badge").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Large Badge").assertIsDisplayed()
    }

    @Test
    fun `HomeTvHeroFocusScrollBridge scrolls to hero on TV only`() {
        lateinit var tvListState: LazyListState
        lateinit var phoneListState: LazyListState
        lateinit var tvFocus: HomeTvFocusState
        lateinit var phoneFocus: HomeTvFocusState
        lateinit var scope: CoroutineScope

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                scope = rememberCoroutineScope()
                Column(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalIsTelevision provides true) {
                        tvListState = rememberHomeListState()
                        tvFocus = rememberHomeTvFocusState(target = null)
                        HomeTvHeroFocusScrollBridge(tvFocus = tvFocus, lazyListState = tvListState)
                        LazyColumn(
                            state = tvListState,
                            modifier = Modifier.fillMaxWidth().height(200.dp),
                        ) {
                            items(20) { index ->
                                Text("TV $index", modifier = Modifier.height(60.dp))
                            }
                        }
                    }
                    CompositionLocalProvider(LocalIsTelevision provides false) {
                        phoneListState = rememberHomeListState()
                        phoneFocus = rememberHomeTvFocusState(target = null)
                        HomeTvHeroFocusScrollBridge(
                            tvFocus = phoneFocus,
                            lazyListState = phoneListState,
                        )
                        LazyColumn(
                            state = phoneListState,
                            modifier = Modifier.fillMaxWidth().height(200.dp),
                        ) {
                            items(20) { index ->
                                Text("Phone $index", modifier = Modifier.height(60.dp))
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            scope.launch {
                tvListState.scrollToItem(10)
                phoneListState.scrollToItem(10)
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(10, tvListState.firstVisibleItemIndex)
        assertEquals(10, phoneListState.firstVisibleItemIndex)

        composeTestRule.runOnIdle {
            tvFocus.onRowFocused(HERO_CAROUSEL_ROW_KEY)
            phoneFocus.onRowFocused(HERO_CAROUSEL_ROW_KEY)
        }
        composeTestRule.waitForIdle()
        assertEquals(0, tvListState.firstVisibleItemIndex)
        assertEquals(0, tvListState.firstVisibleItemScrollOffset)
        assertEquals(10, phoneListState.firstVisibleItemIndex)
    }
}
