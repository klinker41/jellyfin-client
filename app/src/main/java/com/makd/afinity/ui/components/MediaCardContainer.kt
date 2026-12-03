package com.makd.afinity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.makd.afinity.ui.theme.focusOutline

/**
 * Lightweight clickable media card surface that preserves Material 3 [ripple] click feedback (touch
 * ripple and focus state layer) and TV [focusOutline] without Material 3 Card's extra
 * Surface/Column/elevation layers or a redundant `FocusScaleIndicationNode`.
 */
@Composable
internal fun MediaCardContainer(
    onClick: () -> Unit,
    shape: Shape,
    containerColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .focusOutline(shape)
                .background(containerColor, shape)
                .clip(shape)
                .clickable(
                    interactionSource = null,
                    indication = ripple(),
                    onClick = onClick,
                ),
        content = content,
    )
}
