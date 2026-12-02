package com.makd.afinity.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.makd.afinity.R
import com.makd.afinity.data.models.HeroIndicator
import com.makd.afinity.data.models.common.HeroStyle
import com.makd.afinity.navigation.LocalHeroStyle
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.PreviewHost
import com.makd.afinity.ui.theme.ThemeMode
import com.makd.afinity.ui.utils.LocalIsTelevision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HeroCarouselTvRobolectricTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun `resolveHeroHeightFraction uses 2_3 for TV and existing fractions otherwise`() {
        assertEquals(
            2f / 3f,
            resolveHeroHeightFraction(
                isLandscape = true,
                isTelevision = true,
                portraitFraction = 0.65f,
                landscapeFraction = 0.95f,
            ),
            0.0001f,
        )
        assertEquals(
            0.95f,
            resolveHeroHeightFraction(
                isLandscape = true,
                isTelevision = false,
                portraitFraction = 0.65f,
                landscapeFraction = 0.95f,
            ),
            0.0001f,
        )
        assertEquals(
            0.65f,
            resolveHeroHeightFraction(
                isLandscape = false,
                isTelevision = false,
                portraitFraction = 0.65f,
                landscapeFraction = 0.95f,
            ),
            0.0001f,
        )
    }

    @Test
    fun `resolveNextHeroPage clamps within valid page bounds`() {
        assertEquals(0, resolveNextHeroPage(currentTargetPage = 0, pageCount = 10, delta = -1))
        assertEquals(4, resolveNextHeroPage(currentTargetPage = 5, pageCount = 10, delta = -1))
        assertEquals(6, resolveNextHeroPage(currentTargetPage = 5, pageCount = 10, delta = 1))
        assertEquals(9, resolveNextHeroPage(currentTargetPage = 9, pageCount = 10, delta = 1))
        assertEquals(0, resolveNextHeroPage(currentTargetPage = 0, pageCount = 0, delta = 1))
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `heroCarouselLayoutHeight and rendered height use 2_3 screen height in TV mode`() {
        var tvFullBleedLayoutHeight = 0.dp
        var nonTvFullBleedLayoutHeight = 0.dp
        var tvPeekLayoutHeight = 0.dp
        var tvRenderedHeroHeightDp = 0.dp

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), themeMode = ThemeMode.DARK) {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalIsTelevision provides true,
                    LocalHeroStyle provides HeroStyle.FULL_BLEED,
                ) {
                    tvFullBleedLayoutHeight = heroCarouselLayoutHeight()
                    Box(modifier = Modifier.fillMaxSize()) {
                        HeroCarousel(
                            items = PreviewData.posterRow.take(2),
                            onWatchNowClick = {},
                            onPlayTrailerClick = {},
                            onMoreInformationClick = {},
                            slideSeconds = 0,
                            modifier =
                                Modifier.onGloballyPositioned {
                                    tvRenderedHeroHeightDp = with(density) { it.size.height.toDp() }
                                },
                        )
                        Text(
                            text = "Row below",
                            modifier =
                                Modifier.padding(top = tvFullBleedLayoutHeight)
                                    .testTag("below_row"),
                        )
                    }
                }
                CompositionLocalProvider(
                    LocalIsTelevision provides false,
                    LocalHeroStyle provides HeroStyle.FULL_BLEED,
                ) {
                    nonTvFullBleedLayoutHeight = heroCarouselLayoutHeight()
                }
                CompositionLocalProvider(
                    LocalIsTelevision provides true,
                    LocalHeroStyle provides HeroStyle.PEEK,
                ) {
                    tvPeekLayoutHeight = heroCarouselLayoutHeight()
                }
            }
        }

        composeTestRule.waitForIdle()
        // 540dp * 2/3 = 360dp visual height, minus 40dp bottomOverlap = 320dp layout height.
        assertEquals(320f, tvFullBleedLayoutHeight.value, 1f)
        assertEquals(320f, tvRenderedHeroHeightDp.value, 1f)
        // Non-TV 540dp * 0.95 = 513dp visual height, minus 40dp bottomOverlap = 473dp.
        assertEquals(473f, nonTvFullBleedLayoutHeight.value, 1f)
        // Peek/Inset card total height uses 2/3 of 540dp = 360dp.
        assertEquals(360f, tvPeekLayoutHeight.value, 1f)
        composeTestRule.onNodeWithTag("below_row").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `TV full-bleed hero shows previous and next controls that navigate slides and preserve focus`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prevDesc = context.getString(R.string.hero_btn_previous_slide)
        val nextDesc = context.getString(R.string.hero_btn_next_slide)
        val watchNowDesc = context.getString(R.string.hero_btn_watch_now)
        val items =
            listOf(
                PreviewData.movie(name = "Dune"),
                PreviewData.movie(name = "Arrival"),
                PreviewData.movie(name = "Interstellar"),
            )
        var heroFocused = false

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), themeMode = ThemeMode.DARK) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }

                CompositionLocalProvider(
                    LocalIsTelevision provides true,
                    LocalHeroStyle provides HeroStyle.FULL_BLEED,
                ) {
                    HeroCarousel(
                        items = items,
                        onWatchNowClick = {},
                        onPlayTrailerClick = {},
                        onMoreInformationClick = {},
                        slideSeconds = 0,
                        indicator = HeroIndicator.HIDDEN,
                        modifier = Modifier.onFocusChanged { heroFocused = it.hasFocus },
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Dune").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(prevDesc).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(nextDesc).assertIsDisplayed()

        // Navigate right from Watch Now -> Previous slide -> Next slide, and back left to Watch Now
        composeTestRule
            .onNodeWithContentDescription(watchNowDesc)
            .performSemanticsAction(SemanticsActions.RequestFocus)
        composeTestRule.onNodeWithContentDescription(watchNowDesc).assertIsFocused()

        composeTestRule.onNodeWithContentDescription(watchNowDesc).performKeyInput {
            pressKey(Key.DirectionRight)
        }
        composeTestRule.onNodeWithContentDescription(prevDesc).assertIsFocused()

        composeTestRule.onNodeWithContentDescription(prevDesc).performKeyInput {
            pressKey(Key.DirectionRight)
        }
        composeTestRule.onNodeWithContentDescription(nextDesc).assertIsFocused()

        composeTestRule.onNodeWithContentDescription(nextDesc).performKeyInput {
            pressKey(Key.DirectionLeft)
        }
        composeTestRule.onNodeWithContentDescription(prevDesc).assertIsFocused()

        composeTestRule.onNodeWithContentDescription(prevDesc).performKeyInput {
            pressKey(Key.DirectionLeft)
        }
        composeTestRule.onNodeWithContentDescription(watchNowDesc).assertIsFocused()

        // Clicking Next advances to Arrival while keeping focus inside the hero carousel
        composeTestRule.onNodeWithContentDescription(nextDesc).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Arrival").assertIsDisplayed()
        assertTrue(heroFocused)

        // Clicking Previous returns to Dune
        composeTestRule.onNodeWithContentDescription(prevDesc).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Dune").assertIsDisplayed()
        assertTrue(heroFocused)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `TV card hero style supports manual slide paging controls`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prevDesc = context.getString(R.string.hero_btn_previous_slide)
        val nextDesc = context.getString(R.string.hero_btn_next_slide)
        val items =
            listOf(
                PreviewData.movie(name = "Dune"),
                PreviewData.movie(name = "Arrival"),
                PreviewData.movie(name = "Interstellar"),
            )

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(
                    LocalIsTelevision provides true,
                    LocalHeroStyle provides HeroStyle.INSET_CARD,
                ) {
                    HeroCarousel(
                        items = items,
                        onWatchNowClick = {},
                        onPlayTrailerClick = {},
                        onMoreInformationClick = {},
                        slideSeconds = 0,
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(prevDesc).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(nextDesc).assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription(nextDesc).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Arrival").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `hero slide controls are hidden for single item and non-TV mode`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prevDesc = context.getString(R.string.hero_btn_previous_slide)
        val nextDesc = context.getString(R.string.hero_btn_next_slide)
        var isTv by mutableStateOf(true)
        var items by mutableStateOf(listOf(PreviewData.movie(name = "Dune")))

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), themeMode = ThemeMode.DARK) {
                CompositionLocalProvider(
                    LocalIsTelevision provides isTv,
                    LocalHeroStyle provides HeroStyle.FULL_BLEED,
                ) {
                    HeroCarousel(
                        items = items,
                        onWatchNowClick = {},
                        onPlayTrailerClick = {},
                        onMoreInformationClick = {},
                        slideSeconds = 0,
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(prevDesc).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(nextDesc).assertDoesNotExist()

        isTv = false
        items = listOf(PreviewData.movie(name = "Dune"), PreviewData.movie(name = "Arrival"))
        composeTestRule.waitForIdle()
        assertFalse(isTv)
        composeTestRule.onNodeWithContentDescription(prevDesc).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(nextDesc).assertDoesNotExist()
    }
}
