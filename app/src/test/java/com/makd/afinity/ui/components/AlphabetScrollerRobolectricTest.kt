package com.makd.afinity.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.makd.afinity.ui.theme.AFinityTheme
import com.makd.afinity.ui.theme.focusOutline
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AlphabetScrollerRobolectricTest {

    private val touchModeResetRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
                try {
                    base.evaluate()
                } finally {
                    InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
                }
            }
        }
    }

    val composeTestRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(touchModeResetRule).around(composeTestRule)

    @Test
    fun `resolveAlphabetLetterStyle resolves distinct styles for focus and selection`() {
        val scheme = darkColorScheme()

        val unfocusedUnselected =
            resolveAlphabetLetterStyle(
                isSelected = false,
                isFocused = false,
                showFocusHighlight = true,
                colorScheme = scheme,
            )
        assertEquals(Color.Transparent, unfocusedUnselected.containerColor)
        assertEquals(scheme.onSurfaceVariant, unfocusedUnselected.contentColor)
        assertEquals(FontWeight.Medium, unfocusedUnselected.fontWeight)

        val unfocusedSelected =
            resolveAlphabetLetterStyle(
                isSelected = true,
                isFocused = false,
                showFocusHighlight = true,
                colorScheme = scheme,
            )
        assertEquals(scheme.primary.copy(alpha = 0.16f), unfocusedSelected.containerColor)
        assertEquals(scheme.primary, unfocusedSelected.contentColor)
        assertEquals(FontWeight.Bold, unfocusedSelected.fontWeight)

        val focusedUnselected =
            resolveAlphabetLetterStyle(
                isSelected = false,
                isFocused = true,
                showFocusHighlight = true,
                colorScheme = scheme,
            )
        assertEquals(scheme.surfaceContainerHighest, focusedUnselected.containerColor)
        assertEquals(scheme.onSurface, focusedUnselected.contentColor)
        assertEquals(FontWeight.Bold, focusedUnselected.fontWeight)

        val focusedSelected =
            resolveAlphabetLetterStyle(
                isSelected = true,
                isFocused = true,
                showFocusHighlight = true,
                colorScheme = scheme,
            )
        assertEquals(scheme.primary, focusedSelected.containerColor)
        assertEquals(scheme.onPrimary, focusedSelected.contentColor)
        assertEquals(FontWeight.Bold, focusedSelected.fontWeight)

        // When focus highlight is suppressed (touch mode on non-TV), focus does not change style.
        assertEquals(
            unfocusedUnselected,
            resolveAlphabetLetterStyle(
                isSelected = false,
                isFocused = true,
                showFocusHighlight = false,
                colorScheme = scheme,
            ),
        )
        assertEquals(
            unfocusedSelected,
            resolveAlphabetLetterStyle(
                isSelected = true,
                isFocused = true,
                showFocusHighlight = false,
                colorScheme = scheme,
            ),
        )
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `TV D-pad navigates into AlphabetScroller, moves down, selects letter, and returns left`() {
        lateinit var inputModeManager: InputModeManager
        val selectedLetters = mutableListOf<String>()

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                inputModeManager = LocalInputModeManager.current
                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier.weight(1f)
                                    .size(160.dp)
                                    .testTag("left_grid_card")
                                    .focusOutline(RoundedCornerShape(12.dp))
                                    .clickable(onClick = {}),
                        ) {
                            Text("Movie Card")
                        }
                        Box(
                            modifier = Modifier.fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AlphabetScroller(
                                selectedLetter = null,
                                onLetterSelected = { selectedLetters.add(it) },
                                modifier = Modifier.testTag("alphabet_scroller"),
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        composeTestRule.waitForIdle()

        val leftCard = composeTestRule.onNodeWithTag("left_grid_card")
        leftCard.performSemanticsAction(SemanticsActions.RequestFocus)
        leftCard.assertIsFocused()

        leftCard.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.waitForIdle()

        val focusedMatcher =
            SemanticsMatcher.expectValue(SemanticsProperties.Focused, true) and hasClickAction()
        val scrollerNode = composeTestRule.onNodeWithTag("alphabet_scroller")
        scrollerNode.assertExists()

        val letters = listOf("#") + ('A'..'Z').map { it.toString() }
        val firstFocusedLetter = letters.firstOrNull { letter ->
            runCatching {
                composeTestRule.onNode(hasText(letter) and focusedMatcher).assertIsFocused()
            }
                .isSuccess
        }
        assertTrue(
            "Expected a letter in AlphabetScroller to receive focus on DirectionRight",
            firstFocusedLetter != null,
        )

        val firstLetterIndex = letters.indexOf(firstFocusedLetter!!)
        val expectedNextLetter = letters[(firstLetterIndex + 1).coerceAtMost(letters.lastIndex)]
        val firstLetterNode = composeTestRule.onNodeWithText(firstFocusedLetter)
        firstLetterNode.performKeyInput { pressKey(Key.DirectionDown) }
        composeTestRule.waitForIdle()

        val nextLetterNode = composeTestRule.onNodeWithText(expectedNextLetter)
        nextLetterNode.assertIsFocused()

        nextLetterNode.performKeyInput { pressKey(Key.DirectionCenter) }
        composeTestRule.waitForIdle()
        assertEquals(listOf(expectedNextLetter), selectedLetters)

        nextLetterNode.performKeyInput { pressKey(Key.DirectionLeft) }
        composeTestRule.waitForIdle()
        leftCard.assertIsFocused()
        nextLetterNode.assertIsNotFocused()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w960dp-h540dp")
    fun `TV AlphabetScroller draws unclipped white focus outline and distinguishes selected state`() {
        lateinit var hostView: View
        lateinit var inputModeManager: InputModeManager
        var selectedLetter by mutableStateOf<String?>(null)
        var bandMarginPx = 0
        var insideEdgeOffsetPx = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                inputModeManager = LocalInputModeManager.current
                val density = LocalDensity.current
                bandMarginPx = with(density) { 4.dp.toPx().roundToInt() }
                insideEdgeOffsetPx = with(density) { 5.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(
                        modifier = Modifier.fillMaxSize().clipToBounds().background(Color.Black),
                    ) {
                        Box(
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AlphabetScroller(
                                selectedLetter = selectedLetter,
                                onLetterSelected = { selectedLetter = it },
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        composeTestRule.waitForIdle()

        fun assertAllFourBordersHighlighted(bitmap: Bitmap, bounds: Rect, label: String) {
            val centerX = bounds.center.x.roundToInt()
            val centerY = bounds.center.y.roundToInt()
            val topPixels =
                countBrightWhitePixelsInRange(
                    bitmap,
                    (centerX - 2)..(centerX + 2),
                    (bounds.top.roundToInt() - bandMarginPx)..(bounds.top.roundToInt() +
                            bandMarginPx),
                )
            val bottomPixels =
                countBrightWhitePixelsInRange(
                    bitmap,
                    (centerX - 2)..(centerX + 2),
                    (bounds.bottom.roundToInt() - bandMarginPx)..(bounds.bottom.roundToInt() +
                            bandMarginPx),
                )
            val leftPixels =
                countBrightWhitePixelsInRange(
                    bitmap,
                    (bounds.left.roundToInt() - bandMarginPx)..(bounds.left.roundToInt() +
                            bandMarginPx),
                    (centerY - 2)..(centerY + 2),
                )
            val rightPixels =
                countBrightWhitePixelsInRange(
                    bitmap,
                    (bounds.right.roundToInt() - bandMarginPx)..(bounds.right.roundToInt() +
                            bandMarginPx),
                    (centerY - 2)..(centerY + 2),
                )
            assertTrue("Expected top border pixels on $label, got $topPixels", topPixels > 0)
            assertTrue(
                "Expected bottom border pixels on $label, got $bottomPixels",
                bottomPixels > 0,
            )
            assertTrue("Expected left border pixels on $label, got $leftPixels", leftPixels > 0)
            assertTrue("Expected right border pixels on $label, got $rightPixels", rightPixels > 0)
        }

        fun assertNoOuterBorderHighlight(bitmap: Bitmap, bounds: Rect, label: String) {
            val centerX = bounds.center.x.roundToInt()
            val outsideTopY = (bounds.top.roundToInt() - bandMarginPx).coerceAtLeast(0)
            val outsideRightX =
                (bounds.right.roundToInt() + bandMarginPx).coerceAtMost(bitmap.width - 1)
            val centerY = bounds.center.y.roundToInt()
            val topCount =
                countBrightWhitePixelsInRange(
                    bitmap,
                    (centerX - 2)..(centerX + 2),
                    outsideTopY..outsideTopY,
                )
            val rightCount =
                countBrightWhitePixelsInRange(
                    bitmap,
                    outsideRightX..outsideRightX,
                    (centerY - 2)..(centerY + 2),
                )
            assertEquals("Expected no top highlight on unfocused $label", 0, topCount)
            assertEquals("Expected no right highlight on unfocused $label", 0, rightCount)
        }

        val hashNode = composeTestRule.onNodeWithText("#")
        val aNode = composeTestRule.onNodeWithText("A")
        val cNode = composeTestRule.onNodeWithText("C")
        val hashBounds = hashNode.fetchSemanticsNode().boundsInRoot
        val aBounds = aNode.fetchSemanticsNode().boundsInRoot
        val cBounds = cNode.fetchSemanticsNode().boundsInRoot

        // Focus top-most '#' flush against top and right edges.
        hashNode.performSemanticsAction(SemanticsActions.RequestFocus)
        hashNode.assertIsFocused()

        val hashFocusedBitmap = captureHostBitmap(hostView)
        try {
            assertAllFourBordersHighlighted(hashFocusedBitmap, hashBounds, "#")
            assertNoOuterBorderHighlight(hashFocusedBitmap, cBounds, "C")
        } finally {
            hashFocusedBitmap.recycle()
        }

        // Move focus to 'A' and verify highlight moves from '#' to 'A'.
        aNode.performSemanticsAction(SemanticsActions.RequestFocus)
        aNode.assertIsFocused()
        hashNode.assertIsNotFocused()

        val aFocusedUnselectedBitmap = captureHostBitmap(hostView)
        val focusedUnselectedFillPixel: Int
        try {
            assertAllFourBordersHighlighted(aFocusedUnselectedBitmap, aBounds, "A")
            assertNoOuterBorderHighlight(aFocusedUnselectedBitmap, hashBounds, "#")
            val interiorX =
                (aBounds.left.roundToInt() + insideEdgeOffsetPx).coerceIn(
                    0,
                    aFocusedUnselectedBitmap.width - 1,
                )
            val interiorY =
                aBounds.center.y.roundToInt().coerceIn(0, aFocusedUnselectedBitmap.height - 1)
            focusedUnselectedFillPixel = aFocusedUnselectedBitmap.getPixel(interiorX, interiorY)
        } finally {
            aFocusedUnselectedBitmap.recycle()
        }

        // Select 'A' while 'A' remains focused and verify interior pill fill visibly changes.
        selectedLetter = "A"
        composeTestRule.waitForIdle()
        val aFocusedSelectedBitmap = captureHostBitmap(hostView)
        try {
            assertAllFourBordersHighlighted(aFocusedSelectedBitmap, aBounds, "selected A")
            val interiorX =
                (aBounds.left.roundToInt() + insideEdgeOffsetPx).coerceIn(
                    0,
                    aFocusedSelectedBitmap.width - 1,
                )
            val interiorY =
                aBounds.center.y.roundToInt().coerceIn(0, aFocusedSelectedBitmap.height - 1)
            val focusedSelectedFillPixel = aFocusedSelectedBitmap.getPixel(interiorX, interiorY)
            assertNotEquals(
                "Expected focused+selected container fill to differ from focused+unselected",
                focusedUnselectedFillPixel,
                focusedSelectedFillPixel,
            )
        } finally {
            aFocusedSelectedBitmap.recycle()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w411dp-h915dp")
    fun `phone touch mode suppresses focus outline while keyboard mode renders highlight cleanly`() {
        lateinit var hostView: View
        lateinit var inputModeManager: InputModeManager
        val selectedLetters = mutableListOf<String>()
        var outsideOffsetPx = 0
        var bandMarginPx = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                inputModeManager = LocalInputModeManager.current
                val density = LocalDensity.current
                outsideOffsetPx = with(density) { 2.dp.toPx().roundToInt() }
                bandMarginPx = with(density) { 4.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides false) {
                    Box(
                        modifier = Modifier.fillMaxSize().clipToBounds().background(Color.Black),
                    ) {
                        Box(
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AlphabetScroller(
                                selectedLetter = null,
                                onLetterSelected = { selectedLetters.add(it) },
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(InputMode.Touch, inputModeManager.inputMode)

        val aNode = composeTestRule.onNodeWithText("A")
        val aBounds = aNode.fetchSemanticsNode().boundsInRoot
        aNode.performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("A"), selectedLetters)
        aNode.assertIsNotFocused()

        val touchBitmap = captureHostBitmap(hostView)
        try {
            val topY = (aBounds.top.roundToInt() - outsideOffsetPx).coerceAtLeast(0)
            val centerX = aBounds.center.x.roundToInt().coerceIn(0, touchBitmap.width - 1)
            val pixel = touchBitmap.getPixel(centerX, topY)
            assertEquals(Color.Black.toArgb(), pixel)
        } finally {
            touchBitmap.recycle()
        }

        // Switching to keyboard mode on non-TV renders the focus highlight inside the 32dp rail.
        composeTestRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        composeTestRule.waitForIdle()
        aNode.performSemanticsAction(SemanticsActions.RequestFocus)
        aNode.assertIsFocused()

        val keyboardBitmap = captureHostBitmap(hostView)
        try {
            val centerX = aBounds.center.x.roundToInt()
            val brightTopPixels =
                countBrightWhitePixelsInRange(
                    keyboardBitmap,
                    (centerX - 2)..(centerX + 2),
                    (aBounds.top.roundToInt() - bandMarginPx)..(aBounds.top.roundToInt() +
                            bandMarginPx),
                )
            assertTrue(
                "Expected visible focus highlight in keyboard mode on non-TV, got $brightTopPixels",
                brightTopPixels > 0,
            )
        } finally {
            keyboardBitmap.recycle()
        }
    }

    private fun captureHostBitmap(hostView: View): Bitmap {
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        val bitmap =
            Bitmap.createBitmap(
                hostView.width.coerceAtLeast(1),
                hostView.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
        composeTestRule.runOnIdle { hostView.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun countBrightWhitePixelsInRange(
        bitmap: Bitmap,
        xRange: IntRange,
        yRange: IntRange,
    ): Int {
        var count = 0
        for (x in xRange) {
            val cx = x.coerceIn(0, bitmap.width - 1)
            for (y in yRange) {
                val cy = y.coerceIn(0, bitmap.height - 1)
                val pixel = bitmap.getPixel(cx, cy)
                val r = android.graphics.Color.red(pixel)
                val g = android.graphics.Color.green(pixel)
                val b = android.graphics.Color.blue(pixel)
                if (r > 180 && g > 180 && b > 180) {
                    count++
                }
            }
        }
        return count
    }
}
