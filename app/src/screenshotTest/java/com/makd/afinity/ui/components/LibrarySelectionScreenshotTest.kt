package com.makd.afinity.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.makd.afinity.R
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.ScreenshotComponentPreviews
import com.makd.afinity.ui.preview.ScreenshotPreviewHost

@PreviewTest
@ScreenshotComponentPreviews
@Composable
fun LibrarySelectionScreenshotTest() {
    ScreenshotPreviewHost {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AfinitySelectionTopBar(
                count = 2,
                onClose = {},
                onSelectAll = {},
                actions =
                    listOf(
                        DetailMenuAction(
                            label = "Group versions",
                            iconRes = R.drawable.ic_arrow_merge,
                            onClick = {},
                        ),
                    ),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MediaItemGridCard(
                    item = PreviewData.posterRow[0],
                    onClick = {},
                    onLongClick = {},
                    isSelected = true,
                    modifier = Modifier.weight(1f),
                )
                MediaItemGridCard(
                    item = PreviewData.posterRow[1],
                    onClick = {},
                    onLongClick = {},
                    isSelected = false,
                    modifier = Modifier.weight(1f),
                )
            }

            AfinitySelectionBar(
                primary = SelectionBarAction(label = "Mark watched", onClick = {}),
                delete = SelectionBarAction(label = "Delete (2)", onClick = {}),
            )
        }
    }
}
