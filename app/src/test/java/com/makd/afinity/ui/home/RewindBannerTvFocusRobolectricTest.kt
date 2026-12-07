package com.makd.afinity.ui.home

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.makd.afinity.R
import com.makd.afinity.data.repository.PlaybackRow
import com.makd.afinity.ui.audiobookshelf.rewind.RewindBanner
import com.makd.afinity.ui.audiobookshelf.rewind.RewindBannerState
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.components.ContinueWatchingCard
import com.makd.afinity.ui.components.HeroCarousel
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.PreviewHost
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class RewindBannerTvFocusRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule(ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    private fun sampleBannerState(dismissed: Boolean = false) =
        RewindBannerState(
            year = 2026,
            hours = 42,
            coverUrls = emptyList(),
            dismissed = dismissed,
            serverName = "Home Jellyfin",
        )

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `dpad navigates to rewind banner X button, returns left, and triggers open and dismiss`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pressPlayText = context.getString(R.string.rewind_press_play)
        val hideDesc = context.getString(R.string.rewind_hide_banner)
        val cwItems = PreviewData.landscapeRow.take(2)

        var openedCount = 0
        var dismissedCount = 0

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        RewindBanner(
                            state = sampleBannerState(),
                            source = "Home Jellyfin",
                            onOpen = { openedCount++ },
                            onDismiss = { dismissedCount++ },
                            modifier = Modifier.testTag("rewind_banner"),
                        )
                        CardRow(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                            items(cwItems, key = { it.id }) { item ->
                                ContinueWatchingCard(
                                    item = item,
                                    onClick = {},
                                    cardWidth = 200.dp,
                                    modifier = Modifier.testTag("cw_${item.name}"),
                                )
                            }
                        }
                    }
                }
            }
        }

        val bannerOpenNode =
            composeTestRule.onNode(
                hasAnyAncestor(hasTestTag("rewind_banner")) and
                    hasClickAction() and
                    hasText(pressPlayText, substring = true),
            )
        val dismissButtonNode = composeTestRule.onNodeWithContentDescription(hideDesc)
        val firstCwCard =
            composeTestRule.onNode(
                hasAnyAncestor(hasTestTag("cw_${cwItems[0].name}")) and hasClickAction(),
            )

        firstCwCard.performSemanticsAction(SemanticsActions.RequestFocus)
        firstCwCard.assertIsFocused()

        firstCwCard.performKeyInput { pressKey(Key.DirectionUp) }
        bannerOpenNode.assertIsFocused()

        bannerOpenNode.performKeyInput { pressKey(Key.DirectionRight) }
        dismissButtonNode.assertIsFocused()

        dismissButtonNode.performKeyInput { pressKey(Key.DirectionLeft) }
        bannerOpenNode.assertIsFocused()

        bannerOpenNode.performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(1, openedCount)
        assertEquals(0, dismissedCount)

        bannerOpenNode.performKeyInput { pressKey(Key.DirectionRight) }
        dismissButtonNode.assertIsFocused()

        dismissButtonNode.performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(1, openedCount)
        assertEquals(1, dismissedCount)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `dpad escapes vertically up and down from both banner surface and X button`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pressPlayText = context.getString(R.string.rewind_press_play)
        val hideDesc = context.getString(R.string.rewind_hide_banner)
        val cwItems = PreviewData.landscapeRow.take(2)

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item {
                            Button(
                                onClick = {},
                                modifier = Modifier.testTag("above_btn"),
                            ) {
                                Text("Above")
                            }
                        }
                        item {
                            RewindBanner(
                                state = sampleBannerState(),
                                source = "Home Jellyfin",
                                onOpen = {},
                                onDismiss = {},
                                modifier = Modifier.testTag("rewind_banner"),
                            )
                        }
                        item {
                            CardRow(
                                modifier = Modifier.testTag("cw_row").fillMaxWidth().height(200.dp),
                            ) {
                                items(cwItems, key = { it.id }) { item ->
                                    ContinueWatchingCard(
                                        item = item,
                                        onClick = {},
                                        cardWidth = 200.dp,
                                        modifier = Modifier.testTag("cw_${item.name}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val aboveBtn = composeTestRule.onNodeWithTag("above_btn")
        val bannerOpenNode =
            composeTestRule.onNode(
                hasAnyAncestor(hasTestTag("rewind_banner")) and
                    hasClickAction() and
                    hasText(pressPlayText, substring = true),
            )
        val dismissButtonNode = composeTestRule.onNodeWithContentDescription(hideDesc)
        val focusedCwCard =
            composeTestRule.onNode(hasAnyAncestor(hasTestTag("cw_row")) and isFocused())

        // From banner open surface: up -> above, down -> below
        bannerOpenNode.performSemanticsAction(SemanticsActions.RequestFocus)
        bannerOpenNode.assertIsFocused()

        bannerOpenNode.performKeyInput { pressKey(Key.DirectionUp) }
        aboveBtn.assertIsFocused()

        aboveBtn.performKeyInput { pressKey(Key.DirectionDown) }
        bannerOpenNode.assertIsFocused()

        bannerOpenNode.performKeyInput { pressKey(Key.DirectionDown) }
        composeTestRule
            .onNode(hasAnyAncestor(hasTestTag("rewind_banner")) and isFocused())
            .assertDoesNotExist()
        focusedCwCard.assertExists()

        // From X button: up -> above, down -> below
        focusedCwCard.performKeyInput { pressKey(Key.DirectionUp) }
        bannerOpenNode.assertIsFocused()
        bannerOpenNode.performKeyInput { pressKey(Key.DirectionRight) }
        dismissButtonNode.assertIsFocused()

        dismissButtonNode.performKeyInput { pressKey(Key.DirectionUp) }
        aboveBtn.assertIsFocused()

        dismissButtonNode.performSemanticsAction(SemanticsActions.RequestFocus)
        dismissButtonNode.assertIsFocused()
        dismissButtonNode.performKeyInput { pressKey(Key.DirectionDown) }
        composeTestRule
            .onNode(hasAnyAncestor(hasTestTag("rewind_banner")) and isFocused())
            .assertDoesNotExist()
        focusedCwCard.assertExists()
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `dismissing rewind banner on TV home screen recovers focus to target content row`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pressPlayText = context.getString(R.string.rewind_press_play)
        val hideDesc = context.getString(R.string.rewind_hide_banner)
        val cwItems = PreviewData.landscapeRow.take(2)
        var bannerState by mutableStateOf<RewindBannerState?>(sampleBannerState())

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                var ready by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    inputModeManager.requestInputMode(InputMode.Keyboard)
                    ready = true
                }

                if (ready) {
                    CompositionLocalProvider(LocalIsTelevision provides true) {
                        val lazyListState = rememberLazyListState()
                        val scope = rememberCoroutineScope()
                        val showBanner = bannerState?.let { !it.dismissed } == true
                        val target =
                            resolveInitialTvFocusTarget(
                                isOffline = false,
                                loadedPlaybackRows =
                                    setOf(PlaybackRow.CONTINUE_WATCHING, PlaybackRow.NEXT_UP),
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
                                showYearBanner = showBanner,
                            )
                        val tvFocus = rememberHomeTvFocusState(target)

                        HomeTvInitialFocusEffect(lazyListState = lazyListState, tvFocus = tvFocus)

                        LazyColumn(
                            state = lazyListState,
                            modifier =
                                Modifier.fillMaxSize()
                                    .focusRequester(tvFocus.listFocusRequester)
                                    .focusGroup(),
                        ) {
                            item(key = HERO_CAROUSEL_ROW_KEY) {
                                HeroCarousel(
                                    items = PreviewData.posterRow.take(2),
                                    onWatchNowClick = {},
                                    onPlayTrailerClick = {},
                                    onMoreInformationClick = {},
                                )
                            }
                            bannerState
                                ?.takeIf { !it.dismissed }
                                ?.let { banner ->
                                    item(key = YOUR_YEAR_BANNER_ROW_KEY) {
                                        HomeTvRowBox(
                                            rowKey = YOUR_YEAR_BANNER_ROW_KEY,
                                            tvFocus = tvFocus,
                                            modifier = Modifier.padding(horizontal = 24.dp),
                                        ) {
                                            RewindBanner(
                                                state = banner,
                                                source = banner.serverName.orEmpty(),
                                                onOpen = {},
                                                onDismiss = {
                                                    bannerState = banner.copy(dismissed = true)
                                                    scope.launch {
                                                        tvFocus.recoverFocusAfterRowDismissed(
                                                            YOUR_YEAR_BANNER_ROW_KEY,
                                                        )
                                                    }
                                                },
                                                modifier = Modifier.testTag("rewind_banner"),
                                            )
                                        }
                                    }
                                }
                            item(key = "continue_watching") {
                                HomeTvRowBox(rowKey = "continue_watching", tvFocus = tvFocus) {
                                    CardRow(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                                        items(cwItems, key = { it.id }) { item ->
                                            ContinueWatchingCard(
                                                item = item,
                                                onClick = {},
                                                cardWidth = 200.dp,
                                                modifier = Modifier.testTag("cw_${item.name}"),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val firstCwCard =
            composeTestRule.onNode(
                hasAnyAncestor(hasTestTag("cw_${cwItems[0].name}")) and hasClickAction(),
            )
        firstCwCard.assertIsFocused()

        // Navigate up to RewindBanner, then right to X button, then press Center to dismiss
        firstCwCard.performKeyInput { pressKey(Key.DirectionUp) }
        val bannerOpenNode =
            composeTestRule.onNode(
                hasAnyAncestor(hasTestTag("rewind_banner")) and
                    hasClickAction() and
                    hasText(pressPlayText, substring = true),
            )
        bannerOpenNode.assertIsFocused()

        bannerOpenNode.performKeyInput { pressKey(Key.DirectionRight) }
        val dismissButtonNode = composeTestRule.onNodeWithContentDescription(hideDesc)
        dismissButtonNode.assertIsFocused()

        dismissButtonNode.performKeyInput { pressKey(Key.DirectionCenter) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("rewind_banner").assertDoesNotExist()
        firstCwCard.assertIsFocused()
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w960dp-h540dp")
    fun `rtl layout moves focus left from banner to X button and right back to banner`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pressPlayText = context.getString(R.string.rewind_press_play)
        val hideDesc = context.getString(R.string.rewind_hide_banner)

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(
                    LocalIsTelevision provides true,
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        RewindBanner(
                            state = sampleBannerState(),
                            source = "Home Jellyfin",
                            onOpen = {},
                            onDismiss = {},
                            modifier = Modifier.testTag("rewind_banner"),
                        )
                    }
                }
            }
        }

        val bannerOpenNode =
            composeTestRule.onNode(
                hasAnyAncestor(hasTestTag("rewind_banner")) and
                    hasClickAction() and
                    hasText(pressPlayText, substring = true),
            )
        val dismissButtonNode = composeTestRule.onNodeWithContentDescription(hideDesc)

        bannerOpenNode.performSemanticsAction(SemanticsActions.RequestFocus)
        bannerOpenNode.assertIsFocused()

        bannerOpenNode.performKeyInput { pressKey(Key.DirectionLeft) }
        dismissButtonNode.assertIsFocused()

        dismissButtonNode.performKeyInput { pressKey(Key.DirectionRight) }
        bannerOpenNode.assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `dismiss X button remains drawn above focused banner surface`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pressPlayText = context.getString(R.string.rewind_press_play)
        val hideDesc = context.getString(R.string.rewind_hide_banner)
        lateinit var hostView: View
        lateinit var inputModeManager: InputModeManager

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                hostView = LocalView.current
                inputModeManager = LocalInputModeManager.current

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        RewindBanner(
                            state = sampleBannerState(),
                            source = "Home Jellyfin",
                            onOpen = {},
                            onDismiss = {},
                            modifier = Modifier.testTag("rewind_banner"),
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val dismissNode = composeTestRule.onNode(hasContentDescription(hideDesc))
        val bounds = dismissNode.fetchSemanticsNode().boundsInRoot

        fun countWhiteIconPixels(): Int {
            composeTestRule.waitForIdle()
            var count = 0
            composeTestRule.runOnIdle {
                val bitmap =
                    Bitmap.createBitmap(
                        hostView.width.coerceAtLeast(1),
                        hostView.height.coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                try {
                    hostView.draw(Canvas(bitmap))
                    val startX = bounds.left.roundToInt().coerceIn(0, bitmap.width - 1)
                    val endX = bounds.right.roundToInt().coerceIn(0, bitmap.width - 1)
                    val startY = bounds.top.roundToInt().coerceIn(0, bitmap.height - 1)
                    val endY = bounds.bottom.roundToInt().coerceIn(0, bitmap.height - 1)
                    for (x in startX..endX) {
                        for (y in startY..endY) {
                            val pixel = bitmap.getPixel(x, y)
                            val r = android.graphics.Color.red(pixel)
                            val g = android.graphics.Color.green(pixel)
                            val b = android.graphics.Color.blue(pixel)
                            if (r > 235 && g > 235 && b > 235) {
                                count++
                            }
                        }
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            return count
        }

        val unfocusedWhitePixels = countWhiteIconPixels()
        assertTrue("Expected white X icon pixels when unfocused", unfocusedWhitePixels > 0)

        composeTestRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        val bannerOpenNode =
            composeTestRule.onNode(
                hasAnyAncestor(hasTestTag("rewind_banner")) and
                    hasClickAction() and
                    hasText(pressPlayText, substring = true),
            )
        bannerOpenNode.performSemanticsAction(SemanticsActions.RequestFocus)
        bannerOpenNode.assertIsFocused()

        val focusedWhitePixels = countWhiteIconPixels()
        assertTrue(
            "Expected X icon pixels to remain visible above focused banner " +
                "(unfocused=$unfocusedWhitePixels, focused=$focusedWhitePixels)",
            focusedWhitePixels >= unfocusedWhitePixels,
        )
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `touch clicks on banner open surface and X button invoke distinct callbacks`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pressPlayText = context.getString(R.string.rewind_press_play)
        val hideDesc = context.getString(R.string.rewind_hide_banner)

        var openedCount = 0
        var dismissedCount = 0

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                CompositionLocalProvider(LocalIsTelevision provides false) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        RewindBanner(
                            state = sampleBannerState(),
                            source = "Home Jellyfin",
                            onOpen = { openedCount++ },
                            onDismiss = { dismissedCount++ },
                            modifier = Modifier.testTag("rewind_banner"),
                        )
                    }
                }
            }
        }

        composeTestRule
            .onNode(
                hasAnyAncestor(hasTestTag("rewind_banner")) and
                    hasClickAction() and
                    hasText(pressPlayText, substring = true),
            )
            .performClick()
        assertEquals(1, openedCount)
        assertEquals(0, dismissedCount)

        composeTestRule.onNodeWithContentDescription(hideDesc).performClick()
        assertEquals(1, openedCount)
        assertEquals(1, dismissedCount)
    }
}
