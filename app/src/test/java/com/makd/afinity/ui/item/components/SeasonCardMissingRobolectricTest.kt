package com.makd.afinity.ui.item.components

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.makd.afinity.testutil.TestMediaFixtures.testSeason
import com.makd.afinity.ui.preview.PreviewHost
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SeasonCardMissingRobolectricTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun nonMissingSeasonShowsEpisodeCountBadgeAndProductionYear() {
        val season =
            testSeason(name = "Season 1", played = false)
                .copy(unplayedItemCount = 4, productionYear = 2023, missing = false)

        composeTestRule.setContent {
            PreviewHost { SeasonCard(season = season, onClick = {}, cardWidth = 140.dp) }
        }

        composeTestRule.onNodeWithText("4 EP").assertIsDisplayed()
        composeTestRule.onNodeWithText("2023").assertIsDisplayed()
    }

    @Test
    fun missingSeasonWithFuturePremiereHidesBadgeAndShowsStartsDate() {
        val season =
            testSeason(name = "Season 2", played = false)
                .copy(
                    unplayedItemCount = 4,
                    productionYear = 2027,
                    premiereDate = LocalDateTime.now().plusYears(1),
                    missing = true,
                )

        composeTestRule.setContent {
            PreviewHost { SeasonCard(season = season, onClick = {}, cardWidth = 140.dp) }
        }

        composeTestRule.onNodeWithText("4 EP").assertDoesNotExist()
        composeTestRule.onNodeWithText("Starts ", substring = true).assertIsDisplayed()
    }

    @Test
    fun missingSeasonWithPastPremiereHidesBadgeAndShowsProductionYear() {
        val season =
            testSeason(name = "Season 3", played = false)
                .copy(
                    unplayedItemCount = 4,
                    productionYear = 2024,
                    premiereDate = LocalDateTime.now().minusYears(1),
                    missing = true,
                )

        composeTestRule.setContent {
            PreviewHost { SeasonCard(season = season, onClick = {}, cardWidth = 140.dp) }
        }

        composeTestRule.onNodeWithText("4 EP").assertDoesNotExist()
        composeTestRule.onNodeWithText("2024").assertIsDisplayed()
    }
}
