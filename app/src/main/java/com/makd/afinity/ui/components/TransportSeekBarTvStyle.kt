package com.makd.afinity.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.ui.utils.LocalIsTelevision

internal const val TRANSPORT_SEEK_BAR_DOT_TEST_TAG = "transport_seek_bar_dot"
internal const val TRANSPORT_SEEK_BAR_FOCUS_RING_TEST_TAG = "transport_seek_bar_focus_ring"
private const val TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS = 150

@Immutable
internal data class TransportSeekBarTargetStyle(
    val useTvTrackBounds: Boolean,
    val thumbContainerSize: Dp,
    val dotSize: Dp,
    val dotAlpha: Float,
    val haloAlpha: Float,
    val ringAlpha: Float,
    val trackHeight: Dp,
    val activeTrackAlpha: Float,
    val inactiveTrackAlpha: Float,
    val bufferedTrackAlpha: Float,
)

@Immutable
internal data class TransportSeekBarVisualStyle(
    val useTvTrackBounds: Boolean,
    val thumbContainerSize: Dp,
    val dotSize: Dp,
    val dotColor: Color,
    val haloAlpha: Float,
    val ringAlpha: Float,
    val trackHeight: Dp,
    val activeTrackColor: Color,
    val inactiveTrackColor: Color,
    val bufferedTrackColor: Color,
)

internal fun resolveTransportSeekBarTargetStyle(
    isTelevision: Boolean,
    isNonTouchInput: Boolean,
    isFocused: Boolean,
    isDragging: Boolean,
    isDark: Boolean,
): TransportSeekBarTargetStyle =
    when {
        (isTelevision && (isFocused || isDragging)) ||
            (!isTelevision && isNonTouchInput && isFocused) ->
            TransportSeekBarTargetStyle(
                useTvTrackBounds = true,
                thumbContainerSize = 28.dp,
                dotSize = 18.dp,
                dotAlpha = 1f,
                haloAlpha = 0.28f,
                ringAlpha = 1f,
                trackHeight = 6.dp,
                activeTrackAlpha = 1f,
                inactiveTrackAlpha = 0.45f,
                bufferedTrackAlpha = 0.70f,
            )
        isTelevision ->
            TransportSeekBarTargetStyle(
                useTvTrackBounds = true,
                thumbContainerSize = 28.dp,
                dotSize = 10.dp,
                dotAlpha = 0.72f,
                haloAlpha = 0f,
                ringAlpha = 0f,
                trackHeight = 3.dp,
                activeTrackAlpha = 0.55f,
                inactiveTrackAlpha = 0.20f,
                bufferedTrackAlpha = 0.35f,
            )
        // Keep unfocused non-TV rendering (including keyboard-mode previews) identical to the
        // touch baseline so phone/tablet layouts and screenshot references remain unchanged.
        else ->
            TransportSeekBarTargetStyle(
                useTvTrackBounds = false,
                thumbContainerSize = 16.dp,
                dotSize = 16.dp,
                dotAlpha = 1f,
                haloAlpha = 0f,
                ringAlpha = 0f,
                trackHeight = 2.dp,
                activeTrackAlpha = 1f,
                inactiveTrackAlpha = if (isDark) 0.2f else 0.15f,
                bufferedTrackAlpha = if (isDark) 0.4f else 0.35f,
            )
    }

@Composable
internal fun rememberTransportSeekBarStyle(
    isFocused: Boolean,
    isDragging: Boolean,
    isDark: Boolean,
    activeBaseColor: Color,
    inactiveBaseColor: Color,
    bufferedBaseColor: Color,
): TransportSeekBarVisualStyle {
    val isTelevision = LocalIsTelevision.current
    val isNonTouchInput = LocalInputModeManager.current.inputMode != InputMode.Touch
    val target =
        resolveTransportSeekBarTargetStyle(
            isTelevision = isTelevision,
            isNonTouchInput = isNonTouchInput,
            isFocused = isFocused,
            isDragging = isDragging,
            isDark = isDark,
        )

    val trackHeight by
        animateDpAsState(
            targetValue = target.trackHeight,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarTrackHeight",
        )
    val dotSize by
        animateDpAsState(
            targetValue = target.dotSize,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarDotSize",
        )
    val dotAlpha by
        animateFloatAsState(
            targetValue = target.dotAlpha,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarDotAlpha",
        )
    val haloAlpha by
        animateFloatAsState(
            targetValue = target.haloAlpha,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarHaloAlpha",
        )
    val ringAlpha by
        animateFloatAsState(
            targetValue = target.ringAlpha,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarRingAlpha",
        )
    val activeTrackAlpha by
        animateFloatAsState(
            targetValue = target.activeTrackAlpha,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarActiveTrackAlpha",
        )
    val inactiveTrackAlpha by
        animateFloatAsState(
            targetValue = target.inactiveTrackAlpha,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarInactiveTrackAlpha",
        )
    val bufferedTrackAlpha by
        animateFloatAsState(
            targetValue = target.bufferedTrackAlpha,
            animationSpec = tween(TRANSPORT_SEEK_BAR_FOCUS_ANIM_MS),
            label = "transportSeekBarBufferedTrackAlpha",
        )

    return TransportSeekBarVisualStyle(
        useTvTrackBounds = target.useTvTrackBounds,
        thumbContainerSize = target.thumbContainerSize,
        dotSize = dotSize,
        dotColor = activeBaseColor.copy(alpha = dotAlpha),
        haloAlpha = haloAlpha,
        ringAlpha = ringAlpha,
        trackHeight = trackHeight,
        activeTrackColor = activeBaseColor.copy(alpha = activeTrackAlpha),
        inactiveTrackColor = inactiveBaseColor.copy(alpha = inactiveTrackAlpha),
        bufferedTrackColor = bufferedBaseColor.copy(alpha = bufferedTrackAlpha),
    )
}

@Composable
internal fun TransportSeekBarThumb(
    style: TransportSeekBarVisualStyle,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(style.thumbContainerSize),
        contentAlignment = Alignment.Center,
    ) {
        if (style.haloAlpha > 0f || style.ringAlpha > 0f) {
            Canvas(
                modifier = Modifier.fillMaxSize().testTag(TRANSPORT_SEEK_BAR_FOCUS_RING_TEST_TAG),
            ) {
                val haloStrokePx = 4.dp.toPx()
                val ringStrokePx = 2.dp.toPx()
                val ringRadius = (size.minDimension / 2f - haloStrokePx / 2f).coerceAtLeast(0f)
                if (style.haloAlpha > 0f) {
                    drawCircle(color = style.activeTrackColor.copy(alpha = style.haloAlpha))
                }
                if (style.ringAlpha > 0f && ringRadius > 0f) {
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.65f * style.ringAlpha),
                        radius = ringRadius,
                        style = Stroke(width = haloStrokePx),
                    )
                    drawCircle(
                        color = style.activeTrackColor.copy(alpha = style.ringAlpha),
                        radius = ringRadius,
                        style = Stroke(width = ringStrokePx),
                    )
                }
            }
        }
        Box(
            modifier =
                Modifier.testTag(TRANSPORT_SEEK_BAR_DOT_TEST_TAG)
                    .size(style.dotSize)
                    .background(style.dotColor, CircleShape),
        )
    }
}
