package com.makd.afinity.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.ui.player.components.BufferingIndicator
import com.makd.afinity.ui.theme.focusOutline
import com.makd.afinity.ui.theme.isDarkSurface
import com.makd.afinity.ui.utils.rememberTvInitialFocusRequester

@Composable
fun TransportControls(
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    isPlaying: Boolean,
    isBuffering: Boolean,
    elapsedLabel: String,
    totalLabel: String,
    onSeek: (Float) -> Unit,
    onPlayPauseClick: () -> Unit,
    onSkipBackward: () -> Unit,
    onSkipForward: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    bufferedPosition: Float = 0f,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    previousContentDescription: String? = null,
    nextContentDescription: String? = null,
    seekBackwardContentDescription: String? = null,
    seekForwardContentDescription: String? = null,
    @DrawableRes seekBackwardIcon: Int = R.drawable.ic_rewind_backward_30,
    @DrawableRes seekForwardIcon: Int = R.drawable.ic_rewind_forward_30,
    playContentDescription: String? = null,
    pauseContentDescription: String? = null,
    timeRowCenter: (@Composable () -> Unit)? = null,
    requestInitialTvFocus: Boolean = true,
) {
    var sliderValue by remember(position) { mutableFloatStateOf(position) }
    var isDragging by remember { mutableStateOf(false) }
    var isSeekBarFocused by remember { mutableStateOf(false) }

    val isDark = isDarkSurface()
    val trackColor = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    val inactiveBaseColor = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
    val bufferedBaseColor = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    val seekBarStyle =
        rememberTransportSeekBarStyle(
            isFocused = isSeekBarFocused,
            isDragging = isDragging,
            isDark = isDark,
            activeBaseColor = trackColor,
            inactiveBaseColor = inactiveBaseColor,
            bufferedBaseColor = bufferedBaseColor,
        )
    val playPauseFocusRequester = rememberTvInitialFocusRequester(enabled = requestInitialTvFocus)
    val primaryControlTint = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryControlTint =
        if (isDark) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
    val playButtonBg = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    val playButtonTint = if (isDark) Color.Black else MaterialTheme.colorScheme.onPrimary
    val timeLabelColor =
        if (isDark) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant

    val seekState = remember(range) { SliderState(trackRange = range) }
    seekState.value = if (isDragging) sliderValue else position

    Column(modifier = modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.CenterStart) {
            Slider(
                state = seekState,
                onValueChange = { value ->
                    sliderValue = value
                    isDragging = true
                },
                onValueChangeFinished = {
                    onSeek(sliderValue)
                    isDragging = false
                },
                modifier =
                    Modifier.fillMaxWidth().onFocusChanged {
                        isSeekBarFocused = it.isFocused || it.hasFocus
                    },
                colors =
                    SliderDefaults.colors(
                        thumbColor = seekBarStyle.dotColor,
                        activeTrackColor = seekBarStyle.activeTrackColor,
                        inactiveTrackColor = seekBarStyle.inactiveTrackColor,
                    ),
                thumb = { TransportSeekBarThumb(style = seekBarStyle) },
                track = { sliderState ->
                    Canvas(modifier = Modifier.fillMaxWidth().height(seekBarStyle.trackHeight)) {
                        val thumbRadiusPx = if (seekBarStyle.useTvTrackBounds) 0f else 8.dp.toPx()
                        val trackEnd = size.width - thumbRadiusPx
                        val trackRange = trackEnd - thumbRadiusPx
                        val h = size.height
                        val cornerR = CornerRadius(h / 2f, h / 2f)
                        val rangeSpan =
                            (sliderState.trackRange.endInclusive - sliderState.trackRange.start)
                                .coerceAtLeast(1f)
                        val progress =
                            (sliderState.value - sliderState.trackRange.start) / rangeSpan
                        val thumbCenterX = thumbRadiusPx + progress * trackRange

                        drawRoundRect(
                            color = seekBarStyle.inactiveTrackColor,
                            topLeft = Offset(thumbRadiusPx, 0f),
                            size = Size(trackRange, h),
                            cornerRadius = cornerR,
                        )

                        val bufferedFraction =
                            ((bufferedPosition - sliderState.trackRange.start) / rangeSpan)
                                .coerceIn(0f, 1f)
                        val bufferedEndX =
                            (thumbRadiusPx + bufferedFraction * trackRange).coerceAtMost(trackEnd)
                        if (bufferedEndX > thumbCenterX) {
                            drawRoundRect(
                                color = seekBarStyle.bufferedTrackColor,
                                topLeft = Offset(thumbCenterX, 0f),
                                size = Size(bufferedEndX - thumbCenterX, h),
                                cornerRadius = cornerR,
                            )
                        }

                        drawRoundRect(
                            color = seekBarStyle.activeTrackColor,
                            topLeft = Offset(thumbRadiusPx, 0f),
                            size = Size((thumbCenterX - thumbRadiusPx).coerceAtLeast(0f), h),
                            cornerRadius = cornerR,
                        )
                    }
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = elapsedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = timeLabelColor,
            )
            timeRowCenter?.invoke()
            Text(
                text = totalLabel,
                style = MaterialTheme.typography.labelSmall,
                color = timeLabelColor,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = previousEnabled,
                modifier = Modifier.focusOutline(CircleShape),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_player_skip_back),
                    contentDescription = previousContentDescription,
                    tint = secondaryControlTint,
                    modifier = Modifier.size(28.dp),
                )
            }

            IconButton(onClick = onSkipBackward, modifier = Modifier.focusOutline(CircleShape)) {
                Icon(
                    painter = painterResource(seekBackwardIcon),
                    contentDescription = seekBackwardContentDescription,
                    tint = primaryControlTint,
                    modifier = Modifier.size(34.dp),
                )
            }

            Surface(
                onClick = onPlayPauseClick,
                shape = RoundedCornerShape(28.dp),
                color = playButtonBg,
                modifier =
                    Modifier.size(76.dp)
                        .then(
                            if (playPauseFocusRequester != null) {
                                Modifier.focusRequester(playPauseFocusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .focusOutline(
                            shape = RoundedCornerShape(34.dp),
                            focusedScale = 1.10f,
                            outset = 6.dp,
                        ),
                shadowElevation = 8.dp,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    if (isBuffering && isPlaying) {
                        BufferingIndicator(
                            size = 32.dp,
                            strokeWidth = 3.dp,
                            color = if (isDark) accentColor else playButtonTint,
                        )
                    } else {
                        Icon(
                            painter =
                                if (isPlaying) painterResource(R.drawable.ic_player_pause_filled)
                                else painterResource(R.drawable.ic_player_play_filled),
                            contentDescription =
                                if (isPlaying) pauseContentDescription else playContentDescription,
                            tint = playButtonTint,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
            }

            IconButton(onClick = onSkipForward, modifier = Modifier.focusOutline(CircleShape)) {
                Icon(
                    painter = painterResource(seekForwardIcon),
                    contentDescription = seekForwardContentDescription,
                    tint = primaryControlTint,
                    modifier = Modifier.size(34.dp),
                )
            }

            IconButton(
                onClick = onNext,
                enabled = nextEnabled,
                modifier = Modifier.focusOutline(CircleShape),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_player_skip_forward),
                    contentDescription = nextContentDescription,
                    tint = secondaryControlTint,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
