package com.makd.afinity.ui.item.components.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.ui.components.DetailEdgePadding
import com.makd.afinity.ui.components.LoadingArea
import com.makd.afinity.ui.components.LocalDetailEdgePadding
import com.makd.afinity.ui.components.LocalPinnedDrawerStartInset
import com.makd.afinity.ui.components.afinitySectionTitleStyle
import com.makd.afinity.ui.components.detailReveal
import com.makd.afinity.ui.components.loadingFade
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.utils.gapIfNotEmpty

val DetailSectionGap = CardDimensions.RowSectionGap

fun LazyListScope.detailItem(
    key: Any,
    horizontalPadding: Dp,
    gap: Dp = DetailSectionGap,
    contentType: Any? = null,
    content: @Composable () -> Unit,
) {
    item(key = key, contentType = contentType) {
        DetailItemBox(horizontalPadding = horizontalPadding, gap = gap, content = content)
    }
}

fun LazyListScope.detailRowItem(
    key: Any,
    gap: Dp = DetailSectionGap,
    contentType: Any? = null,
    content: @Composable () -> Unit,
) {
    item(key = key, contentType = contentType) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .detailReveal()
                    .loadingFade(LoadingArea.ROW)
                    .gapIfNotEmpty(gap),
        ) {
            content()
        }
    }
}

@Composable
fun DetailItemBox(
    horizontalPadding: Dp,
    gap: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val edgePadding = LocalDetailEdgePadding.current
    val startPadding = if (edgePadding.start > 0.dp) edgePadding.start else horizontalPadding
    val endPadding = if (edgePadding.end > 0.dp) edgePadding.end else horizontalPadding
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .detailReveal()
                .loadingFade(LoadingArea.ROW)
                .gapIfNotEmpty(gap)
                .padding(start = startPadding, end = endPadding),
    ) {
        CompositionLocalProvider(
            LocalDetailEdgePadding provides DetailEdgePadding.Zero,
            LocalPinnedDrawerStartInset provides 0.dp,
        ) {
            content()
        }
    }
}

@Composable
fun DetailSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = afinitySectionTitleStyle(),
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
