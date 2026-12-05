package com.makd.afinity.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.makd.afinity.ui.preview.PreviewCardRow
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.ScreenshotComponentPreviews
import com.makd.afinity.ui.preview.ScreenshotPreviewHost
import com.makd.afinity.ui.theme.CardDimensions

@Composable
private fun ContinueWatchingCardPreviewContent() {
    ScreenshotPreviewHost {
        PreviewCardRow(landscape = true) { cardWidth ->
            PreviewData.landscapeRow.forEach { item ->
                ContinueWatchingCard(
                    item = item,
                    onClick = {},
                    cardWidth = cardWidth,
                    onMoreClick = {},
                )
            }
        }
    }
}

@PreviewTest
@ScreenshotComponentPreviews
@Composable
fun ContinueWatchingCardResponsiveScreenshotTest() {
    ContinueWatchingCardPreviewContent()
}

@Composable
private fun MediaItemCardPreviewContent() {
    ScreenshotPreviewHost {
        PreviewCardRow { cardWidth ->
            PreviewData.posterRow.forEach { item ->
                MediaItemCard(item = item, onClick = {}, cardWidth = cardWidth)
            }
        }
    }
}

@PreviewTest
@ScreenshotComponentPreviews
@Composable
fun MediaItemCardResponsiveScreenshotTest() {
    MediaItemCardPreviewContent()
}

@Composable
private fun MediaItemGridCardPreviewContent() {
    ScreenshotPreviewHost {
        LazyVerticalGrid(
            columns = CardDimensions.gridCells(),
            modifier = Modifier.fillMaxWidth().height(640.dp),
            contentPadding = PaddingValues(horizontal = CardDimensions.RowGutter, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(CardDimensions.RowGap),
            verticalArrangement = Arrangement.spacedBy(CardDimensions.GridRowGap),
        ) {
            items(PreviewData.posterRow) { item -> MediaItemGridCard(item = item, onClick = {}) }
        }
    }
}

@PreviewTest
@ScreenshotComponentPreviews
@Composable
fun MediaItemGridCardResponsiveScreenshotTest() {
    MediaItemGridCardPreviewContent()
}
