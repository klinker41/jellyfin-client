package com.makd.afinity.ui.item.components

import androidx.compose.runtime.Composable
import com.android.tools.screenshot.PreviewTest
import com.makd.afinity.ui.preview.PreviewCardRow
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.ScreenshotComponentPreviews
import com.makd.afinity.ui.preview.ScreenshotPreviewHost
import java.time.LocalDateTime

@PreviewTest
@ScreenshotComponentPreviews
@Composable
fun SeasonCardMissingResponsiveScreenshotTest() {
    val seasons =
        listOf(
            PreviewData.season(name = "Season 1", unplayed = 0)
                .copy(played = true, productionYear = 2023, missing = false),
            PreviewData.season(name = "Season 2", unplayed = 6)
                .copy(played = false, productionYear = 2024, missing = false),
            PreviewData.season(name = "Season 3", unplayed = 4)
                .copy(
                    played = false,
                    productionYear = 2099,
                    premiereDate = LocalDateTime.of(2099, 5, 15, 0, 0),
                    missing = true,
                ),
            PreviewData.season(name = "Season 4", unplayed = 4)
                .copy(
                    played = false,
                    productionYear = 2025,
                    premiereDate = LocalDateTime.of(2025, 1, 10, 0, 0),
                    missing = true,
                ),
        )

    ScreenshotPreviewHost {
        PreviewCardRow { cardWidth ->
            seasons.forEach { season ->
                SeasonCard(season = season, onClick = {}, cardWidth = cardWidth)
            }
        }
    }
}
