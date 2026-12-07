package com.makd.afinity.ui.theme

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.utils.LocalIsTelevision
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class FocusIndicationRobolectricTest {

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
    fun `AFinityTheme provides FocusScaleIndication via LocalIndication`() {
        var isFocusScaleIndication = false

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                isFocusScaleIndication = LocalIndication.current is FocusScaleIndication
                Box(
                    modifier =
                        Modifier.size(80.dp).testTag("clickable_box").clickable(onClick = {}),
                ) {
                    Text("Item")
                }
            }
        }

        assertTrue(isFocusScaleIndication)
        composeTestRule
            .onNodeWithTag("clickable_box")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("clickable_box").assertIsFocused()
    }

    @Test
    fun `resolveFocusScale adapts to small buttons, medium cards, wide controls, and explicit overrides`() {
        assertEquals(1.14f, resolveFocusScale(widthDp = 48f, heightDp = 48f), 0.001f)
        assertEquals(1.14f, resolveFocusScale(widthDp = 64f, heightDp = 64f), 0.001f)
        assertEquals(1.06f, resolveFocusScale(widthDp = 140f, heightDp = 210f), 0.001f)
        assertEquals(1.03f, resolveFocusScale(widthDp = 320f, heightDp = 56f), 0.001f)
        assertEquals(
            1.09f,
            resolveFocusScale(widthDp = 140f, heightDp = 210f, explicitScale = 1.09f),
            0.001f,
        )
        assertEquals(
            1f,
            resolveFocusScale(widthDp = 48f, heightDp = 48f, explicitScale = 0.9f),
            0.001f,
        )
    }

    @Test
    fun `focusOutline supports Material Card, combinedClickable, and indication-null clickable`() {
        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                Column {
                    Card(
                        onClick = {},
                        modifier =
                            Modifier.size(120.dp)
                                .testTag("focus_card")
                                .focusOutline(RoundedCornerShape(12.dp)),
                    ) {
                        Text("Card")
                    }

                    Box(
                        modifier =
                            Modifier.size(100.dp)
                                .testTag("combined_box")
                                .focusOutline(RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = {}, onLongClick = {}),
                    ) {
                        Text("Combined")
                    }

                    Box(
                        modifier =
                            Modifier.size(80.dp)
                                .testTag("no_indication_box")
                                .focusOutline(
                                    shape = RoundedCornerShape(8.dp),
                                    strokeWidth = 4.dp,
                                    color = Color.Cyan,
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {},
                                ),
                    ) {
                        Text("Header")
                    }
                }
            }
        }

        composeTestRule
            .onNodeWithTag("focus_card")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("focus_card").assertIsFocused()

        composeTestRule
            .onNodeWithTag("combined_box")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("combined_box").assertIsFocused()

        composeTestRule
            .onNodeWithTag("no_indication_box")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("no_indication_box").assertIsFocused()
    }

    @Test
    fun `CardRow with focusRestorer renders items and accepts focus`() {
        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                CardRow {
                    items(3) { index ->
                        Card(
                            onClick = {},
                            modifier =
                                Modifier.size(100.dp).testTag("row_item_$index").focusOutline(),
                        ) {
                            Text("Item $index")
                        }
                    }
                }
            }
        }

        composeTestRule
            .onNodeWithTag("row_item_1")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("row_item_1").assertIsFocused()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `focus highlights are suppressed in touch mode on non-TV and shown on keyboard or TV`() {
        lateinit var hostView: View
        lateinit var inputModeManager: InputModeManager
        var isTv by mutableStateOf(false)
        var outlineBounds: Rect? = null
        var indicationBounds: Rect? = null
        var outsideInsetPx = 0
        val blackArgb = Color.Black.toArgb()

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                inputModeManager = LocalInputModeManager.current
                outsideInsetPx = with(LocalDensity.current) { 2.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides isTv) {
                    Row(
                        modifier = Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.size(48.dp)
                                    .testTag("forced_outline_btn")
                                    .onGloballyPositioned { outlineBounds = it.boundsInRoot() }
                                    .focusProperties { canFocus = true }
                                    .focusOutline(CircleShape)
                                    .clickable(onClick = {}),
                        ) {
                            Text("Outline")
                        }
                        Box(
                            modifier =
                                Modifier.size(48.dp)
                                    .testTag("forced_indication_btn")
                                    .onGloballyPositioned { indicationBounds = it.boundsInRoot() }
                                    .focusProperties { canFocus = true }
                                    .clickable(onClick = {}),
                        ) {
                            Text("Indication")
                        }
                    }
                }
            }
        }

        fun samplePixelOutsideTopEdge(bounds: Rect): Int {
            composeTestRule.waitForIdle()
            composeTestRule.mainClock.advanceTimeBy(500)
            var pixel = 0
            composeTestRule.runOnIdle {
                val bitmap =
                    Bitmap.createBitmap(
                        hostView.width.coerceAtLeast(1),
                        hostView.height.coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                try {
                    hostView.draw(Canvas(bitmap))
                    val x = bounds.center.x.roundToInt()
                    val y = (bounds.top - outsideInsetPx).roundToInt().coerceAtLeast(0)
                    pixel = bitmap.getPixel(x, y)
                } finally {
                    bitmap.recycle()
                }
            }
            return pixel
        }

        composeTestRule.waitForIdle()
        assertEquals(InputMode.Touch, inputModeManager.inputMode)
        val oBounds = outlineBounds
        val iBounds = indicationBounds
        assertNotNull(oBounds)
        assertNotNull(iBounds)

        // Touch mode on non-TV: focus is allowed by explicit override, but highlight must stay off.
        composeTestRule
            .onNodeWithTag("forced_outline_btn")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("forced_outline_btn").assertIsFocused()
        assertEquals(blackArgb, samplePixelOutsideTopEdge(oBounds!!))

        composeTestRule
            .onNodeWithTag("forced_indication_btn")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("forced_indication_btn").assertIsFocused()
        assertEquals(blackArgb, samplePixelOutsideTopEdge(iBounds!!))

        // TV mode in touch mode: highlight must render.
        isTv = true
        composeTestRule.waitForIdle()
        assertNotEquals(blackArgb, samplePixelOutsideTopEdge(iBounds))
        composeTestRule
            .onNodeWithTag("forced_outline_btn")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("forced_outline_btn").assertIsFocused()
        assertNotEquals(blackArgb, samplePixelOutsideTopEdge(oBounds))

        // Non-TV in keyboard mode: highlight must render.
        isTv = false
        composeTestRule.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        composeTestRule.waitForIdle()
        assertNotEquals(blackArgb, samplePixelOutsideTopEdge(oBounds))
        composeTestRule
            .onNodeWithTag("forced_indication_btn")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("forced_indication_btn").assertIsFocused()
        assertNotEquals(blackArgb, samplePixelOutsideTopEdge(iBounds))
    }

    @Test
    fun `resolveFocusPulseVisuals interpolates border alpha and glow alpha within bounds`() {
        val trough = resolveFocusPulseVisuals(0f)
        assertEquals(0.55f, trough.borderAlpha, 0.001f)
        assertEquals(0f, trough.glowAlpha, 0.001f)

        val mid = resolveFocusPulseVisuals(0.5f)
        assertEquals(0.775f, mid.borderAlpha, 0.001f)
        assertEquals(0.16f, mid.glowAlpha, 0.001f)

        val peak = resolveFocusPulseVisuals(1f)
        assertEquals(1f, peak.borderAlpha, 0.001f)
        assertEquals(0.32f, peak.glowAlpha, 0.001f)

        assertEquals(trough, resolveFocusPulseVisuals(-0.5f))
        assertEquals(peak, resolveFocusPulseVisuals(1.5f))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `focused TV card renders subtle translucent sheen and pulsing white outline`() {
        lateinit var hostView: View
        var cardBounds: Rect? = null
        var borderOffsetPx = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                borderOffsetPx = with(LocalDensity.current) { 1.5.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.size(100.dp)
                                    .testTag("tv_pulse_card")
                                    .onGloballyPositioned { cardBounds = it.boundsInRoot() }
                                    .background(Color.Black)
                                    .focusOutline(RoundedCornerShape(12.dp))
                                    .clickable(onClick = {}),
                        )
                    }
                }
            }
        }

        fun drawHostAndSample(x: Int, y: Int): Int {
            var pixel = 0
            composeTestRule.runOnIdle {
                val bitmap =
                    Bitmap.createBitmap(
                        hostView.width.coerceAtLeast(1),
                        hostView.height.coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                try {
                    hostView.draw(Canvas(bitmap))
                    pixel = bitmap.getPixel(x, y)
                } finally {
                    bitmap.recycle()
                }
            }
            return pixel
        }

        composeTestRule.waitForIdle()
        val bounds = cardBounds
        assertNotNull(bounds)

        composeTestRule
            .onNodeWithTag("tv_pulse_card")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("tv_pulse_card").assertIsFocused()
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        // Center sheen overlay should be subtly translucent (roughly 9% white over black, <
        // 45/255).
        val centerPixel =
            drawHostAndSample(bounds!!.center.x.roundToInt(), bounds.center.y.roundToInt())
        val centerRed = android.graphics.Color.red(centerPixel)
        assertTrue("Expected subtle sheen > 0, got $centerRed", centerRed > 0)
        assertTrue("Expected subtle sheen < 45, got $centerRed", centerRed < 45)

        val borderX = bounds.center.x.roundToInt()
        val borderY = (bounds.top - borderOffsetPx).roundToInt().coerceAtLeast(0)
        val peakBorderPixel = drawHostAndSample(borderX, borderY)
        val peakRed = android.graphics.Color.red(peakBorderPixel)
        assertTrue("Expected bright focused border, got $peakRed", peakRed > 180)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `drawFocusHighlight dims white border smoothly between peak and trough pulse`() {
        lateinit var hostView: View
        var cardBounds: Rect? = null
        var borderOffsetPx = 0
        var pulseState by mutableStateOf(1f)

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                borderOffsetPx = with(LocalDensity.current) { 1.5.dp.toPx().roundToInt() }

                Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                    Box(
                        modifier =
                            Modifier.size(100.dp)
                                .onGloballyPositioned { cardBounds = it.boundsInRoot() }
                                .background(Color.Black)
                                .drawWithContent {
                                    drawContent()
                                    drawFocusHighlight(
                                        shape = RoundedCornerShape(12.dp),
                                        strokeWidth = 3.dp,
                                        borderColor = Color.White,
                                        alpha = 1f,
                                        pulse = pulseState,
                                    )
                                },
                    )
                }
            }
        }

        fun sampleBorderRed(bounds: Rect): Int {
            composeTestRule.waitForIdle()
            var pixel = 0
            composeTestRule.runOnIdle {
                val bitmap =
                    Bitmap.createBitmap(
                        hostView.width.coerceAtLeast(1),
                        hostView.height.coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888,
                    )
                try {
                    hostView.draw(Canvas(bitmap))
                    val x = bounds.center.x.roundToInt()
                    val y = (bounds.top + borderOffsetPx).roundToInt().coerceAtLeast(0)
                    pixel = bitmap.getPixel(x, y)
                } finally {
                    bitmap.recycle()
                }
            }
            return android.graphics.Color.red(pixel)
        }

        composeTestRule.waitForIdle()
        val bounds = cardBounds
        assertNotNull(bounds)

        val peakRed = sampleBorderRed(bounds!!)
        assertTrue("Expected peak border red > 240, got $peakRed", peakRed > 240)

        pulseState = 0f
        val troughRed = sampleBorderRed(bounds)
        assertTrue("Expected trough border red > 100, got $troughRed", troughRed > 100)
        assertTrue(
            "Expected border luminance to drop between peak ($peakRed) and trough ($troughRed)",
            troughRed < peakRed - 60,
        )
    }

    @Test
    fun `FocusOutlinePulseController advances pulse across native looper frames and resets on stop`() {
        assertTrue(android.animation.ValueAnimator.areAnimatorsEnabled())
        var notifications = 0
        var minPulse = 1f
        lateinit var controller: FocusOutlinePulseController
        controller = FocusOutlinePulseController {
            notifications++
            if (controller.pulse < minPulse) {
                minPulse = controller.pulse
            }
        }
        val mainLooper = shadowOf(android.os.Looper.getMainLooper())

        try {
            controller.setActive(true)
            repeat(12) { mainLooper.idleFor(100, TimeUnit.MILLISECONDS) }

            assertTrue("Expected > 10 notifications, got $notifications", notifications > 10)
            assertTrue(
                "Expected minPulse < 0.1f across 12x100ms steps (minPulse=$minPulse, notifications=$notifications)",
                minPulse < 0.1f,
            )
        } finally {
            controller.stop()
        }
        assertEquals(1f, controller.pulse, 0.001f)
    }

    @Test
    fun `FocusOutlinePulseController paces high-frequency 16ms frames while reaching trough`() {
        assertTrue(android.animation.ValueAnimator.areAnimatorsEnabled())
        var notifications = 0
        var minPulse = 1f
        lateinit var controller: FocusOutlinePulseController
        controller = FocusOutlinePulseController {
            notifications++
            if (controller.pulse < minPulse) {
                minPulse = controller.pulse
            }
        }
        val mainLooper = shadowOf(android.os.Looper.getMainLooper())

        val startUptime = android.os.SystemClock.uptimeMillis()
        try {
            controller.setActive(true)
            // 75 x 16ms steps (>= 1100ms half-cycle)
            repeat(75) { mainLooper.idleFor(16, TimeUnit.MILLISECONDS) }
            val elapsedMs = (android.os.SystemClock.uptimeMillis() - startUptime).coerceAtLeast(1L)
            val maxAllowedByInterval = (elapsedMs / FocusPulseMinFrameIntervalMs).toInt() + 2

            assertTrue(
                "Expected paced notifications <= $maxAllowedByInterval across ${elapsedMs}ms, got $notifications",
                notifications <= maxAllowedByInterval,
            )
            assertTrue(
                "Expected fewer notifications than 75 unpaced steps, got $notifications",
                notifications <= 45,
            )
            assertTrue(
                "Expected at least 15 notifications across ${elapsedMs}ms, got $notifications",
                notifications >= 15,
            )
            assertTrue(
                "Expected minPulse < 0.05f across half-cycle (minPulse=$minPulse)",
                minPulse < 0.05f,
            )
        } finally {
            controller.stop()
        }
        assertEquals(1f, controller.pulse, 0.001f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `FocusHighlightCache reuses cached objects across pulse updates and invalidates on size or alpha change`() {
        lateinit var hostView: View
        var boxSizeDp by mutableStateOf(100.dp)
        var alphaState by mutableStateOf(1f)
        var pulseState by mutableStateOf(1f)
        val cache = FocusHighlightCache()

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
                    Box(
                        modifier =
                            Modifier.size(boxSizeDp).background(Color.Black).drawWithContent {
                                drawContent()
                                drawFocusHighlight(
                                    shape = RoundedCornerShape(12.dp),
                                    strokeWidth = 3.dp,
                                    borderColor = Color.White,
                                    alpha = alphaState,
                                    pulse = pulseState,
                                    cache = cache,
                                )
                            },
                    )
                }
            }
        }

        fun renderOnce() {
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
        }

        renderOnce()
        val fillOutline1 = cache.cachedFillOutline
        val strokeOutline1 = cache.cachedStrokeOutline
        val sheenBrush1 = cache.cachedSheenBrush
        val haloStroke1 = cache.cachedHaloStroke
        val borderStroke1 = cache.cachedBorderStroke
        assertNotNull(fillOutline1)
        assertNotNull(strokeOutline1)
        assertNotNull(sheenBrush1)
        assertNotNull(haloStroke1)
        assertNotNull(borderStroke1)

        // Pulse changes should reuse every cached object.
        pulseState = 0.4f
        renderOnce()
        assertSame(fillOutline1, cache.cachedFillOutline)
        assertSame(strokeOutline1, cache.cachedStrokeOutline)
        assertSame(sheenBrush1, cache.cachedSheenBrush)
        assertSame(haloStroke1, cache.cachedHaloStroke)
        assertSame(borderStroke1, cache.cachedBorderStroke)

        // Alpha change should invalidate sheen brush but reuse outlines & strokes.
        alphaState = 0.6f
        renderOnce()
        assertSame(fillOutline1, cache.cachedFillOutline)
        assertSame(strokeOutline1, cache.cachedStrokeOutline)
        assertNotSame(sheenBrush1, cache.cachedSheenBrush)
        assertSame(haloStroke1, cache.cachedHaloStroke)
        assertSame(borderStroke1, cache.cachedBorderStroke)

        // Size change should invalidate outlines while keeping strokes.
        boxSizeDp = 140.dp
        renderOnce()
        assertNotSame(fillOutline1, cache.cachedFillOutline)
        assertNotSame(strokeOutline1, cache.cachedStrokeOutline)
        assertSame(haloStroke1, cache.cachedHaloStroke)
        assertSame(borderStroke1, cache.cachedBorderStroke)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `FocusScaleIndication draws highlight when focused after initial unfocused draw`() {
        var drawCalls = 0
        lateinit var inputModeManager: InputModeManager
        lateinit var hostView: View

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                inputModeManager = LocalInputModeManager.current
                hostView = LocalView.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    Box(
                        modifier =
                            Modifier.size(80.dp)
                                .testTag("lazy_focus_target")
                                .clickable(onClick = {})
                                .drawWithContent {
                                    drawCalls++
                                    drawContent()
                                },
                    ) {
                        Text("Focus Me")
                    }
                }
            }
        }

        fun renderOnce(): Bitmap {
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

        val initialBitmap = renderOnce()
        initialBitmap.recycle()
        val drawCallsBeforeFocus = drawCalls

        composeTestRule
            .onNodeWithTag("lazy_focus_target")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("lazy_focus_target").assertIsFocused()

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.mainClock.advanceTimeBy(120)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
        val focusedBitmap = renderOnce()
        try {
            assertTrue(
                "Expected draw invalidation after focus transition, calls=$drawCalls before=$drawCallsBeforeFocus",
                drawCalls > drawCallsBeforeFocus,
            )
            val outlinePixel = focusedBitmap.getPixel(40, 1)
            assertNotEquals(Color.Black.toArgb(), outlinePixel)
        } finally {
            focusedBitmap.recycle()
        }
    }

    @Test
    fun `FocusPulseSuppressionState reference-counts nested acquires and notifies on state transitions`() {
        val state = FocusPulseSuppressionState()
        val events = mutableListOf<Boolean>()
        val remove = state.addListener { events.add(it) }

        assertFalse(state.isSuppressed)
        state.release() // Extra release is a safe no-op.
        assertFalse(state.isSuppressed)

        state.acquire()
        assertTrue(state.isSuppressed)
        state.acquire()
        assertTrue(state.isSuppressed)

        state.release()
        assertTrue(state.isSuppressed)
        state.release()
        assertFalse(state.isSuppressed)

        assertEquals(listOf(true, false), events)
        remove()
        state.acquire()
        assertEquals(listOf(true, false), events)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `PauseFocusPulseWhileScrolling stops pulse redraws during scroll and resumes when idle`() {
        var scrolling by mutableStateOf(true)
        val fakeScrollState =
            object : ScrollableState {
                override val isScrollInProgress: Boolean
                    get() = scrolling

                override suspend fun scroll(
                    scrollPriority: androidx.compose.foundation.MutatePriority,
                    block: suspend androidx.compose.foundation.gestures.ScrollScope.() -> Unit,
                ) = Unit

                override fun dispatchRawDelta(delta: Float): Float = 0f
            }

        lateinit var hostView: View
        lateinit var suppression: FocusPulseSuppressionState
        var cardBounds: Rect? = null
        var borderOffsetPx = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                borderOffsetPx = with(LocalDensity.current) { 1.5.dp.toPx().roundToInt() }
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
                CompositionLocalProvider(LocalIsTelevision provides true) {
                    suppression = LocalFocusPulseSuppression.current!!
                    PauseFocusPulseWhileScrolling(fakeScrollState)
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        Box(
                            modifier =
                                Modifier.size(100.dp)
                                    .testTag("pulse_scroll_target")
                                    .onGloballyPositioned { cardBounds = it.boundsInRoot() }
                                    .background(Color.Black)
                                    .focusOutline(RoundedCornerShape(12.dp))
                                    .clickable(onClick = {}),
                        ) {
                            Text("Card")
                        }
                    }
                }
            }
        }

        fun sampleBorderRed(bounds: Rect): Int {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            val pixel =
                try {
                    hostView.draw(Canvas(bitmap))
                    val x = bounds.center.x.roundToInt().coerceIn(0, bitmap.width - 1)
                    // DefaultCardFocusScale is 1.06f, expanding the top edge upward by 3% height.
                    val scaledTop = bounds.top - bounds.height * 0.03f
                    val y = (scaledTop + borderOffsetPx).roundToInt().coerceIn(0, bitmap.height - 1)
                    bitmap.getPixel(x, y)
                } finally {
                    bitmap.recycle()
                }
            return android.graphics.Color.red(pixel)
        }

        val mainLooper = shadowOf(android.os.Looper.getMainLooper())

        composeTestRule
            .onNodeWithTag("pulse_scroll_target")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("pulse_scroll_target").assertIsFocused()

        // Settle focus-in while scrolling is active so focusProgress hits 1f with pulse suppressed.
        composeTestRule.mainClock.advanceTimeBy(1000)
        composeTestRule.waitForIdle()
        val bounds = requireNotNull(cardBounds)

        // 1. While actively scrolling, pulse stays stopped and locked at peak brightness.
        ShadowChoreographer.setPaused(true)
        try {
            assertTrue(
                "Expected PauseFocusPulseWhileScrolling to suppress pulse",
                suppression.isSuppressed,
            )
            val scrollingStartRed = sampleBorderRed(bounds)
            var scrollingMinRed = scrollingStartRed
            repeat(12) {
                mainLooper.idleFor(100, TimeUnit.MILLISECONDS)
                scrollingMinRed = minOf(scrollingMinRed, sampleBorderRed(bounds))
            }
            assertTrue(
                "Expected peak border while scrolling, got $scrollingStartRed",
                scrollingStartRed > 240,
            )
            assertEquals(scrollingStartRed, scrollingMinRed)

            // 2. When scrolling stops, pulse restarts and dims the border across the half-cycle.
            // Advance only Compose's frame clock rather than calling waitForIdle() so Espresso does
            // not drain Robolectric's capped ShadowValueAnimator cycle back to 1.0 before sampling.
            Snapshot.withMutableSnapshot { scrolling = false }
            composeTestRule.mainClock.advanceTimeByFrame()
            assertFalse(
                "Expected PauseFocusPulseWhileScrolling to unsuppress pulse",
                suppression.isSuppressed,
            )
            var currentRed = sampleBorderRed(bounds)
            var resumedMinRed = currentRed
            repeat(11) {
                mainLooper.idleFor(100, TimeUnit.MILLISECONDS)
                currentRed = sampleBorderRed(bounds)
                resumedMinRed = minOf(resumedMinRed, currentRed)
            }
            assertTrue(
                "Expected focus border pulse to resume and dim after scroll stopped " +
                    "(scrolling=$scrollingStartRed, resumedMin=$resumedMinRed)",
                resumedMinRed < scrollingStartRed - 60,
            )

            // 3. Restarting scroll mid-pulse immediately stops the pulse and restores peak
            // brightness.
            assertTrue(
                "Expected border still dimmed before re-suppressing (currentRed=$currentRed)",
                currentRed < scrollingStartRed - 60,
            )
            Snapshot.withMutableSnapshot { scrolling = true }
            composeTestRule.mainClock.advanceTimeByFrame()
            assertTrue(
                "Expected PauseFocusPulseWhileScrolling to re-suppress pulse",
                suppression.isSuppressed,
            )
            val reSuppressedStartRed = sampleBorderRed(bounds)
            var reSuppressedMinRed = reSuppressedStartRed
            repeat(12) {
                mainLooper.idleFor(100, TimeUnit.MILLISECONDS)
                reSuppressedMinRed = minOf(reSuppressedMinRed, sampleBorderRed(bounds))
            }
            assertTrue(
                "Expected peak border after mid-pulse scroll restart, got $reSuppressedStartRed",
                reSuppressedStartRed > 240,
            )
            assertEquals(reSuppressedStartRed, reSuppressedMinRed)
        } finally {
            ShadowChoreographer.setPaused(false)
        }
    }

    @Test
    fun `resolvePressedScale adapts to small buttons, medium cards, wide controls, and explicit opt-outs`() {
        assertEquals(1.07f, resolvePressedScale(widthDp = 48f, heightDp = 48f), 0.001f)
        assertEquals(1.07f, resolvePressedScale(widthDp = 64f, heightDp = 64f), 0.001f)
        assertEquals(1.03f, resolvePressedScale(widthDp = 140f, heightDp = 210f), 0.001f)
        assertEquals(1.015f, resolvePressedScale(widthDp = 320f, heightDp = 56f), 0.001f)
        assertEquals(
            1.045f,
            resolvePressedScale(widthDp = 140f, heightDp = 210f, explicitScale = 1.09f),
            0.001f,
        )
        assertEquals(
            1.01f,
            resolvePressedScale(widthDp = 140f, heightDp = 210f, explicitScale = 1.02f),
            0.001f,
        )
        assertEquals(
            1f,
            resolvePressedScale(widthDp = 320f, heightDp = 56f, explicitScale = 1.0f),
            0.001f,
        )
        assertEquals(
            1f,
            resolvePressedScale(widthDp = 48f, heightDp = 48f, explicitScale = 0.9f),
            0.001f,
        )
    }

    @Test
    fun `resolveFocusPressScale interpolates focus, inward press shrink, and focus loss cleanly`() {
        assertEquals(
            1f,
            resolveFocusPressScale(
                focusedScale = 1.06f,
                pressedScale = 1.03f,
                focusProgress = 0f,
                pressProgress = 0f,
            ),
            0.001f,
        )
        assertEquals(
            1f,
            resolveFocusPressScale(
                focusedScale = 1.06f,
                pressedScale = 1.03f,
                focusProgress = 0f,
                pressProgress = 1f,
            ),
            0.001f,
        )
        assertEquals(
            1.06f,
            resolveFocusPressScale(
                focusedScale = 1.06f,
                pressedScale = 1.03f,
                focusProgress = 1f,
                pressProgress = 0f,
            ),
            0.001f,
        )
        assertEquals(
            1.03f,
            resolveFocusPressScale(
                focusedScale = 1.06f,
                pressedScale = 1.03f,
                focusProgress = 1f,
                pressProgress = 1f,
            ),
            0.001f,
        )
        assertEquals(
            1.045f,
            resolveFocusPressScale(
                focusedScale = 1.06f,
                pressedScale = 1.03f,
                focusProgress = 1f,
                pressProgress = 0.5f,
            ),
            0.001f,
        )
        assertEquals(
            1.0225f,
            resolveFocusPressScale(
                focusedScale = 1.06f,
                pressedScale = 1.03f,
                focusProgress = 0.75f,
                pressProgress = 1f,
            ),
            0.0001f,
        )
        assertEquals(
            1.015f,
            resolveFocusPressScale(
                focusedScale = 1.06f,
                pressedScale = 1.03f,
                focusProgress = 0.5f,
                pressProgress = 1f,
            ),
            0.001f,
        )
    }

    @Test
    fun `resolveFocusHighlightVisuals preserves idle pulse at zero press and boosts sheen, border, and glow on press`() {
        val idleTrough = resolveFocusHighlightVisuals(pulse = 0f, pressProgress = 0f)
        assertEquals(0.14f, idleTrough.sheenTopAlpha, 0.001f)
        assertEquals(0.04f, idleTrough.sheenBottomAlpha, 0.001f)
        assertEquals(0.55f, idleTrough.borderAlpha, 0.001f)
        assertEquals(0f, idleTrough.glowAlpha, 0.001f)

        val pressedFromTrough = resolveFocusHighlightVisuals(pulse = 0f, pressProgress = 1f)
        assertEquals(0.24f, pressedFromTrough.sheenTopAlpha, 0.001f)
        assertEquals(0.12f, pressedFromTrough.sheenBottomAlpha, 0.001f)
        assertEquals(1f, pressedFromTrough.borderAlpha, 0.001f)
        assertEquals(0.50f, pressedFromTrough.glowAlpha, 0.001f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `FocusHighlightCache updates sheen brush on pressProgress change while reusing outlines and strokes`() {
        lateinit var hostView: View
        var pressProgressState by mutableStateOf(0f)
        val cache = FocusHighlightCache()

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(16.dp)) {
                    Box(
                        modifier =
                            Modifier.size(100.dp).background(Color.Black).drawWithContent {
                                drawContent()
                                drawFocusHighlight(
                                    shape = RoundedCornerShape(12.dp),
                                    strokeWidth = 3.dp,
                                    borderColor = Color.White,
                                    alpha = 1f,
                                    pulse = 1f,
                                    pressProgress = pressProgressState,
                                    cache = cache,
                                )
                            },
                    )
                }
            }
        }

        fun renderOnce() {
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
        }

        renderOnce()
        val fillOutline1 = cache.cachedFillOutline
        val strokeOutline1 = cache.cachedStrokeOutline
        val sheenBrush1 = cache.cachedSheenBrush
        val haloStroke1 = cache.cachedHaloStroke
        val borderStroke1 = cache.cachedBorderStroke
        assertNotNull(sheenBrush1)

        pressProgressState = 1f
        renderOnce()
        assertSame(fillOutline1, cache.cachedFillOutline)
        assertSame(strokeOutline1, cache.cachedStrokeOutline)
        assertNotSame(sheenBrush1, cache.cachedSheenBrush)
        assertSame(haloStroke1, cache.cachedHaloStroke)
        assertSame(borderStroke1, cache.cachedBorderStroke)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `clicking focused TV focusOutline card shrinks inward, flashes highlight, and rebounds to focused scale`() {
        lateinit var hostView: View
        var cardBounds: Rect? = null
        var outsideInsetPx = 0
        var pressedBorderOffsetPx = 0
        var insideInsetPx = 0
        var clicks = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                val density = LocalDensity.current
                outsideInsetPx = with(density) { 6.dp.toPx().roundToInt() }
                pressedBorderOffsetPx = with(density) { 2.dp.toPx().roundToInt() }
                insideInsetPx = with(density) { 3.dp.toPx().roundToInt() }
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        Box(
                            modifier =
                                Modifier.size(200.dp)
                                    .testTag("tv_click_outline_card")
                                    .onGloballyPositioned { cardBounds = it.boundsInRoot() }
                                    .background(Color.Black)
                                    .focusOutline(RoundedCornerShape(12.dp))
                                    .clickable { clicks++ },
                        )
                    }
                }
            }
        }

        fun drawHostAndSample(x: Int, y: Int): Int {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            return try {
                hostView.draw(Canvas(bitmap))
                bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
            } finally {
                bitmap.recycle()
            }
        }

        composeTestRule
            .onNodeWithTag("tv_click_outline_card")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("tv_click_outline_card").assertIsFocused()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val bounds = requireNotNull(cardBounds)
        val centerX = bounds.center.x.roundToInt()
        val centerY = bounds.center.y.roundToInt()
        val outsideTopY = (bounds.top - outsideInsetPx).roundToInt().coerceAtLeast(0)
        val pressedTopBorderY = (bounds.top - pressedBorderOffsetPx).roundToInt().coerceAtLeast(0)
        val innerTopY = (bounds.top + insideInsetPx).roundToInt()

        val focusedOutsideRed = android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY))
        val idleFocusedCenterRed = android.graphics.Color.red(drawHostAndSample(centerX, centerY))
        assertTrue(
            "Expected expanded focused border outside resting bounds, got red=$focusedOutsideRed",
            focusedOutsideRed > 100,
        )
        assertTrue(
            "Expected subtle idle focus sheen < 45, got $idleFocusedCenterRed",
            idleFocusedCenterRed in 1..44,
        )

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.onNodeWithTag("tv_click_outline_card").performKeyInput {
                keyDown(Key.DirectionCenter)
            }
            composeTestRule.mainClock.advanceTimeBy(30)
            composeTestRule.onNodeWithTag("tv_click_outline_card").performKeyInput {
                keyUp(Key.DirectionCenter)
            }
            composeTestRule.mainClock.advanceTimeBy(80)

            assertEquals(1, clicks)
            val pressedOutsideRed =
                android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY))
            val pressedTopBorderRed =
                android.graphics.Color.red(drawHostAndSample(centerX, pressedTopBorderY))
            val pressedInnerRed = android.graphics.Color.red(drawHostAndSample(centerX, innerTopY))
            val pressedCenterRed = android.graphics.Color.red(drawHostAndSample(centerX, centerY))

            assertEquals(
                "Expected outer 1.06x pixel to return to black when pressed inward to 1.03x",
                0,
                pressedOutsideRed,
            )
            assertTrue(
                "Expected bright border just above resting edge while gently lifted at 1.03x, got $pressedTopBorderRed",
                pressedTopBorderRed > 180,
            )
            assertTrue(
                "Expected inner pixel to avoid collapsed inner border (< 80), got $pressedInnerRed",
                pressedInnerRed < 80,
            )
            assertTrue(
                "Expected subtle intensified click sheen (pressed=$pressedCenterRed vs idle=$idleFocusedCenterRed)",
                pressedCenterRed > idleFocusedCenterRed + 12 && pressedCenterRed < 65,
            )
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }

        composeTestRule.mainClock.advanceTimeBy(600)
        composeTestRule.waitForIdle()
        val reboundedOutsideRed =
            android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY))
        val reboundedCenterRed = android.graphics.Color.red(drawHostAndSample(centerX, centerY))
        assertTrue(
            "Expected expanded focused border to rebound after click, got red=$reboundedOutsideRed",
            reboundedOutsideRed > 100,
        )
        assertTrue(
            "Expected center sheen to return to subtle idle focus level, got $reboundedCenterRed",
            reboundedCenterRed < 45,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `clicking focused TV FocusScaleIndication item shrinks inward, flashes highlight, and rebounds`() {
        lateinit var hostView: View
        var itemBounds: Rect? = null
        var outsideInsetPx = 0
        var pressedBorderOffsetPx = 0
        var insideInsetPx = 0
        var clicks = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                val density = LocalDensity.current
                outsideInsetPx = with(density) { 6.dp.toPx().roundToInt() }
                pressedBorderOffsetPx = with(density) { 2.dp.toPx().roundToInt() }
                insideInsetPx = with(density) { 3.dp.toPx().roundToInt() }
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        Box(
                            modifier =
                                Modifier.size(200.dp)
                                    .testTag("tv_click_indication_item")
                                    .onGloballyPositioned { itemBounds = it.boundsInRoot() }
                                    .background(Color.Black)
                                    .clickable { clicks++ },
                        )
                    }
                }
            }
        }

        fun drawHostAndSample(x: Int, y: Int): Int {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            return try {
                hostView.draw(Canvas(bitmap))
                bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
            } finally {
                bitmap.recycle()
            }
        }

        composeTestRule
            .onNodeWithTag("tv_click_indication_item")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("tv_click_indication_item").assertIsFocused()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val bounds = requireNotNull(itemBounds)
        val centerX = bounds.center.x.roundToInt()
        val centerY = bounds.center.y.roundToInt()
        val outsideTopY = (bounds.top - outsideInsetPx).roundToInt().coerceAtLeast(0)
        val pressedTopBorderY = (bounds.top - pressedBorderOffsetPx).roundToInt().coerceAtLeast(0)
        val innerTopY = (bounds.top + insideInsetPx).roundToInt()

        val focusedOutsideRed = android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY))
        val idleFocusedCenterRed = android.graphics.Color.red(drawHostAndSample(centerX, centerY))
        assertTrue(
            "Expected expanded focused border, got red=$focusedOutsideRed",
            focusedOutsideRed > 100,
        )

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.onNodeWithTag("tv_click_indication_item").performKeyInput {
                keyDown(Key.DirectionCenter)
            }
            composeTestRule.mainClock.advanceTimeBy(30)
            composeTestRule.onNodeWithTag("tv_click_indication_item").performKeyInput {
                keyUp(Key.DirectionCenter)
            }
            composeTestRule.mainClock.advanceTimeBy(80)

            assertEquals(1, clicks)
            assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)))
            assertTrue(
                android.graphics.Color.red(drawHostAndSample(centerX, pressedTopBorderY)) > 180,
            )
            assertTrue(
                android.graphics.Color.red(drawHostAndSample(centerX, innerTopY)) < 80,
            )
            val pressedCenterRed = android.graphics.Color.red(drawHostAndSample(centerX, centerY))
            assertTrue(
                "Expected subtle intensified click sheen (pressed=$pressedCenterRed vs idle=$idleFocusedCenterRed)",
                pressedCenterRed > idleFocusedCenterRed + 12,
            )
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }

        composeTestRule.mainClock.advanceTimeBy(600)
        composeTestRule.waitForIdle()
        assertTrue(
            android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)) > 100,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `stale keyUp without keyDown does not shrink card and non-TV touch mode stays suppressed`() {
        lateinit var hostView: View
        lateinit var inputModeManager: InputModeManager
        var isTv by mutableStateOf(true)
        var cardBounds: Rect? = null
        var outsideInsetPx = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                inputModeManager = LocalInputModeManager.current
                outsideInsetPx = with(LocalDensity.current) { 1.5.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides isTv) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        Box(
                            modifier =
                                Modifier.size(100.dp)
                                    .testTag("tv_stale_key_card")
                                    .onGloballyPositioned { cardBounds = it.boundsInRoot() }
                                    .background(Color.Black)
                                    .focusProperties { canFocus = true }
                                    .focusOutline(RoundedCornerShape(12.dp))
                                    .clickable(onClick = {}),
                        )
                    }
                }
            }
        }

        fun drawHostAndSample(x: Int, y: Int): Int {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            return try {
                hostView.draw(Canvas(bitmap))
                bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
            } finally {
                bitmap.recycle()
            }
        }

        composeTestRule
            .onNodeWithTag("tv_stale_key_card")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("tv_stale_key_card").assertIsFocused()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val bounds = requireNotNull(cardBounds)
        val centerX = bounds.center.x.roundToInt()
        val centerY = bounds.center.y.roundToInt()
        val outsideTopY = (bounds.top - outsideInsetPx).roundToInt().coerceAtLeast(0)

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.runOnIdle {
                hostView.dispatchKeyEvent(
                    android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    ),
                )
            }
            composeTestRule.mainClock.advanceTimeBy(80)
            assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)) > 100)
            assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, centerY)) < 45)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }

        isTv = false
        composeTestRule.waitForIdle()
        assertEquals(InputMode.Touch, inputModeManager.inputMode)
        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.onNodeWithTag("tv_stale_key_card").performKeyInput {
                keyDown(Key.DirectionCenter)
            }
            composeTestRule.mainClock.advanceTimeBy(80)
            assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)))
            assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, centerY)))
            composeTestRule.onNodeWithTag("tv_stale_key_card").performKeyInput {
                keyUp(Key.DirectionCenter)
            }
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `FocusPressFeedbackController holds confirmed clicks, skips hold on cancel, supports long press, and clears isActive before onSettled`() {
        lateinit var scope: kotlinx.coroutines.CoroutineScope
        var settledCount = 0
        var activeDuringSettle = true
        lateinit var controller: FocusPressFeedbackController
        controller = FocusPressFeedbackController {
            settledCount++
            activeDuringSettle = controller.isActive
        }

        composeTestRule.setContent { scope = rememberCoroutineScope() }
        composeTestRule.waitForIdle()

        composeTestRule.mainClock.autoAdvance = false
        try {
            // 1. Quick confirmed release holds through ClickFeedbackHoldMs before rebounding.
            controller.onPressStart(scope)
            composeTestRule.mainClock.advanceTimeBy(30)
            assertTrue(controller.isPressed)
            assertTrue(controller.isActive)

            controller.onPressRelease(scope, confirmed = true)
            assertFalse(controller.isPressed)
            composeTestRule.mainClock.advanceTimeBy(60)
            assertEquals(1f, controller.progress, 0.01f)
            assertTrue(controller.isActive)
            assertEquals(0, settledCount)

            composeTestRule.mainClock.advanceTimeBy(500)
            assertEquals(0f, controller.progress, 0.001f)
            assertFalse(controller.isActive)
            assertEquals(1, settledCount)
            assertFalse(activeDuringSettle)

            // 2. Unconfirmed release skips hold and starts rebounding immediately.
            activeDuringSettle = true
            controller.onPressStart(scope)
            composeTestRule.mainClock.advanceTimeBy(ClickPressInDurationMs + 10L)
            assertEquals(1f, controller.progress, 0.01f)
            controller.onPressRelease(scope, confirmed = false)
            composeTestRule.mainClock.advanceTimeBy(60)
            assertTrue(
                "Expected immediate release on unconfirmed cancel, progress=${controller.progress}",
                controller.progress < 0.99f,
            )

            composeTestRule.mainClock.advanceTimeBy(500)
            assertEquals(0f, controller.progress, 0.001f)
            assertFalse(controller.isActive)
            assertEquals(2, settledCount)
            assertFalse(activeDuringSettle)

            // 3. Long press held past ClickFeedbackHoldMs stays pressed until released.
            activeDuringSettle = true
            controller.onPressStart(scope)
            composeTestRule.mainClock.advanceTimeBy(
                ClickPressInDurationMs + ClickFeedbackHoldMs + 100L,
            )
            assertTrue(controller.isPressed)
            assertEquals(1f, controller.progress, 0.01f)
            assertEquals(2, settledCount)

            controller.onPressRelease(scope, confirmed = true)
            composeTestRule.mainClock.advanceTimeBy(500)
            assertEquals(0f, controller.progress, 0.001f)
            assertFalse(controller.isActive)
            assertEquals(3, settledCount)
            assertFalse(activeDuringSettle)

            // 4. Focus loss clears pressed state and settles cleanly.
            activeDuringSettle = true
            controller.onPressStart(scope)
            composeTestRule.mainClock.advanceTimeBy(50)
            assertTrue(controller.progress > 0f)
            controller.onFocusLost(scope)
            assertFalse(controller.isPressed)
            composeTestRule.mainClock.advanceTimeBy(500)
            assertEquals(0f, controller.progress, 0.001f)
            assertFalse(controller.isActive)
            assertEquals(4, settledCount)
            assertFalse(activeDuringSettle)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `FocusScaleNode pointer press handles release inside bounds and cancels when dragged out`() {
        lateinit var hostView: View
        var cardBounds: Rect? = null
        var outsideInsetPx = 0
        var clicks = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                outsideInsetPx = with(LocalDensity.current) { 6.dp.toPx().roundToInt() }
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        Box(
                            modifier =
                                Modifier.size(200.dp)
                                    .testTag("tv_pointer_card")
                                    .onGloballyPositioned { cardBounds = it.boundsInRoot() }
                                    .background(Color.Black)
                                    .focusOutline(RoundedCornerShape(12.dp))
                                    .clickable { clicks++ },
                        )
                    }
                }
            }
        }

        fun drawHostAndSample(x: Int, y: Int): Int {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            return try {
                hostView.draw(Canvas(bitmap))
                bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
            } finally {
                bitmap.recycle()
            }
        }

        composeTestRule
            .onNodeWithTag("tv_pointer_card")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("tv_pointer_card").assertIsFocused()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val bounds = requireNotNull(cardBounds)
        val centerX = bounds.center.x.roundToInt()
        val centerY = bounds.center.y.roundToInt()
        val outsideTopY = (bounds.top - outsideInsetPx).roundToInt().coerceAtLeast(0)
        val idleFocusedCenterRed = android.graphics.Color.red(drawHostAndSample(centerX, centerY))

        composeTestRule.mainClock.autoAdvance = false
        try {
            // Dragging outside bounds cancels press without invoking click.
            composeTestRule.onNodeWithTag("tv_pointer_card").performTouchInput { down(center) }
            composeTestRule.mainClock.advanceTimeBy(80)
            assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)))
            assertTrue(
                android.graphics.Color.red(drawHostAndSample(centerX, centerY)) >
                    idleFocusedCenterRed + 12,
            )

            composeTestRule.onNodeWithTag("tv_pointer_card").performTouchInput {
                moveBy(Offset(300f, 0f))
                up()
            }
            composeTestRule.mainClock.advanceTimeBy(500)
            assertEquals(0, clicks)
            assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)) > 100)

            // Quick pointer press and release inside bounds holds confirmation feedback and fires
            // click.
            composeTestRule.onNodeWithTag("tv_pointer_card").performTouchInput { down(center) }
            composeTestRule.mainClock.advanceTimeBy(30)
            composeTestRule.onNodeWithTag("tv_pointer_card").performTouchInput { up() }
            composeTestRule.mainClock.advanceTimeBy(80)
            assertEquals(1, clicks)
            assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)))
            assertTrue(
                android.graphics.Color.red(drawHostAndSample(centerX, centerY)) >
                    idleFocusedCenterRed + 12,
            )

            composeTestRule.mainClock.advanceTimeBy(600)
            assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)) > 100)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `cancelled keyUp and mid-press highlight suppression clean up FocusScaleNode pressed state`() {
        lateinit var hostView: View
        var isTv by mutableStateOf(true)
        var cardBounds: Rect? = null
        var outsideInsetPx = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                outsideInsetPx = with(LocalDensity.current) { 6.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides isTv) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        Box(
                            modifier =
                                Modifier.size(200.dp)
                                    .testTag("tv_cancel_key_card")
                                    .onGloballyPositioned { cardBounds = it.boundsInRoot() }
                                    .background(Color.Black)
                                    .focusProperties { canFocus = true }
                                    .focusOutline(RoundedCornerShape(12.dp))
                                    .clickable(onClick = {}),
                        )
                    }
                }
            }
        }

        fun drawHostAndSample(x: Int, y: Int): Int {
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            return try {
                hostView.draw(Canvas(bitmap))
                bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
            } finally {
                bitmap.recycle()
            }
        }

        composeTestRule
            .onNodeWithTag("tv_cancel_key_card")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("tv_cancel_key_card").assertIsFocused()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val bounds = requireNotNull(cardBounds)
        val centerX = bounds.center.x.roundToInt()
        val centerY = bounds.center.y.roundToInt()
        val outsideTopY = (bounds.top - outsideInsetPx).roundToInt().coerceAtLeast(0)
        val idleFocusedCenterRed = android.graphics.Color.red(drawHostAndSample(centerX, centerY))

        composeTestRule.mainClock.autoAdvance = false
        try {
            // 1. Cancelled keyUp skips hold and rebounds immediately.
            composeTestRule.runOnIdle {
                hostView.dispatchKeyEvent(
                    android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_DOWN,
                        android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    ),
                )
            }
            composeTestRule.mainClock.advanceTimeBy(80)
            assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)))
            assertTrue(
                android.graphics.Color.red(drawHostAndSample(centerX, centerY)) >
                    idleFocusedCenterRed + 12,
            )

            composeTestRule.runOnIdle {
                hostView.dispatchKeyEvent(
                    android.view.KeyEvent(
                        0L,
                        0L,
                        android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                        0,
                        0,
                        -1,
                        0,
                        android.view.KeyEvent.FLAG_CANCELED,
                    ),
                )
            }
            composeTestRule.mainClock.advanceTimeBy(500)
            assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)) > 100)
            assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, centerY)) < 45)

            // 2. Switching highlight visibility off mid-press still cleans up on keyUp.
            composeTestRule.runOnIdle {
                hostView.dispatchKeyEvent(
                    android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_DOWN,
                        android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    ),
                )
            }
            composeTestRule.mainClock.advanceTimeBy(80)
            assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)))

            Snapshot.withMutableSnapshot { isTv = false }
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.runOnIdle {
                hostView.dispatchKeyEvent(
                    android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    ),
                )
            }
            composeTestRule.mainClock.advanceTimeBy(500)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }

        isTv = true
        composeTestRule.waitForIdle()
        assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, outsideTopY)) > 100)
        assertTrue(android.graphics.Color.red(drawHostAndSample(centerX, centerY)) < 45)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `outset focusOutline renders outer ring separated by dark gap around solid white control`() {
        lateinit var hostView: View
        var buttonBounds: Rect? = null
        var gapOffsetPx = 0
        var ringOffsetPx = 0

        composeTestRule.setContent {
            AFinityTheme(darkTheme = true, dynamicColor = false) {
                hostView = LocalView.current
                gapOffsetPx = with(LocalDensity.current) { 5.dp.toPx().roundToInt() }
                ringOffsetPx = with(LocalDensity.current) { 9.dp.toPx().roundToInt() }

                CompositionLocalProvider(LocalIsTelevision provides true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black).padding(32.dp)) {
                        Box(
                            modifier =
                                Modifier.size(76.dp)
                                    .testTag("solid_white_btn")
                                    .onGloballyPositioned { buttonBounds = it.boundsInRoot() }
                                    .focusProperties { canFocus = true }
                                    .focusOutline(
                                        shape = RoundedCornerShape(34.dp),
                                        focusedScale = 1.10f,
                                        outset = 6.dp,
                                    )
                                    .background(Color.White, RoundedCornerShape(28.dp))
                                    .clickable(onClick = {}),
                        )
                    }
                }
            }
        }

        fun drawHostAndSample(x: Int, y: Int): Int {
            composeTestRule.waitForIdle()
            val bitmap =
                Bitmap.createBitmap(
                    hostView.width.coerceAtLeast(1),
                    hostView.height.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
            return try {
                composeTestRule.runOnIdle { hostView.draw(Canvas(bitmap)) }
                bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
            } finally {
                bitmap.recycle()
            }
        }

        composeTestRule.waitForIdle()
        val bounds = requireNotNull(buttonBounds)
        val centerX = bounds.center.x.roundToInt()
        val gapY = (bounds.top - gapOffsetPx).roundToInt().coerceAtLeast(0)
        val ringY = (bounds.top - ringOffsetPx).roundToInt().coerceAtLeast(0)

        // Unfocused: both the gap and outer ring regions remain black.
        assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, gapY)))
        assertEquals(0, android.graphics.Color.red(drawHostAndSample(centerX, ringY)))

        // Focused: outer ring renders brightly with a dark gap separating it from the white fill.
        composeTestRule
            .onNodeWithTag("solid_white_btn")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithTag("solid_white_btn").assertIsFocused()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val gapRed = android.graphics.Color.red(drawHostAndSample(centerX, gapY))
        val ringRed = android.graphics.Color.red(drawHostAndSample(centerX, ringY))
        assertTrue("Expected dark separation gap (< 60), got $gapRed", gapRed < 60)
        assertTrue("Expected bright outset ring (> 160), got $ringRed", ringRed > 160)
    }
}
