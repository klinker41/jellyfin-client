package com.makd.afinity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.ui.theme.PauseFocusPulseWhileScrolling
import com.makd.afinity.ui.theme.focusOutline
import com.makd.afinity.ui.utils.LocalIsTelevision

private val TvScrollerWidth = 44.dp
private val DefaultScrollerWidth = 32.dp
private val TvItemHorizontalPadding = 7.dp
private val DefaultItemHorizontalPadding = 2.dp
private val ScrollerVerticalContentPadding = 8.dp
private val TvItemSpacing = 3.dp
private val DefaultItemSpacing = 2.dp
private val TvItemMinHeight = 24.dp
private val FocusOutlineStrokeWidth = 2.dp
private const val TvFocusedScale = 1.14f
private const val DefaultFocusedScale = 1.06f
private const val SelectedUnfocusedContainerAlpha = 0.16f

@Immutable
internal data class AlphabetLetterStyle(
    val containerColor: Color,
    val contentColor: Color,
    val fontWeight: FontWeight,
)

internal fun resolveAlphabetLetterStyle(
    isSelected: Boolean,
    isFocused: Boolean,
    showFocusHighlight: Boolean,
    colorScheme: ColorScheme,
): AlphabetLetterStyle {
    val isHighlightedFocused = isFocused && showFocusHighlight
    return when {
        isHighlightedFocused && isSelected ->
            AlphabetLetterStyle(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        isHighlightedFocused ->
            AlphabetLetterStyle(
                containerColor = colorScheme.surfaceContainerHighest,
                contentColor = colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
        isSelected ->
            AlphabetLetterStyle(
                containerColor = colorScheme.primary.copy(alpha = SelectedUnfocusedContainerAlpha),
                contentColor = colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        else ->
            AlphabetLetterStyle(
                containerColor = Color.Transparent,
                contentColor = colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
    }
}

@Composable
fun AlphabetScroller(
    selectedLetter: String?,
    onLetterSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val letters = remember { listOf("#") + ('A'..'Z').map { it.toString() } }
    val listState = rememberLazyListState()
    val isTelevision = LocalIsTelevision.current
    val showFocusHighlight =
        isTelevision || LocalInputModeManager.current.inputMode != InputMode.Touch

    PauseFocusPulseWhileScrolling(listState)

    LazyColumn(
        state = listState,
        modifier = modifier.width(if (isTelevision) TvScrollerWidth else DefaultScrollerWidth),
        contentPadding =
            PaddingValues(
                horizontal =
                    if (isTelevision) TvItemHorizontalPadding else DefaultItemHorizontalPadding,
                vertical = ScrollerVerticalContentPadding,
            ),
        verticalArrangement =
            Arrangement.spacedBy(if (isTelevision) TvItemSpacing else DefaultItemSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(items = letters, key = { it }) { letter ->
            AlphabetScrollerItem(
                letter = letter,
                isSelected = selectedLetter == letter,
                isTelevision = isTelevision,
                showFocusHighlight = showFocusHighlight,
                onClick = { onLetterSelected(letter) },
            )
        }
    }
}

@Composable
private fun AlphabetScrollerItem(
    letter: String,
    isSelected: Boolean,
    isTelevision: Boolean,
    showFocusHighlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val style =
        resolveAlphabetLetterStyle(
            isSelected = isSelected,
            isFocused = isFocused,
            showFocusHighlight = showFocusHighlight,
            colorScheme = MaterialTheme.colorScheme,
        )

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = if (isTelevision) TvItemMinHeight else Dp.Unspecified)
                .focusOutline(
                    shape = CircleShape,
                    strokeWidth = FocusOutlineStrokeWidth,
                    focusedScale = if (isTelevision) TvFocusedScale else DefaultFocusedScale,
                )
                .onFocusChanged { isFocused = it.isFocused }
                .background(color = style.containerColor, shape = CircleShape)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Text(
            text = letter,
            style =
                (if (isTelevision) MaterialTheme.typography.labelMedium
                    else MaterialTheme.typography.labelSmall)
                    .copy(fontWeight = style.fontWeight),
            color = style.contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
}
