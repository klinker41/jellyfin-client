package com.makd.afinity.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.makd.afinity.ui.utils.tvFocusRing

/**
 * Lightweight clickable media card surface that preserves Material 3 [ripple] click feedback and
 * upstream TV [tvFocusRing] without Material 3 Card's extra Surface/Column/elevation layers.
 */
@Composable
internal fun MediaCardContainer(
    onClick: () -> Unit,
    shape: Shape,
    containerColor: Color,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val clickModifier =
        if (onLongClick != null) {
            Modifier.semantics { if (isSelected != null) selected = isSelected }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
        } else {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            )
        }
    Box(
        modifier =
            modifier
                .tvFocusRing(interactionSource, shape)
                .background(containerColor, shape)
                .clip(shape)
                .then(
                    if (isSelected == true) {
                        Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape)
                    } else {
                        Modifier
                    },
                )
                .then(clickModifier),
        content = content,
    )
}
