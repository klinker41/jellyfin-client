package com.makd.afinity.ui.theme

import android.animation.ValueAnimator
import android.os.SystemClock
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val SmallControlMaxDp = 64f
private const val WideControlMinWidthDp = 260f

private const val SmallControlFocusScale = 1.14f
private const val DefaultCardFocusScale = 1.06f
private const val WideControlFocusScale = 1.03f
private const val PressedFocusLiftRetention = 0.5f

private val DefaultFocusStrokeWidth = 3.dp
private val DefaultFocusHaloExtra = 2.dp
private val DefaultFocusShape = RoundedCornerShape(12.dp)
private val DefaultFocusBorderColor = Color.White
private val DefaultFocusHaloColor = Color.Black.copy(alpha = 0.65f)
private const val FocusSheenTopAlpha = 0.14f
private const val FocusSheenBottomAlpha = 0.04f
private const val PressedSheenTopAlpha = 0.24f
private const val PressedSheenBottomAlpha = 0.12f
private const val FocusPulseHalfCycleMs = 1100L
internal const val FocusPulseMinFrameIntervalMs = 48L
private const val FocusPulseMinBorderAlpha = 0.55f
private const val FocusPulseMaxGlowAlpha = 0.32f
private const val PressedGlowAlpha = 0.50f
internal const val ClickPressInDurationMs = 75
internal const val ClickFeedbackHoldMs = 80L

internal data class FocusPulseVisuals(val borderAlpha: Float, val glowAlpha: Float)

internal data class FocusHighlightVisuals(
    val sheenTopAlpha: Float,
    val sheenBottomAlpha: Float,
    val borderAlpha: Float,
    val glowAlpha: Float,
)

internal fun resolveFocusPulseVisuals(pulse: Float): FocusPulseVisuals {
    val clamped = pulse.coerceIn(0f, 1f)
    return FocusPulseVisuals(
        borderAlpha = FocusPulseMinBorderAlpha + (1f - FocusPulseMinBorderAlpha) * clamped,
        glowAlpha = FocusPulseMaxGlowAlpha * clamped,
    )
}

internal fun resolveFocusHighlightVisuals(
    pulse: Float,
    pressProgress: Float = 0f,
): FocusHighlightVisuals {
    val pulseVisuals = resolveFocusPulseVisuals(pulse)
    val clampedPress = pressProgress.coerceIn(0f, 1f)
    return FocusHighlightVisuals(
        sheenTopAlpha =
            FocusSheenTopAlpha + (PressedSheenTopAlpha - FocusSheenTopAlpha) * clampedPress,
        sheenBottomAlpha =
            FocusSheenBottomAlpha +
                (PressedSheenBottomAlpha - FocusSheenBottomAlpha) * clampedPress,
        borderAlpha = pulseVisuals.borderAlpha + (1f - pulseVisuals.borderAlpha) * clampedPress,
        glowAlpha =
            pulseVisuals.glowAlpha + (PressedGlowAlpha - pulseVisuals.glowAlpha) * clampedPress,
    )
}

internal class FocusOutlinePulseController(private val onPulseChanged: () -> Unit = {}) {
    var pulse: Float = 1f
        private set

    private var animator: ValueAnimator? = null
    private var lastNotifiedUptimeMs: Long = Long.MIN_VALUE

    fun setActive(active: Boolean) {
        if (!active) {
            stop()
            return
        }
        if (animator != null || !ValueAnimator.areAnimatorsEnabled()) return
        pulse = 1f
        lastNotifiedUptimeMs = Long.MIN_VALUE
        animator =
            ValueAnimator.ofFloat(1f, 0f).apply {
                duration = FocusPulseHalfCycleMs
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { anim ->
                    val next = anim.animatedValue as Float
                    val nowMs = SystemClock.uptimeMillis()
                    if (
                        next != pulse &&
                            (lastNotifiedUptimeMs == Long.MIN_VALUE ||
                                nowMs - lastNotifiedUptimeMs >= FocusPulseMinFrameIntervalMs ||
                                next == 0f ||
                                next == 1f)
                    ) {
                        pulse = next
                        lastNotifiedUptimeMs = nowMs
                        onPulseChanged()
                    }
                }
                start()
            }
    }

    fun stop() {
        animator?.cancel()
        animator = null
        lastNotifiedUptimeMs = Long.MIN_VALUE
        pulse = 1f
    }
}

@Stable
internal class FocusPulseSuppressionState {
    private var suppressionCount = 0
    private val listeners = LinkedHashSet<(Boolean) -> Unit>()

    val isSuppressed: Boolean
        get() = suppressionCount > 0

    fun acquire() {
        val wasSuppressed = isSuppressed
        suppressionCount++
        if (!wasSuppressed) notifyListeners(true)
    }

    fun release() {
        if (suppressionCount <= 0) return
        suppressionCount--
        if (suppressionCount == 0) notifyListeners(false)
    }

    fun addListener(listener: (Boolean) -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    private fun notifyListeners(suppressed: Boolean) {
        if (listeners.isEmpty()) return
        val snapshot = listeners.toList()
        snapshot.forEach { it(suppressed) }
    }
}

@Suppress("ComposeCompositionLocalUsage")
internal val LocalFocusPulseSuppression =
    staticCompositionLocalOf<FocusPulseSuppressionState?> { null }

/**
 * Suppresses idle focus-outline pulse invalidations while [state] is actively scrolling so scroll
 * frames do not compete with periodic border redraws.
 */
@Composable
fun PauseFocusPulseWhileScrolling(state: ScrollableState) {
    val suppression = LocalFocusPulseSuppression.current ?: return
    LaunchedEffect(state, suppression) {
        var acquired = false
        try {
            snapshotFlow { state.isScrollInProgress }
                .distinctUntilChanged()
                .collect { scrolling ->
                    if (scrolling && !acquired) {
                        suppression.acquire()
                        acquired = true
                    } else if (!scrolling && acquired) {
                        suppression.release()
                        acquired = false
                    }
                }
        } finally {
            if (acquired) {
                suppression.release()
            }
        }
    }
}

internal class FocusHighlightCache {
    var cachedFillOutline: Outline? = null
        private set

    private var fillSize: Size = Size.Unspecified
    private var fillLayoutDirection: LayoutDirection? = null
    private var fillDensity: Float = Float.NaN
    private var fillShape: Shape? = null

    var cachedStrokeOutline: Outline? = null
        private set

    private var strokeSize: Size = Size.Unspecified
    private var strokeLayoutDirection: LayoutDirection? = null
    private var strokeDensity: Float = Float.NaN
    private var strokeShape: Shape? = null

    var cachedSheenBrush: Brush? = null
        private set

    private var sheenAlpha: Float = Float.NaN
    private var sheenTopAlpha: Float = Float.NaN
    private var sheenBottomAlpha: Float = Float.NaN

    var cachedHaloStroke: Stroke? = null
        private set

    var cachedBorderStroke: Stroke? = null
        private set

    private var cachedStrokePx: Float = Float.NaN
    private var cachedHaloPx: Float = Float.NaN

    fun getOrCreateFillOutline(
        shape: Shape,
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val existing = cachedFillOutline
        if (
            existing != null &&
                fillSize == size &&
                fillLayoutDirection == layoutDirection &&
                fillDensity == density.density &&
                fillShape == shape
        ) {
            return existing
        }
        return shape.createOutline(size, layoutDirection, density).also {
            cachedFillOutline = it
            fillSize = size
            fillLayoutDirection = layoutDirection
            fillDensity = density.density
            fillShape = shape
        }
    }

    fun getOrCreateStrokeOutline(
        shape: Shape,
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val existing = cachedStrokeOutline
        if (
            existing != null &&
                strokeSize == size &&
                strokeLayoutDirection == layoutDirection &&
                strokeDensity == density.density &&
                strokeShape == shape
        ) {
            return existing
        }
        return shape.createOutline(size, layoutDirection, density).also {
            cachedStrokeOutline = it
            strokeSize = size
            strokeLayoutDirection = layoutDirection
            strokeDensity = density.density
            strokeShape = shape
        }
    }

    fun getOrCreateSheenBrush(
        alpha: Float,
        topAlpha: Float = FocusSheenTopAlpha,
        bottomAlpha: Float = FocusSheenBottomAlpha,
    ): Brush {
        val existing = cachedSheenBrush
        if (
            existing != null &&
                sheenAlpha == alpha &&
                sheenTopAlpha == topAlpha &&
                sheenBottomAlpha == bottomAlpha
        ) {
            return existing
        }
        return Brush.verticalGradient(
                colors =
                    listOf(
                        Color.White.copy(alpha = topAlpha * alpha),
                        Color.White.copy(alpha = bottomAlpha * alpha),
                    ),
            )
            .also {
                cachedSheenBrush = it
                sheenAlpha = alpha
                sheenTopAlpha = topAlpha
                sheenBottomAlpha = bottomAlpha
            }
    }

    fun ensureStrokes(strokePx: Float, haloPx: Float) {
        if (
            cachedHaloStroke != null &&
                cachedBorderStroke != null &&
                cachedStrokePx == strokePx &&
                cachedHaloPx == haloPx
        ) {
            return
        }
        cachedHaloStroke = Stroke(width = strokePx + haloPx)
        cachedBorderStroke = Stroke(width = strokePx)
        cachedStrokePx = strokePx
        cachedHaloPx = haloPx
    }
}

private val FocusScaleAnimationSpec =
    spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

private val ClickPressInAnimationSpec =
    tween<Float>(durationMillis = ClickPressInDurationMs, easing = FastOutSlowInEasing)

private val ClickReleaseAnimationSpec =
    spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

private object FocusScaleTraverseKey

internal fun resolveFocusScale(
    widthDp: Float,
    heightDp: Float,
    explicitScale: Float = Float.NaN,
): Float {
    if (!explicitScale.isNaN()) return explicitScale.coerceAtLeast(1f)
    return when {
        widthDp > 0f &&
            heightDp > 0f &&
            widthDp <= SmallControlMaxDp &&
            heightDp <= SmallControlMaxDp -> SmallControlFocusScale
        widthDp >= WideControlMinWidthDp -> WideControlFocusScale
        else -> DefaultCardFocusScale
    }
}

internal fun resolvePressedScale(
    widthDp: Float,
    heightDp: Float,
    explicitScale: Float = Float.NaN,
): Float {
    val focusedScale = resolveFocusScale(widthDp, heightDp, explicitScale)
    return 1f + (focusedScale - 1f) * PressedFocusLiftRetention
}

internal fun resolveFocusPressScale(
    focusedScale: Float,
    pressedScale: Float,
    focusProgress: Float,
    pressProgress: Float,
): Float {
    val clampedFocus = focusProgress.coerceIn(0f, 1f)
    val clampedPress = pressProgress.coerceIn(0f, 1f)
    val activeScale = focusedScale + (pressedScale - focusedScale) * clampedPress
    return 1f + (activeScale - 1f) * clampedFocus
}

private fun Key.isClickKey(): Boolean =
    this == Key.DirectionCenter ||
        this == Key.Enter ||
        this == Key.NumPadEnter ||
        this == Key.Spacebar

internal class FocusPressFeedbackController(private val onSettled: () -> Unit = {}) {
    private val progressAnimatable = Animatable(0f)
    private var animationJob: Job? = null
    private var isAnimating = false
    private var releasePending = false
    private var holdCompleted = false

    var isPressed: Boolean = false
        private set

    val progress: Float
        get() = progressAnimatable.value.coerceIn(0f, 1f)

    val isActive: Boolean
        get() = isPressed || isAnimating || progress > 0f

    fun onPressStart(scope: CoroutineScope) {
        isPressed = true
        isAnimating = true
        releasePending = false
        holdCompleted = false
        animationJob?.cancel()
        animationJob = scope.launch {
            progressAnimatable.animateTo(1f, ClickPressInAnimationSpec)
            delay(ClickFeedbackHoldMs)
            holdCompleted = true
            if (releasePending && !isPressed) {
                releasePending = false
                animateRelease()
            } else {
                isAnimating = false
            }
        }
    }

    fun onPressRelease(scope: CoroutineScope, confirmed: Boolean) {
        if (!isPressed) return
        isPressed = false
        if (!confirmed || holdCompleted || animationJob?.isActive != true) {
            releasePending = false
            if (!confirmed) {
                holdCompleted = false
            }
            isAnimating = true
            animationJob?.cancel()
            animationJob = scope.launch { animateRelease() }
        } else {
            releasePending = true
        }
    }

    fun onFocusLost(scope: CoroutineScope) {
        isPressed = false
        releasePending = false
        holdCompleted = false
        if (progressAnimatable.value > 0f || isAnimating || animationJob?.isActive == true) {
            isAnimating = true
            animationJob?.cancel()
            animationJob = scope.launch {
                progressAnimatable.animateTo(0f, FocusScaleAnimationSpec)
                isAnimating = false
                onSettled()
            }
        }
    }

    fun cancel() {
        isPressed = false
        isAnimating = false
        releasePending = false
        holdCompleted = false
        animationJob?.cancel()
        animationJob = null
    }

    private suspend fun animateRelease() {
        isAnimating = true
        progressAnimatable.animateTo(0f, ClickReleaseAnimationSpec)
        isAnimating = false
        onSettled()
    }
}

internal fun DrawScope.drawFocusHighlight(
    shape: Shape,
    strokeWidth: Dp,
    borderColor: Color,
    alpha: Float,
    pulse: Float = 1f,
    pressProgress: Float = 0f,
    cache: FocusHighlightCache? = null,
    outset: Dp = 0.dp,
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (clampedAlpha <= 0f || size.width <= 0f || size.height <= 0f) return

    val visuals = resolveFocusHighlightVisuals(pulse = pulse, pressProgress = pressProgress)
    val outsetPx = outset.toPx().coerceAtLeast(0f)
    if (outsetPx <= 0f) {
        val fillOutline =
            cache?.getOrCreateFillOutline(shape, size, layoutDirection, this)
                ?: shape.createOutline(size, layoutDirection, this)
        val sheenBrush =
            cache?.getOrCreateSheenBrush(
                alpha = clampedAlpha,
                topAlpha = visuals.sheenTopAlpha,
                bottomAlpha = visuals.sheenBottomAlpha,
            )
                ?: Brush.verticalGradient(
                    colors =
                        listOf(
                            Color.White.copy(alpha = visuals.sheenTopAlpha * clampedAlpha),
                            Color.White.copy(alpha = visuals.sheenBottomAlpha * clampedAlpha),
                        ),
                )
        drawOutline(outline = fillOutline, brush = sheenBrush)
    }

    val strokePx = strokeWidth.toPx()
    val haloPx = DefaultFocusHaloExtra.toPx()
    if (strokePx <= 0f) return

    val insetPx = strokePx / 2f - outsetPx
    inset(insetPx, insetPx) {
        if (size.width <= 0f || size.height <= 0f) return@inset
        val strokeOutline =
            cache?.getOrCreateStrokeOutline(shape, size, layoutDirection, this)
                ?: shape.createOutline(size, layoutDirection, this)
        val haloStroke: Stroke
        val borderStroke: Stroke
        if (cache != null) {
            cache.ensureStrokes(strokePx, haloPx)
            haloStroke = cache.cachedHaloStroke!!
            borderStroke = cache.cachedBorderStroke!!
        } else {
            haloStroke = Stroke(width = strokePx + haloPx)
            borderStroke = Stroke(width = strokePx)
        }
        drawOutline(
            outline = strokeOutline,
            color = DefaultFocusHaloColor.copy(alpha = DefaultFocusHaloColor.alpha * clampedAlpha),
            style = haloStroke,
        )
        if (visuals.glowAlpha > 0f) {
            drawOutline(
                outline = strokeOutline,
                color =
                    borderColor.copy(
                        alpha = borderColor.alpha * visuals.glowAlpha * clampedAlpha,
                    ),
                style = haloStroke,
            )
        }
        drawOutline(
            outline = strokeOutline,
            color =
                borderColor.copy(
                    alpha = borderColor.alpha * visuals.borderAlpha * clampedAlpha,
                ),
            style = borderStroke,
        )
    }
}

class FocusScaleIndication(
    private val delegate: IndicationNodeFactory,
    private val focusedScale: Float = Float.NaN,
) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        FocusScaleIndicationNode(
            delegateNode = delegate.create(interactionSource),
            interactionSource = interactionSource,
            focusedScale = focusedScale,
        )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FocusScaleIndication) return false
        return delegate == other.delegate &&
            focusedScale.toRawBits() == other.focusedScale.toRawBits()
    }

    override fun hashCode(): Int {
        var result = delegate.hashCode()
        result = 31 * result + focusedScale.toRawBits()
        return result
    }
}

private fun CompositionLocalConsumerModifierNode.shouldShowFocusHighlight(): Boolean =
    currentValueOf(LocalIsTelevision) ||
        currentValueOf(LocalInputModeManager).inputMode != InputMode.Touch

private class FocusScaleIndicationNode(
    delegateNode: DelegatableNode,
    private val interactionSource: InteractionSource,
    private val focusedScale: Float,
) : DelegatingNode(), CompositionLocalConsumerModifierNode, DrawModifierNode {

    private var isFocused = false
    private var focusProgress: Animatable<Float, AnimationVector1D>? = null
    private var animationJob: Job? = null
    private var pulseController: FocusOutlinePulseController? = null
    private var pressController: FocusPressFeedbackController? = null
    private var highlightCache: FocusHighlightCache? = null
    private var removeSuppressionListener: (() -> Unit)? = null

    init {
        delegate(delegateNode)
    }

    private fun getOrCreateFocusProgress(): Animatable<Float, AnimationVector1D> =
        focusProgress ?: Animatable(0f).also { focusProgress = it }

    private fun getOrCreatePulseController(): FocusOutlinePulseController =
        pulseController
            ?: FocusOutlinePulseController { if (isAttached) invalidateDraw() }
                .also { pulseController = it }

    private fun getOrCreatePressController(): FocusPressFeedbackController =
        pressController
            ?: FocusPressFeedbackController {
                if (shouldRunPulse()) {
                    getOrCreatePulseController().setActive(true)
                }
            }
                .also { pressController = it }

    private fun getOrCreateHighlightCache(): FocusHighlightCache =
        highlightCache ?: FocusHighlightCache().also { highlightCache = it }

    private fun isPulseSuppressed(): Boolean =
        currentValueOf(LocalFocusPulseSuppression)?.isSuppressed == true

    private fun shouldRunPulse(): Boolean =
        isAttached &&
            isFocused &&
            (focusProgress?.value ?: 0f) >= 1f &&
            pressController?.isActive != true &&
            !hasActiveFocusScaleAncestor() &&
            shouldShowFocusHighlight() &&
            !isPulseSuppressed()

    private fun syncSuppressionListener(active: Boolean) {
        if (!active) {
            removeSuppressionListener?.invoke()
            removeSuppressionListener = null
            return
        }
        if (removeSuppressionListener != null) return
        val suppression = currentValueOf(LocalFocusPulseSuppression) ?: return
        removeSuppressionListener = suppression.addListener { suppressed ->
            if (!isAttached) return@addListener
            if (suppressed) {
                pulseController?.stop()
                invalidateDraw()
            } else if (shouldRunPulse()) {
                getOrCreatePulseController().setActive(true)
            }
        }
    }

    override fun onAttach() {
        coroutineScope.launch {
            val activeFocus = mutableSetOf<FocusInteraction.Focus>()
            val activePresses = mutableSetOf<PressInteraction.Press>()
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> activeFocus.add(interaction)
                    is FocusInteraction.Unfocus -> activeFocus.remove(interaction.focus)
                    is PressInteraction.Press -> {
                        val wasPressed = activePresses.isNotEmpty()
                        activePresses.add(interaction)
                        if (
                            !wasPressed &&
                                isFocused &&
                                !hasActiveFocusScaleAncestor() &&
                                shouldShowFocusHighlight()
                        ) {
                            pulseController?.stop()
                            getOrCreatePressController().onPressStart(coroutineScope)
                            invalidateDraw()
                        }
                    }
                    is PressInteraction.Release -> {
                        if (activePresses.remove(interaction.press) && activePresses.isEmpty()) {
                            pressController?.onPressRelease(coroutineScope, confirmed = true)
                            invalidateDraw()
                        }
                    }
                    is PressInteraction.Cancel -> {
                        if (activePresses.remove(interaction.press) && activePresses.isEmpty()) {
                            pressController?.onPressRelease(coroutineScope, confirmed = false)
                            invalidateDraw()
                        }
                    }
                }
                val focused = activeFocus.isNotEmpty()
                if (isFocused != focused) {
                    isFocused = focused
                    syncSuppressionListener(focused)
                    val hasExplicitScaleAncestor = focused && hasActiveFocusScaleAncestor()
                    val target = if (focused && !hasExplicitScaleAncestor) 1f else 0f
                    if (target == 0f) {
                        pulseController?.stop()
                        activePresses.clear()
                        pressController?.onFocusLost(coroutineScope)
                    }
                    animateProgressTo(target)
                    invalidateDraw()
                }
            }
        }
    }

    private fun hasActiveFocusScaleAncestor(): Boolean =
        (findNearestAncestor(FocusScaleTraverseKey) as? FocusScaleNode)?.isFocused == true

    override fun onDetach() {
        syncSuppressionListener(false)
        animationJob?.cancel()
        animationJob = null
        pulseController?.stop()
        pulseController = null
        pressController?.cancel()
        pressController = null
        highlightCache = null
        isFocused = false
        focusProgress = null
    }

    private fun animateProgressTo(target: Float) {
        if (!isAttached) return
        val existing = focusProgress
        if (target == 0f && existing == null) return
        val animatable = getOrCreateFocusProgress()
        if (animatable.targetValue == target) return
        animationJob?.cancel()
        animationJob = coroutineScope.launch {
            animatable.animateTo(target, FocusScaleAnimationSpec)
            if (target >= 1f && shouldRunPulse()) {
                getOrCreatePulseController().setActive(true)
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val progress = focusProgress?.value?.coerceIn(0f, 1f) ?: 0f
        if (!isFocused && progress <= 0f) {
            drawContent()
            return
        }
        val pressProgress = pressController?.progress ?: 0f
        val pressActive = pressController?.isActive == true
        val showHighlight = !hasActiveFocusScaleAncestor() && shouldShowFocusHighlight()
        if (!showHighlight || isPulseSuppressed() || pressActive) {
            pulseController?.stop()
        } else if (isFocused && progress >= 1f) {
            getOrCreatePulseController().setActive(true)
        }
        if (progress <= 0f || !showHighlight) {
            drawContent()
            return
        }

        val widthDp = size.width.toDp().value
        val heightDp = size.height.toDp().value
        val targetScale = resolveFocusScale(widthDp, heightDp, focusedScale)
        val pressedScale = resolvePressedScale(widthDp, heightDp, focusedScale)
        val currentScale =
            resolveFocusPressScale(
                focusedScale = targetScale,
                pressedScale = pressedScale,
                focusProgress = progress,
                pressProgress = pressProgress,
            )
        val effectivePress = pressProgress * progress
        val fallbackShape =
            if (
                widthDp > 0f &&
                    heightDp > 0f &&
                    widthDp <= SmallControlMaxDp &&
                    heightDp <= SmallControlMaxDp &&
                    abs(widthDp - heightDp) <= 4f
            ) {
                CircleShape
            } else {
                DefaultFocusShape
            }
        val cache = getOrCreateHighlightCache()
        val pulse = pulseController?.pulse ?: 1f

        if (currentScale != 1f) {
            scale(currentScale, currentScale) {
                this@draw.drawContent()
                drawFocusHighlight(
                    shape = fallbackShape,
                    strokeWidth = DefaultFocusStrokeWidth,
                    borderColor = DefaultFocusBorderColor,
                    alpha = progress,
                    pulse = pulse,
                    pressProgress = effectivePress,
                    cache = cache,
                )
            }
        } else {
            drawContent()
            drawFocusHighlight(
                shape = fallbackShape,
                strokeWidth = DefaultFocusStrokeWidth,
                borderColor = DefaultFocusBorderColor,
                alpha = progress,
                pulse = pulse,
                pressProgress = effectivePress,
                cache = cache,
            )
        }
    }
}

fun Modifier.focusScale(focusedScale: Float = Float.NaN): Modifier =
    this then
        FocusScaleElement(
            shape = DefaultFocusShape,
            strokeWidth = DefaultFocusStrokeWidth,
            color = Color.Unspecified,
            focusedScale = focusedScale,
            outset = 0.dp,
        )

fun Modifier.focusOutline(
    shape: Shape = DefaultFocusShape,
    strokeWidth: Dp = DefaultFocusStrokeWidth,
    color: Color = Color.Unspecified,
    focusedScale: Float = Float.NaN,
    outset: Dp = 0.dp,
): Modifier =
    this then
        FocusScaleElement(
            shape = shape,
            strokeWidth = strokeWidth,
            color = color,
            focusedScale = focusedScale,
            outset = outset,
        )

private data class FocusScaleElement(
    val shape: Shape,
    val strokeWidth: Dp,
    val color: Color,
    val focusedScale: Float,
    val outset: Dp,
) : ModifierNodeElement<FocusScaleNode>() {

    override fun create(): FocusScaleNode =
        FocusScaleNode(
            shape = shape,
            strokeWidth = strokeWidth,
            color = color,
            focusedScale = focusedScale,
            outset = outset,
        )

    override fun update(node: FocusScaleNode) {
        val visualChanged =
            node.shape != shape ||
                node.strokeWidth != strokeWidth ||
                node.color != color ||
                node.focusedScale.toRawBits() != focusedScale.toRawBits() ||
                node.outset != outset
        node.shape = shape
        node.strokeWidth = strokeWidth
        node.color = color
        node.focusedScale = focusedScale
        node.outset = outset
        if (visualChanged) {
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "focusScale"
        properties["shape"] = shape
        properties["strokeWidth"] = strokeWidth
        properties["color"] = color
        properties["focusedScale"] = focusedScale
        properties["outset"] = outset
    }
}

private class FocusScaleNode(
    var shape: Shape,
    var strokeWidth: Dp,
    var color: Color,
    var focusedScale: Float,
    var outset: Dp,
) :
    Modifier.Node(),
    CompositionLocalConsumerModifierNode,
    FocusEventModifierNode,
    KeyInputModifierNode,
    PointerInputModifierNode,
    LayoutModifierNode,
    DrawModifierNode,
    TraversableNode {

    override val traverseKey: Any = FocusScaleTraverseKey

    var isFocused: Boolean = false
        private set

    private var focusProgress: Animatable<Float, AnimationVector1D>? = null
    private var animationJob: Job? = null
    private var pulseController: FocusOutlinePulseController? = null
    private var pressController: FocusPressFeedbackController? = null
    private var activePressedKeys: MutableSet<Key>? = null
    private var activePointerId: PointerId? = null
    private var highlightCache: FocusHighlightCache? = null
    private var removeSuppressionListener: (() -> Unit)? = null

    private fun getOrCreateFocusProgress(): Animatable<Float, AnimationVector1D> =
        focusProgress ?: Animatable(0f).also { focusProgress = it }

    private fun getOrCreatePulseController(): FocusOutlinePulseController =
        pulseController
            ?: FocusOutlinePulseController { if (isAttached) invalidateDraw() }
                .also { pulseController = it }

    private fun getOrCreatePressController(): FocusPressFeedbackController =
        pressController
            ?: FocusPressFeedbackController {
                if (shouldRunPulse()) {
                    getOrCreatePulseController().setActive(true)
                }
            }
                .also { pressController = it }

    private fun getOrCreateHighlightCache(): FocusHighlightCache =
        highlightCache ?: FocusHighlightCache().also { highlightCache = it }

    private fun isPulseSuppressed(): Boolean =
        currentValueOf(LocalFocusPulseSuppression)?.isSuppressed == true

    private fun shouldRunPulse(): Boolean =
        isAttached &&
            isFocused &&
            (focusProgress?.value ?: 0f) >= 1f &&
            pressController?.isActive != true &&
            shouldShowFocusHighlight() &&
            !isPulseSuppressed()

    private fun startPressFeedback() {
        if (!isAttached) return
        pulseController?.stop()
        getOrCreatePressController().onPressStart(coroutineScope)
        invalidateDraw()
    }

    private fun releasePressFeedback(confirmed: Boolean) {
        if (!isAttached) return
        pressController?.onPressRelease(coroutineScope, confirmed = confirmed)
        invalidateDraw()
    }

    override fun onPreKeyEvent(event: KeyEvent): Boolean {
        if (!event.key.isClickKey()) return false
        when (event.type) {
            KeyEventType.KeyDown -> {
                if (
                    !isFocused ||
                        !shouldShowFocusHighlight() ||
                        event.nativeKeyEvent.repeatCount != 0
                ) {
                    return false
                }
                val keys = activePressedKeys ?: mutableSetOf<Key>().also { activePressedKeys = it }
                val wasPressed = keys.isNotEmpty() || activePointerId != null
                if (keys.add(event.key) && !wasPressed) {
                    startPressFeedback()
                }
            }
            KeyEventType.KeyUp -> {
                if (
                    activePressedKeys?.remove(event.key) == true &&
                        activePressedKeys.isNullOrEmpty() &&
                        activePointerId == null
                ) {
                    val confirmed =
                        isFocused && shouldShowFocusHighlight() && !event.nativeKeyEvent.isCanceled
                    releasePressFeedback(confirmed = confirmed)
                }
            }
        }
        return false
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = false

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass != PointerEventPass.Final) return
        when (pointerEvent.type) {
            PointerEventType.Press -> {
                if (activePointerId == null && isFocused && shouldShowFocusHighlight()) {
                    val downChange =
                        pointerEvent.changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                            ?: return
                    activePointerId = downChange.id
                    if (activePressedKeys.isNullOrEmpty()) {
                        startPressFeedback()
                    }
                }
            }
            PointerEventType.Move -> {
                val pointerId = activePointerId ?: return
                val change = pointerEvent.changes.firstOrNull { it.id == pointerId }
                val insideBounds =
                    change != null &&
                        change.position.x in 0f..bounds.width.toFloat() &&
                        change.position.y in 0f..bounds.height.toFloat()
                if (change == null || !change.pressed || change.isConsumed || !insideBounds) {
                    activePointerId = null
                    if (activePressedKeys.isNullOrEmpty()) {
                        releasePressFeedback(confirmed = false)
                    }
                }
            }
            PointerEventType.Release -> {
                val pointerId = activePointerId ?: return
                val change = pointerEvent.changes.firstOrNull { it.id == pointerId }
                if (change == null || change.changedToUpIgnoreConsumed() || !change.pressed) {
                    activePointerId = null
                    val insideBounds =
                        change != null &&
                            change.position.x in 0f..bounds.width.toFloat() &&
                            change.position.y in 0f..bounds.height.toFloat()
                    if (activePressedKeys.isNullOrEmpty()) {
                        releasePressFeedback(confirmed = insideBounds)
                    }
                }
            }
        }
    }

    override fun onCancelPointerInput() {
        if (activePointerId != null) {
            activePointerId = null
            if (activePressedKeys.isNullOrEmpty()) {
                releasePressFeedback(confirmed = false)
            }
        }
    }

    private fun syncSuppressionListener(active: Boolean) {
        if (!active) {
            removeSuppressionListener?.invoke()
            removeSuppressionListener = null
            return
        }
        if (removeSuppressionListener != null) return
        val suppression = currentValueOf(LocalFocusPulseSuppression) ?: return
        removeSuppressionListener = suppression.addListener { suppressed ->
            if (!isAttached) return@addListener
            if (suppressed) {
                pulseController?.stop()
                invalidateDraw()
            } else if (shouldRunPulse()) {
                getOrCreatePulseController().setActive(true)
            }
        }
    }

    override fun onFocusEvent(focusState: FocusState) {
        val focused = focusState.isFocused
        if (isFocused != focused) {
            isFocused = focused
            if (isAttached) {
                syncSuppressionListener(focused)
            }
            if (!focused) {
                pulseController?.stop()
                activePressedKeys?.clear()
                activePointerId = null
                if (isAttached) {
                    pressController?.onFocusLost(coroutineScope)
                }
            }
            invalidatePlacement()
            invalidateDraw()
            refreshFocusProgress()
        }
    }

    private fun refreshFocusProgress() {
        val target = if (isFocused) 1f else 0f
        if (!isAttached) return
        val existing = focusProgress
        if (target == 0f && existing == null) return
        val animatable = getOrCreateFocusProgress()
        if (animatable.targetValue == target) return
        animationJob?.cancel()
        animationJob = coroutineScope.launch {
            animatable.animateTo(target, FocusScaleAnimationSpec)
            if (target >= 1f && shouldRunPulse()) {
                getOrCreatePulseController().setActive(true)
            }
        }
    }

    override fun onDetach() {
        syncSuppressionListener(false)
        animationJob?.cancel()
        animationJob = null
        pulseController?.stop()
        pulseController = null
        activePressedKeys?.clear()
        activePressedKeys = null
        activePointerId = null
        pressController?.cancel()
        pressController = null
        highlightCache = null
        isFocused = false
        focusProgress = null
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val liftZIndex = isFocused && shouldShowFocusHighlight()
        // Lift the focused node in z-order without scaling the layout layer so LayoutCoordinates
        // remain invariant across focus transitions and never trigger BringIntoView scroll bounce.
        return layout(placeable.width, placeable.height) {
            placeable.place(x = 0, y = 0, zIndex = if (liftZIndex) 1f else 0f)
        }
    }

    override fun ContentDrawScope.draw() {
        val progress = focusProgress?.value?.coerceIn(0f, 1f) ?: 0f
        if (!isFocused && progress <= 0f) {
            drawContent()
            return
        }
        val pressProgress = pressController?.progress ?: 0f
        val pressActive = pressController?.isActive == true
        val showHighlight = shouldShowFocusHighlight()
        if (!showHighlight || isPulseSuppressed() || pressActive) {
            pulseController?.stop()
        } else if (isFocused && progress >= 1f) {
            getOrCreatePulseController().setActive(true)
        }
        if (progress <= 0f || !showHighlight) {
            drawContent()
            return
        }

        val widthDp = size.width.toDp().value
        val heightDp = size.height.toDp().value
        val targetScale = resolveFocusScale(widthDp, heightDp, focusedScale)
        val pressedScale = resolvePressedScale(widthDp, heightDp, focusedScale)
        val currentScale =
            resolveFocusPressScale(
                focusedScale = targetScale,
                pressedScale = pressedScale,
                focusProgress = progress,
                pressProgress = pressProgress,
            )
        val effectivePress = pressProgress * progress
        val borderColor = if (color == Color.Unspecified) DefaultFocusBorderColor else color
        val cache = getOrCreateHighlightCache()
        val pulse = pulseController?.pulse ?: 1f

        if (currentScale != 1f) {
            scale(currentScale, currentScale) {
                this@draw.drawContent()
                drawFocusHighlight(
                    shape = shape,
                    strokeWidth = strokeWidth,
                    borderColor = borderColor,
                    alpha = progress,
                    pulse = pulse,
                    pressProgress = effectivePress,
                    cache = cache,
                    outset = outset,
                )
            }
        } else {
            drawContent()
            drawFocusHighlight(
                shape = shape,
                strokeWidth = strokeWidth,
                borderColor = borderColor,
                alpha = progress,
                pulse = pulse,
                pressProgress = effectivePress,
                cache = cache,
                outset = outset,
            )
        }
    }
}
