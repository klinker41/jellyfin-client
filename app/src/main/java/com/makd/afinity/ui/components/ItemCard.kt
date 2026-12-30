package com.makd.afinity.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.ui.tv.components.LocalTvCardActions
import com.makd.afinity.ui.tv.components.TvItemCard
import com.makd.afinity.ui.tv.components.hasTvCardMenu

@Composable
internal fun ItemCard(
    item: AfinityItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CardDefaults.shape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    onDetailsClick: () -> Unit = onClick,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val tvActions = LocalTvCardActions.current
    if (tvActions != null && item.hasTvCardMenu) {
        TvItemCard(
            item = item,
            actions = tvActions,
            onDetailsClick = onDetailsClick,
            modifier = modifier,
            shape = shape,
            containerColor = containerColor,
            content = content,
        )
    } else {
        MediaCardContainer(
            onClick = onClick,
            shape = shape,
            containerColor = containerColor,
            modifier = modifier,
            onLongClick = onLongClick,
            isSelected = isSelected,
            content = content,
        )
    }
}
