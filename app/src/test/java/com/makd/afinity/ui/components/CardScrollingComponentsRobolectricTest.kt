package com.makd.afinity.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CardScrollingComponentsRobolectricTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun `resolveMetadataRowLayout handles full fit, no separators, narrow truncation, and min clamp`() {
        val full =
            resolveMetadataRowLayout(
                itemWidths = intArrayOf(30, 40, 45),
                separatorWidth = 6,
                ellipsisWidth = 10,
                spacingPx = 4,
                maxWidth = 200,
                showSeparators = true,
            )
        // 30 + (4+6+4) + 40 + (4+6+4) + 45 = 143
        assertEquals(
            MetadataRowPlan(visibleCount = 3, showEllipsis = false, contentWidth = 143),
            full,
        )

        val noSep =
            resolveMetadataRowLayout(
                itemWidths = intArrayOf(30, 40, 45),
                separatorWidth = 6,
                ellipsisWidth = 10,
                spacingPx = 4,
                maxWidth = 200,
                showSeparators = false,
            )
        // 30 + 4 + 40 + 4 + 45 = 123
        assertEquals(
            MetadataRowPlan(visibleCount = 3, showEllipsis = false, contentWidth = 123),
            noSep,
        )

        val truncated =
            resolveMetadataRowLayout(
                itemWidths = intArrayOf(30, 40, 45),
                separatorWidth = 6,
                ellipsisWidth = 10,
                spacingPx = 4,
                maxWidth = 105,
                showSeparators = true,
            )
        // item0+sep+item1 = 30+14+40 = 84; + (4+10) = 98 <= 105 -> 2 visible + ellipsis
        assertEquals(
            MetadataRowPlan(visibleCount = 2, showEllipsis = true, contentWidth = 98),
            truncated,
        )

        val clamped =
            resolveMetadataRowLayout(
                itemWidths = intArrayOf(30, 40, 45),
                separatorWidth = 6,
                ellipsisWidth = 10,
                spacingPx = 4,
                maxWidth = 20,
                showSeparators = true,
            )
        assertEquals(
            MetadataRowPlan(visibleCount = 1, showEllipsis = false, contentWidth = 30),
            clamped,
        )

        val singleOverflow =
            resolveMetadataRowLayout(
                itemWidths = intArrayOf(40),
                separatorWidth = 6,
                ellipsisWidth = 10,
                spacingPx = 4,
                maxWidth = 20,
                showSeparators = true,
            )
        assertEquals(
            MetadataRowPlan(visibleCount = 1, showEllipsis = false, contentWidth = 40),
            singleOverflow,
        )

        val empty =
            resolveMetadataRowLayout(
                itemWidths = intArrayOf(),
                separatorWidth = 6,
                ellipsisWidth = 10,
                spacingPx = 4,
                maxWidth = 100,
                showSeparators = true,
            )
        assertEquals(
            MetadataRowPlan(visibleCount = 0, showEllipsis = false, contentWidth = 0),
            empty,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `MediaMetadataRow invalidates drawn pixels when content changes at identical size`() {
        var year by mutableStateOf(2024)
        lateinit var hostView: View

        fun captureBitmap(): Bitmap {
            composeTestRule.waitForIdle()
            lateinit var bitmap: Bitmap
            composeTestRule.runOnIdle {
                bitmap =
                    Bitmap.createBitmap(
                        hostView.width.coerceAtLeast(1),
                        hostView.height.coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                hostView.draw(Canvas(bitmap))
            }
            return bitmap
        }

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                hostView = LocalView.current
                Box(modifier = Modifier.width(120.dp).background(Color.Black)) {
                    MediaMetadataRow(
                        year = year,
                        communityRating = null,
                        criticRating = null,
                    )
                }
            }
        }

        val firstBitmap = captureBitmap()
        val secondBitmap: Bitmap
        try {
            year = 2025
            secondBitmap = captureBitmap()
            try {
                assertFalse(
                    "Expected rendered pixels to update when year changed without size change",
                    firstBitmap.sameAs(secondBitmap),
                )
            } finally {
                secondBitmap.recycle()
            }
        } finally {
            firstBitmap.recycle()
        }
    }

    @Test
    fun `MediaMetadataRow exposes visible accessibility contentDescription and truncates narrow widths`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val imdbDesc = context.getString(R.string.cd_imdb)
        val rtDesc = context.getString(R.string.cd_rotten_tomatoes)

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.width(260.dp)) {
                        MediaMetadataRow(
                            year = 2025,
                            communityRating = 8.4f,
                            criticRating = 91f,
                            showSeparators = true,
                            modifier = Modifier.testTag("full_row"),
                        )
                    }
                    Box(modifier = Modifier.width(260.dp)) {
                        MediaMetadataRow(
                            year = 2021,
                            communityRating = 5.2f,
                            criticRating = 42f,
                            showSeparators = false,
                            modifier = Modifier.testTag("no_sep_rotten"),
                        )
                    }
                    Box(modifier = Modifier.width(56.dp)) {
                        MediaMetadataRow(
                            year = 2024,
                            communityRating = 7.9f,
                            criticRating = 88f,
                            showSeparators = true,
                            modifier = Modifier.testTag("narrow_row"),
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        fun descriptionFor(tag: String): String =
            composeTestRule
                .onNodeWithTag(tag)
                .fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription]
                .joinToString(" ")

        val fullDesc = descriptionFor("full_row")
        assertTrue(fullDesc.contains("2025"))
        assertTrue(fullDesc.contains(imdbDesc))
        assertTrue(fullDesc.contains("8.4"))
        assertTrue(fullDesc.contains(rtDesc))
        assertTrue(fullDesc.contains("91%"))
        assertTrue(fullDesc.contains("•"))
        assertFalse(fullDesc.contains("…"))

        val noSepDesc = descriptionFor("no_sep_rotten")
        assertTrue(noSepDesc.contains("2021"))
        assertTrue(noSepDesc.contains("5.2"))
        assertTrue(noSepDesc.contains("42%"))
        assertFalse(noSepDesc.contains("•"))
        assertFalse(noSepDesc.contains("…"))

        val narrowDesc = descriptionFor("narrow_row")
        assertTrue(narrowDesc.contains("2024"))
        assertTrue(narrowDesc.contains("…"))
        assertFalse(narrowDesc.contains("88%"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `MediaMetadataRow draws visible pixels in both LTR and RTL`() {
        lateinit var hostView: View
        val blackArgb = Color.Black.toArgb()

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                hostView = LocalView.current
                Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(modifier = Modifier.width(240.dp)) {
                            MediaMetadataRow(
                                year = 2025,
                                communityRating = 8.4f,
                                criticRating = 91f,
                            )
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Box(modifier = Modifier.width(240.dp)) {
                            MediaMetadataRow(
                                year = 2025,
                                communityRating = 8.4f,
                                criticRating = 42f,
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        var nonBlackPixels = 0
        composeTestRule.runOnIdle {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            try {
                hostView.draw(Canvas(bitmap))
                for (y in 0 until bitmap.height) {
                    for (x in 0 until bitmap.width) {
                        if (bitmap.getPixel(x, y) != blackArgb) nonBlackPixels++
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }
        assertTrue(
            "Expected drawn metadata pixels in LTR/RTL, got $nonBlackPixels",
            nonBlackPixels > 50,
        )
    }

    @Test
    fun `MediaCardContainer preserves click handling and TV focus outline`() {
        var clicks = 0

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                CompositionLocalProvider(LocalIsTelevision provides true) {
                    MediaCardContainer(
                        onClick = { clicks++ },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = Color.DarkGray,
                        modifier = Modifier.size(120.dp, 180.dp).testTag("media_card_container"),
                    ) {
                        Text("Poster")
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("media_card_container").performClick()
        assertEquals(1, clicks)

        composeTestRule
            .onNodeWithTag("media_card_container")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("media_card_container").assertIsFocused()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `Badges read hoisted LocalCardBadgePainters when provided`() {
        var watchedDraws = 0
        var audiobookDraws = 0
        var fourKDraws = 0
        var unavailableDraws = 0
        lateinit var hostView: View

        fun countingPainter(onDraw: () -> Unit): Painter =
            object : Painter() {
                override val intrinsicSize: Size = Size(24f, 24f)

                override fun DrawScope.onDraw() {
                    onDraw()
                }
            }

        val customPainters =
            CardBadgePainters(
                watchedCheck = countingPainter { watchedDraws++ },
                audiobook = countingPainter { audiobookDraws++ },
                fourK = countingPainter { fourKDraws++ },
                unavailable = countingPainter { unavailableDraws++ },
            )

        composeTestRule.setContent {
            PreviewHost(themeMode = ThemeMode.DARK) {
                hostView = LocalView.current
                CompositionLocalProvider(LocalCardBadgePainters provides customPainters) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        PlayedBadge()
                        AudiobookBadge()
                        FourKBadge()
                        UnavailableBadge()
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            try {
                hostView.draw(Canvas(bitmap))
            } finally {
                bitmap.recycle()
            }
        }
        assertTrue("Expected hoisted watched painter draw", watchedDraws > 0)
        assertTrue("Expected hoisted audiobook painter draw", audiobookDraws > 0)
        assertTrue("Expected hoisted 4K painter draw", fourKDraws > 0)
        assertTrue("Expected hoisted unavailable painter draw", unavailableDraws > 0)
    }

    @Test
    fun `resolveCrossfadeMillis disables crossfade on TV by default and respects explicit overrides`() {
        assertEquals(0, resolveCrossfadeMillis(crossfadeMillis = null, isTelevision = true))
        assertEquals(
            IMAGE_CROSSFADE_MILLIS,
            resolveCrossfadeMillis(crossfadeMillis = null, isTelevision = false),
        )
        assertEquals(120, resolveCrossfadeMillis(crossfadeMillis = 120, isTelevision = true))
        assertEquals(0, resolveCrossfadeMillis(crossfadeMillis = 0, isTelevision = false))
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
