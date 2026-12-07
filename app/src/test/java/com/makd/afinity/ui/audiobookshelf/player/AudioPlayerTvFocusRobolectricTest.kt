package com.makd.afinity.ui.audiobookshelf.player

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.makd.afinity.R
import com.makd.afinity.data.models.audiobook.BookChapter
import com.makd.afinity.data.models.player.SeekStep
import com.makd.afinity.player.ContinueListeningQueueItem
import com.makd.afinity.player.common.EqualizerState
import com.makd.afinity.testutil.TestMediaFixtures
import com.makd.afinity.ui.audiobookshelf.player.components.ChapterSelector
import com.makd.afinity.ui.audiobookshelf.player.components.PlaybackSpeedSelector
import com.makd.afinity.ui.audiobookshelf.player.components.PlayerControls
import com.makd.afinity.ui.audiobookshelf.player.components.SleepTimerDialog
import com.makd.afinity.ui.components.TRANSPORT_SEEK_BAR_DOT_TEST_TAG
import com.makd.afinity.ui.components.TRANSPORT_SEEK_BAR_FOCUS_RING_TEST_TAG
import com.makd.afinity.ui.components.resolveTransportSeekBarTargetStyle
import com.makd.afinity.ui.player.AudioMiniPlayer
import com.makd.afinity.ui.player.AudioMiniPlayerState
import com.makd.afinity.ui.player.components.AudioCoverArt
import com.makd.afinity.ui.player.components.AudioPlayerControlSlot
import com.makd.afinity.ui.player.components.AudioPlayerLayout
import com.makd.afinity.ui.player.components.AudioPlayerScaffold
import com.makd.afinity.ui.player.components.AudioPlayerTitleBlock
import com.makd.afinity.ui.player.components.AudioPlayerValueSlot
import com.makd.afinity.ui.player.components.ContinueListeningQueueSheet
import com.makd.afinity.ui.player.components.EqualizerBottomSheet
import com.makd.afinity.ui.player.components.PlayerMoreRow
import com.makd.afinity.ui.player.components.PlayerMoreSectionHeader
import com.makd.afinity.ui.player.components.PlayerMoreSheet
import com.makd.afinity.ui.preview.PreviewHost
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w960dp-h540dp")
class AudioPlayerTvFocusRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule(ComposeUiTestConfig(inputMode = InputMode.Keyboard))

    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun drawBitmap(view: View): Bitmap {
        val bitmap =
            Bitmap.createBitmap(
                view.width.coerceAtLeast(1),
                view.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
        composeTestRule.runOnIdle { view.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun maxRedOutsideTopEdge(
        view: View,
        bounds: Rect,
        minOffsetPx: Int,
        maxOffsetPx: Int,
    ): Int {
        val bitmap = drawBitmap(view)
        return try {
            val cx = bounds.center.x.roundToInt().coerceIn(0, bitmap.width - 1)
            val startY = (bounds.top - maxOffsetPx).roundToInt().coerceIn(0, bitmap.height - 1)
            val endY = (bounds.top - minOffsetPx).roundToInt().coerceIn(0, bitmap.height - 1)
            var peak = 0
            for (y in startY..endY) {
                val red = android.graphics.Color.red(bitmap.getPixel(cx, y))
                if (red > peak) peak = red
            }
            peak
        } finally {
            bitmap.recycle()
        }
    }

    private fun maxRedOutsideLeftEdge(
        view: View,
        bounds: Rect,
        minOffsetPx: Int,
        maxOffsetPx: Int,
    ): Int {
        val bitmap = drawBitmap(view)
        return try {
            val cy = bounds.center.y.roundToInt().coerceIn(0, bitmap.height - 1)
            val startX = (bounds.left - maxOffsetPx).roundToInt().coerceIn(0, bitmap.width - 1)
            val endX = (bounds.left - minOffsetPx).roundToInt().coerceIn(0, bitmap.width - 1)
            var peak = 0
            for (x in startX..endX) {
                val red = android.graphics.Color.red(bitmap.getPixel(x, cy))
                if (red > peak) peak = red
            }
            peak
        } finally {
            bitmap.recycle()
        }
    }

    private fun SemanticsNodeInteraction.rectBounds(): Rect {
        val b = getBoundsInRoot()
        return with(composeTestRule.density) {
            Rect(
                left = b.left.toPx(),
                top = b.top.toPx(),
                right = b.right.toPx(),
                bottom = b.bottom.toPx(),
            )
        }
    }

    @Test
    fun `resolveTransportSeekBarTargetStyle preserves touch defaults and emphasizes TV focus`() {
        val touchUnfocused =
            resolveTransportSeekBarTargetStyle(
                isTelevision = false,
                isNonTouchInput = false,
                isFocused = false,
                isDragging = false,
                isDark = true,
            )
        val touchDragging =
            resolveTransportSeekBarTargetStyle(
                isTelevision = false,
                isNonTouchInput = false,
                isFocused = false,
                isDragging = true,
                isDark = true,
            )
        val keyboardUnfocused =
            resolveTransportSeekBarTargetStyle(
                isTelevision = false,
                isNonTouchInput = true,
                isFocused = false,
                isDragging = false,
                isDark = true,
            )
        val keyboardFocused =
            resolveTransportSeekBarTargetStyle(
                isTelevision = false,
                isNonTouchInput = true,
                isFocused = true,
                isDragging = false,
                isDark = true,
            )

        assertFalse(touchUnfocused.useTvTrackBounds)
        assertEquals(16.dp, touchUnfocused.thumbContainerSize)
        assertEquals(16.dp, touchUnfocused.dotSize)
        assertEquals(2.dp, touchUnfocused.trackHeight)
        assertEquals(0f, touchUnfocused.ringAlpha, 0.001f)
        assertEquals(0f, touchUnfocused.haloAlpha, 0.001f)
        assertEquals(touchUnfocused, touchDragging)
        assertEquals(touchUnfocused, keyboardUnfocused)

        assertTrue(keyboardFocused.useTvTrackBounds)
        assertEquals(28.dp, keyboardFocused.thumbContainerSize)
        assertEquals(18.dp, keyboardFocused.dotSize)
        assertEquals(6.dp, keyboardFocused.trackHeight)
        assertEquals(1f, keyboardFocused.ringAlpha, 0.001f)

        val tvUnfocused =
            resolveTransportSeekBarTargetStyle(
                isTelevision = true,
                isNonTouchInput = true,
                isFocused = false,
                isDragging = false,
                isDark = true,
            )
        val tvFocused =
            resolveTransportSeekBarTargetStyle(
                isTelevision = true,
                isNonTouchInput = true,
                isFocused = true,
                isDragging = false,
                isDark = true,
            )
        val tvDragging =
            resolveTransportSeekBarTargetStyle(
                isTelevision = true,
                isNonTouchInput = true,
                isFocused = false,
                isDragging = true,
                isDark = true,
            )
        val lightTouchUnfocused =
            resolveTransportSeekBarTargetStyle(
                isTelevision = false,
                isNonTouchInput = false,
                isFocused = false,
                isDragging = false,
                isDark = false,
            )
        assertTrue(tvUnfocused.useTvTrackBounds)
        assertTrue(tvFocused.useTvTrackBounds)
        assertEquals(28.dp, tvUnfocused.thumbContainerSize)
        assertEquals(28.dp, tvFocused.thumbContainerSize)
        assertEquals(10.dp, tvUnfocused.dotSize)
        assertEquals(18.dp, tvFocused.dotSize)
        assertEquals(3.dp, tvUnfocused.trackHeight)
        assertEquals(6.dp, tvFocused.trackHeight)
        assertEquals(0f, tvUnfocused.ringAlpha, 0.001f)
        assertEquals(1f, tvFocused.ringAlpha, 0.001f)
        assertEquals(keyboardFocused, tvFocused)
        assertEquals(tvFocused, tvDragging)
        assertEquals(0.15f, lightTouchUnfocused.inactiveTrackAlpha, 0.001f)
        assertEquals(0.35f, lightTouchUnfocused.bufferedTrackAlpha, 0.001f)
        assertTrue(tvFocused.haloAlpha > tvUnfocused.haloAlpha)
        assertTrue(tvFocused.activeTrackAlpha > tvUnfocused.activeTrackAlpha)
        assertTrue(tvFocused.inactiveTrackAlpha > tvUnfocused.inactiveTrackAlpha)
        assertTrue(tvFocused.bufferedTrackAlpha > tvUnfocused.bufferedTrackAlpha)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `AudioPlayerTitleBlock plainClickable renders focus outline on TV`() {
        lateinit var hostView: View
        var minRingOffsetPx = 0
        var maxRingOffsetPx = 0

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                hostView = LocalView.current
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                minRingOffsetPx = with(LocalDensity.current) { 1.dp.toPx().roundToInt() }
                maxRingOffsetPx = with(LocalDensity.current) { 10.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(24.dp)) {
                        AudioPlayerTitleBlock(
                            title = "Episode Title",
                            subtitle = "Clickable Show Name",
                            accentLine = "Chapter 1",
                            accentColor = Color.White,
                            isLandscape = true,
                            onSubtitleClick = {},
                            onAccentLineClick = {},
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val subtitleNode =
            composeTestRule.onNode(hasText("Clickable Show Name") and hasClickAction())
        subtitleNode.performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        subtitleNode.assertIsFocused()
        assertTrue(
            "Expected focus outline on plainClickable subtitle",
            maxRedOutsideTopEdge(
                hostView,
                subtitleNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `podcast player focuses play pause initially and highlights all TV controls on dpad navigation`() {
        lateinit var hostView: View
        var minRingOffsetPx = 0
        var maxRingOffsetPx = 0
        val chapters =
            listOf(
                BookChapter(id = 0, start = 0.0, end = 600.0, title = "Intro"),
                BookChapter(id = 1, start = 600.0, end = 1200.0, title = "Chapter 2"),
                BookChapter(id = 2, start = 1200.0, end = 1800.0, title = "Chapter 3"),
            )

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                hostView = LocalView.current
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                minRingOffsetPx = with(LocalDensity.current) { 1.dp.toPx().roundToInt() }
                maxRingOffsetPx = with(LocalDensity.current) { 10.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    AudioPlayerScaffold(
                        isLandscape = true,
                        isCasting = false,
                        accentColor = Color.Black,
                        snackbarHostState = remember { SnackbarHostState() },
                        onMinimize = {},
                        onCastClick = {},
                        onMoreClick = {},
                        castRemote = {},
                        cover = { style ->
                            AudioCoverArt(
                                imageUrl = null,
                                blurHash = null,
                                placeholderIcon = painterResource(R.drawable.ic_apple_podcast),
                                style = style,
                                modifier = AudioPlayerLayout.CoverSizeCap.aspectRatio(1f),
                            )
                        },
                        info = {
                            AudioPlayerTitleBlock(
                                title = "Podcast Episode",
                                subtitle = "Podcast Show",
                                accentLine = "Chapter 2",
                                accentColor = Color.Black,
                                isLandscape = true,
                            )
                        },
                        controls = {
                            PlayerControls(
                                currentTime = 800.0,
                                duration = 1800.0,
                                bufferedPosition = 1100.0,
                                isPlaying = true,
                                isBuffering = false,
                                audioCodec = "MP3",
                                onPlayPauseClick = {},
                                onSkipForward = {},
                                onSkipBackward = {},
                                onSeek = {},
                                onPreviousChapter = {},
                                onNextChapter = {},
                                accentColor = Color.Black,
                                currentChapter = chapters[1],
                                seekBackStep = SeekStep.TEN,
                                seekForwardStep = SeekStep.THIRTY,
                            )
                        },
                        actions = {
                            AudioPlayerValueSlot(
                                value = "1.5x",
                                contentDescription =
                                    stringResource(R.string.abs_playback_speed_label),
                                onClick = {},
                                active = true,
                                activeColor = Color.White,
                            )
                            AudioPlayerControlSlot(
                                painter = painterResource(R.drawable.ic_playlist_alt),
                                contentDescription = stringResource(R.string.cd_abs_chapters),
                                onClick = {},
                            )
                            AudioPlayerControlSlot(
                                painter = painterResource(R.drawable.ic_moon),
                                contentDescription = stringResource(R.string.cd_music_sleep_timer),
                                onClick = {},
                            )
                            AudioPlayerControlSlot(
                                painter = painterResource(R.drawable.ic_playlist),
                                contentDescription = stringResource(R.string.player_up_next),
                                onClick = {},
                            )
                        },
                        overlays = {},
                    )
                }
            }
        }

        val pauseDesc = context.getString(R.string.cd_pause)
        val rewindDesc = context.getString(R.string.cd_rewind_seconds_fmt, 10)
        val forwardDesc = context.getString(R.string.cd_forward_seconds_fmt, 30)
        val minimizeDesc = context.getString(R.string.cd_abs_minimize)
        val castDesc = context.getString(R.string.cd_cast)
        val moreDesc = context.getString(R.string.cd_music_more_options)
        val chaptersDesc = context.getString(R.string.cd_abs_chapters)
        val sleepDesc = context.getString(R.string.cd_music_sleep_timer)

        // 1. Play/Pause receives initial TV focus and shows bright outset ring around white button.
        val pauseNode = composeTestRule.onNodeWithContentDescription(pauseDesc)
        pauseNode.assertIsFocused()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val pauseBounds = pauseNode.rectBounds()
        val outsetMinPx = with(composeTestRule.density) { 7.dp.toPx().roundToInt() }
        val outsetMaxPx = with(composeTestRule.density) { 11.dp.toPx().roundToInt() }
        val focusedPlayRingRed =
            maxRedOutsideTopEdge(hostView, pauseBounds, outsetMinPx, outsetMaxPx)
        assertTrue(
            "Expected bright outset focus ring around Play/Pause (> 150), got $focusedPlayRingRed",
            focusedPlayRingRed > 150,
        )

        // 2. D-pad Right moves to Skip Forward and renders bright focus outline.
        pauseNode.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val forwardNode = composeTestRule.onNodeWithContentDescription(forwardDesc)
        forwardNode.assertIsFocused()
        assertTrue(
            "Expected outset ring to clear when Play/Pause loses focus",
            maxRedOutsideTopEdge(hostView, pauseBounds, outsetMinPx, outsetMaxPx) < 40,
        )
        assertTrue(
            "Expected Skip Forward focus outline",
            maxRedOutsideTopEdge(
                hostView,
                forwardNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        // 3. D-pad Left twice moves to Skip Backward and renders bright focus outline.
        forwardNode.performKeyInput {
            pressKey(Key.DirectionLeft)
            pressKey(Key.DirectionLeft)
        }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val rewindNode = composeTestRule.onNodeWithContentDescription(rewindDesc)
        rewindNode.assertIsFocused()
        assertTrue(
            "Expected Skip Backward focus outline",
            maxRedOutsideTopEdge(
                hostView,
                rewindNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        // 4. Measure unfocused SeekBar dot, then move Up to SeekBar and verify dot grows & ring
        // shows.
        val seekBarNode =
            composeTestRule.onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
            )
        val dotNode =
            composeTestRule.onNodeWithTag(TRANSPORT_SEEK_BAR_DOT_TEST_TAG, useUnmergedTree = true)
        val unfocusedDotBounds = dotNode.getBoundsInRoot()
        val unfocusedDotCenterX =
            (unfocusedDotBounds.left.value + unfocusedDotBounds.right.value) / 2f
        assertEquals(10f, unfocusedDotBounds.right.value - unfocusedDotBounds.left.value, 1.5f)

        rewindNode.performKeyInput { pressKey(Key.DirectionUp) }
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.waitForIdle()
        seekBarNode.assertIsFocused()
        val focusedDotBounds = dotNode.getBoundsInRoot()
        val focusedDotCenterX = (focusedDotBounds.left.value + focusedDotBounds.right.value) / 2f
        assertEquals(18f, focusedDotBounds.right.value - focusedDotBounds.left.value, 1.5f)
        assertEquals(unfocusedDotCenterX, focusedDotCenterX, 0.5f)
        composeTestRule
            .onNodeWithTag(TRANSPORT_SEEK_BAR_FOCUS_RING_TEST_TAG, useUnmergedTree = true)
            .assertExists()

        // 5. Move Up from SeekBar to top row and verify visible focus highlight.
        seekBarNode.performKeyInput { pressKey(Key.DirectionUp) }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val topFocusedNode =
            composeTestRule.onNode(
                (hasContentDescription(minimizeDesc) or
                    hasContentDescription(castDesc) or
                    hasContentDescription(moreDesc)) and isFocused(),
            )
        topFocusedNode.assertExists()
        assertTrue(
            "Expected top row button focus outline",
            maxRedOutsideTopEdge(
                hostView,
                topFocusedNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        // 6. Focus bottom action pill ("1.5x") and icon slots ("Chapters", "Sleep timer").
        val speedPillNode = composeTestRule.onNode(hasText("1.5x") and hasClickAction())
        speedPillNode.performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        speedPillNode.assertIsFocused()
        assertTrue(
            "Expected unclipped focus outline on 1.5x speed pill",
            maxRedOutsideTopEdge(
                hostView,
                speedPillNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        speedPillNode.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val chaptersNode = composeTestRule.onNodeWithContentDescription(chaptersDesc)
        chaptersNode.assertIsFocused()
        assertTrue(
            "Expected Chapters action slot focus outline",
            maxRedOutsideTopEdge(
                hostView,
                chaptersNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        chaptersNode.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val sleepNode = composeTestRule.onNodeWithContentDescription(sleepDesc)
        sleepNode.assertIsFocused()
        assertTrue(
            "Expected Sleep timer action slot focus outline",
            maxRedOutsideTopEdge(
                hostView,
                sleepNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `PlaybackSpeedSelector focuses active chip and highlights slider and stepper buttons`() {
        lateinit var dialogView: View
        var minRingOffsetPx = 0
        var maxRingOffsetPx = 0

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                minRingOffsetPx = with(LocalDensity.current) { 1.dp.toPx().roundToInt() }
                maxRingOffsetPx = with(LocalDensity.current) { 10.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    PlaybackSpeedSelector(
                        currentSpeed = 2.5f,
                        onSpeedSelected = {},
                        onDismiss = {},
                    )
                }
            }
        }

        // Wait for the ModalBottomSheet dialog to compose and settle focus.
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        val activeChip = composeTestRule.onNode(hasText("2.5") and hasClickAction())
        activeChip.assertIsFocused()

        // Navigate Up to the speed slider/steppers.
        activeChip.performKeyInput { pressKey(Key.DirectionUp) }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val sliderOrStepperFocused =
            composeTestRule.onNode(
                (SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo) or
                    hasContentDescription(
                        context.getString(R.string.cd_abs_previous_preset),
                    ) or
                    hasContentDescription(context.getString(R.string.cd_abs_next_preset))) and
                    isFocused(),
            )
        sliderOrStepperFocused.assertExists()

        val decNode =
            composeTestRule.onNodeWithContentDescription(
                context.getString(R.string.cd_abs_previous_preset),
            )
        decNode.performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        decNode.assertIsFocused()

        // Also check pixel highlight via LocalView inside a sheet-free focusable verification
        // (ModalBottomSheet hosts a separate Dialog window, so verify Dialog root via View tree).
        val dialogRoot = findDialogComposeView()
        assertNotNull("Expected ModalBottomSheet Dialog ComposeView", dialogRoot)
        dialogView = dialogRoot!!
        assertTrue(
            "Expected focus outline on speed stepper",
            maxRedOutsideTopEdge(
                dialogView,
                decNode.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `ChapterSelector focuses current chapter including deep index and renders unclipped focus border`() {
        val chapters =
            (0 until 30).map { index ->
                BookChapter(
                    id = index,
                    start = index * 300.0,
                    end = (index + 1) * 300.0,
                    title = if (index == 20) "Chapter Twenty" else "Chapter ${index + 1}",
                )
            }
        var minRingOffsetPx = 0
        var maxRingOffsetPx = 0

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                minRingOffsetPx = with(LocalDensity.current) { 1.dp.toPx().roundToInt() }
                maxRingOffsetPx = with(LocalDensity.current) { 10.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    ChapterSelector(
                        chapters = chapters,
                        currentChapterIndex = 20,
                        onChapterSelected = {},
                        onDismiss = {},
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        val currentRow = composeTestRule.onNode(hasText("Chapter Twenty") and hasClickAction())
        currentRow.assertIsFocused()

        val dialogRoot = findDialogComposeView()
        assertNotNull("Expected ModalBottomSheet Dialog ComposeView", dialogRoot)
        assertTrue(
            "Expected unclipped focus outline on ChapterRow",
            maxRedOutsideLeftEdge(
                dialogRoot!!,
                currentRow.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        currentRow.performKeyInput { pressKey(Key.DirectionDown) }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasText("Chapter 22") and hasClickAction()).assertIsFocused()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `SleepTimerDialog separates ChapterTimerRow label from stepper buttons and highlights TimerTile`() {
        var minRingOffsetPx = 0
        var maxRingOffsetPx = 0

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                minRingOffsetPx = with(LocalDensity.current) { 1.dp.toPx().roundToInt() }
                maxRingOffsetPx = with(LocalDensity.current) { 10.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    SleepTimerDialog(
                        currentTimerEndTime = null,
                        onTimerSelected = {},
                        onCancelTimer = {},
                        onDismiss = {},
                        chapterCount = 4,
                        currentChapterIndex = 0,
                        isPodcast = false,
                        chapterTargetRemainingSeconds = { 420.0 },
                        onChapterTimerSelected = {},
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        val endOfChapterLabel = context.getString(R.string.abs_sleep_timer_end_of_chapter)
        val chapterRowNode = composeTestRule.onNode(hasText(endOfChapterLabel) and hasClickAction())
        chapterRowNode.assertIsFocused()

        // Pressing Right moves focus from the selectable label to the enabled '+' sibling button.
        chapterRowNode.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.waitForIdle()
        chapterRowNode.assertIsNotFocused()
        composeTestRule.onNode(isFocused()).assertExists()

        // Pressing Down moves into the duration TimerTile grid.
        composeTestRule.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        val focusedTile = composeTestRule.onNode(isFocused())
        focusedTile.assertExists()

        val dialogRoot = findDialogComposeView()
        assertNotNull("Expected ModalBottomSheet Dialog ComposeView", dialogRoot)
        assertTrue(
            "Expected focus outline on SleepTimer tile",
            maxRedOutsideTopEdge(
                dialogRoot!!,
                focusedTile.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )
    }

    @Test
    fun `SleepTimerDialog focuses active stop button or first TimerTile when chapters are absent`() {
        var showActive by mutableStateOf(true)

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    if (showActive) {
                        SleepTimerDialog(
                            currentTimerEndTime = System.currentTimeMillis() + 600_000L,
                            onTimerSelected = {},
                            onCancelTimer = {},
                            onDismiss = {},
                            chapterCount = 0,
                            currentChapterIndex = -1,
                            isPodcast = false,
                            chapterTargetRemainingSeconds = { null },
                            onChapterTimerSelected = {},
                        )
                    } else {
                        SleepTimerDialog(
                            currentTimerEndTime = null,
                            onTimerSelected = {},
                            onCancelTimer = {},
                            onDismiss = {},
                            chapterCount = 0,
                            currentChapterIndex = -1,
                            isPodcast = false,
                            chapterTargetRemainingSeconds = { null },
                            onChapterTimerSelected = {},
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        val stopLabel = context.getString(R.string.abs_sleep_timer_stop)
        composeTestRule.onNode(hasText(stopLabel) and hasClickAction()).assertIsFocused()

        showActive = false
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        // First option in timerOptions grid receives focus when neither active timer nor chapter
        // row exists.
        composeTestRule.onNode(hasText("5") and hasClickAction()).assertIsFocused()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `ContinueListeningQueueSheet highlights Clear button and queue rows`() {
        var minRingOffsetPx = 0
        var maxRingOffsetPx = 0
        val upcoming =
            listOf(
                ContinueListeningQueueItem.PodcastEpisode(
                    track = TestMediaFixtures.testTrack(name = "Next Episode"),
                ),
            )

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                minRingOffsetPx = with(LocalDensity.current) { 1.dp.toPx().roundToInt() }
                maxRingOffsetPx = with(LocalDensity.current) { 10.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    ContinueListeningQueueSheet(
                        nowPlayingTitle = "Current Episode",
                        nowPlayingSubtitle = "Podcast Show",
                        nowPlayingCoverUrl = null,
                        upcomingItems = upcoming,
                        onItemClick = {},
                        onMoveItem = { _, _ -> },
                        onRemoveItem = {},
                        onClear = {},
                        onDismiss = {},
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        val nowPlayingRow = composeTestRule.onNode(hasText("Current Episode") and hasClickAction())
        nowPlayingRow.assertIsFocused()

        val dialogRoot = findDialogComposeView()
        assertNotNull("Expected ModalBottomSheet Dialog ComposeView", dialogRoot)
        assertTrue(
            "Expected focus outline on ContinueListeningQueueRow (previously indication=null)",
            maxRedOutsideTopEdge(
                dialogRoot!!,
                nowPlayingRow.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        nowPlayingRow.performKeyInput { pressKey(Key.DirectionUp) }
        composeTestRule.waitForIdle()
        val clearBtn =
            composeTestRule.onNode(
                hasText(context.getString(R.string.music_filter_clear)) and hasClickAction(),
            )
        clearBtn.assertIsFocused()
        assertTrue(
            "Expected focus outline on Clear button",
            maxRedOutsideTopEdge(
                dialogRoot,
                clearBtn.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )
    }

    @Test
    fun `PlayerMoreSheet and EqualizerBottomSheet support TV focus on rows, switches, chips, and sliders`() {
        var sheet by mutableStateOf("more")

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    when (sheet) {
                        "more" ->
                            PlayerMoreSheet(onDismiss = {}) {
                                PlayerMoreSectionHeader("Controls")
                                PlayerMoreRow(
                                    painter = painterResource(R.drawable.ic_rewind_backward_10),
                                    title = "Skip back",
                                    value = "10s",
                                    onClick = {},
                                )
                                PlayerMoreRow(
                                    painter = painterResource(R.drawable.ic_rewind_forward_30),
                                    title = "Skip forward",
                                    value = "30s",
                                    onClick = {},
                                )
                            }
                        "eq" ->
                            EqualizerBottomSheet(
                                state = EqualizerState(isEnabled = true),
                                onEnabled = {},
                                onPresetSelected = {},
                                onBandChanged = { _, _ -> },
                                onVolumeBoostChanged = {},
                                onDismiss = {},
                                skipSilenceEnabled = false,
                                onSkipSilenceToggle = {},
                            )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val skipBack = composeTestRule.onNode(hasText("Skip back") and hasClickAction())
        skipBack.performSemanticsAction(SemanticsActions.RequestFocus)
        skipBack.assertIsFocused()
        skipBack.performKeyInput { pressKey(Key.DirectionDown) }
        composeTestRule.onNode(hasText("Skip forward") and hasClickAction()).assertIsFocused()

        sheet = "eq"
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        // EqualizerBottomSheet focuses the primary EQ enable toggle initially on TV.
        composeTestRule.onNode(isToggleable() and isFocused()).assertExists()

        val voiceBoostChip = composeTestRule.onNode(hasText("Voice Boost") and hasClickAction())
        voiceBoostChip.performSemanticsAction(SemanticsActions.RequestFocus)
        voiceBoostChip.assertIsFocused()
        voiceBoostChip.performKeyInput { pressKey(Key.DirectionUp) }
        composeTestRule.onNode(isFocused()).assertExists()
    }

    @OptIn(ExperimentalSharedTransitionApi::class)
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `AudioMiniPlayer highlights surface and transport buttons on TV`() {
        lateinit var hostView: View
        var minRingOffsetPx = 0
        var maxRingOffsetPx = 0

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                hostView = LocalView.current
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                minRingOffsetPx = with(LocalDensity.current) { 1.dp.toPx().roundToInt() }
                maxRingOffsetPx = with(LocalDensity.current) { 10.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
                        SharedTransitionLayout {
                            AnimatedVisibility(visible = true) {
                                AudioMiniPlayer(
                                    state =
                                        AudioMiniPlayerState.Abs(
                                            title = "Episode 1",
                                            author = "Podcast Show",
                                            currentChapter = null,
                                            coverUrl = null,
                                            coverImageUrl = null,
                                            isPlaying = true,
                                            isBuffering = false,
                                            seekBackStep = SeekStep.TEN,
                                            seekForwardStep = SeekStep.THIRTY,
                                        ),
                                    progress = { 0.4f },
                                    animatedVisibilityScope = this,
                                    onPlayPauseClick = {},
                                    onBackward = {},
                                    onForward = {},
                                    onCloseClick = {},
                                    onClick = {},
                                    modifier = Modifier.testTag("mini_player"),
                                )
                            }
                        }
                    }
                }
            }
        }

        val rewindDesc = context.getString(R.string.cd_rewind_seconds_fmt, 10)
        val pauseDesc = context.getString(R.string.cd_pause)
        val forwardDesc = context.getString(R.string.cd_forward_seconds_fmt, 30)

        composeTestRule.waitForIdle()
        val miniPlayerSurface = composeTestRule.onNode(hasText("Episode 1") and hasClickAction())
        miniPlayerSurface.performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        miniPlayerSurface.assertIsFocused()
        assertTrue(
            "Expected focus outline on AudioMiniPlayer surface",
            maxRedOutsideTopEdge(
                hostView,
                miniPlayerSurface.rectBounds(),
                minRingOffsetPx,
                maxRingOffsetPx,
            ) > 150,
        )

        val buttonMinRingOffsetPx = with(composeTestRule.density) { 3.dp.toPx().roundToInt() }
        val buttonMaxRingOffsetPx = with(composeTestRule.density) { 8.dp.toPx().roundToInt() }
        listOf(rewindDesc, pauseDesc, forwardDesc).forEach { desc ->
            val btn = composeTestRule.onNodeWithContentDescription(desc)
            val unfocusedRed =
                maxRedOutsideTopEdge(
                    hostView,
                    btn.rectBounds(),
                    buttonMinRingOffsetPx,
                    buttonMaxRingOffsetPx,
                )
            assertTrue(
                "Expected unfocused top band to stay dark (< 90), got $unfocusedRed",
                unfocusedRed < 90,
            )
            btn.performSemanticsAction(SemanticsActions.RequestFocus)
            composeTestRule.mainClock.advanceTimeBy(400)
            composeTestRule.waitForIdle()
            btn.assertIsFocused()
            val focusedRed =
                maxRedOutsideTopEdge(
                    hostView,
                    btn.rectBounds(),
                    buttonMinRingOffsetPx,
                    buttonMaxRingOffsetPx,
                )
            assertTrue(
                "Expected focus outline on AudioMiniPlayer button $desc (> 150), got $focusedRed",
                focusedRed > 150,
            )
        }
    }

    private fun findDialogComposeView(): View? {
        return runCatching {
            (composeTestRule.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view
        }
            .getOrNull() ?: WindowInspector.getGlobalWindowViews().lastOrNull()
    }
}
