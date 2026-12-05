package com.makd.afinity.ui.player.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BarSpecs = listOf(0.85f to 420, 1.0f to 340, 0.75f to 480)
private const val PAUSED_FRACTION = 0.3f

/** Three-bar animated equalizer indicator drawn in the draw phase without per-frame relayout. */
@Composable
fun EqualizerIndicator(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val barStates: List<State<Float>> =
        if (!isPlaying) {
            remember { BarSpecs.map { mutableFloatStateOf(PAUSED_FRACTION) } }
        } else {
            val transition = rememberInfiniteTransition(label = "equalizer")
            BarSpecs.mapIndexed { index, (peak, durationMs) ->
                transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = peak,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = durationMs, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "bar_$index",
                )
            }
        }

    Canvas(modifier = modifier.size(width = 18.dp, height = 22.dp)) {
        val barWidth = 4.dp.toPx()
        val gap = 3.dp.toPx()
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        barStates.forEachIndexed { index, fractionState ->
            val barHeight = size.height * fractionState.value
            drawRoundRect(
                color = color,
                topLeft = Offset(x = index * (barWidth + gap), y = size.height - barHeight),
                size = Size(width = barWidth, height = barHeight),
                cornerRadius = radius,
            )
        }
    }
}
