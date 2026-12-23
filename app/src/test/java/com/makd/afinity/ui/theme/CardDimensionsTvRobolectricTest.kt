package com.makd.afinity.ui.theme

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.makd.afinity.ui.home.components.OptimizedContinueWatchingSection
import com.makd.afinity.ui.home.components.OptimizedLatestMoviesSection
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.PreviewHost
import com.makd.afinity.ui.utils.LocalIsTelevision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CardDimensionsTvRobolectricTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun `resolveTvScaledCardWidth scales only on television`() {
        val baseWidth = 160.dp

        assertEquals(
            baseWidth * TvCardWidthScale,
            resolveTvScaledCardWidth(baseWidth, isTelevision = true),
        )
        assertEquals(baseWidth, resolveTvScaledCardWidth(baseWidth, isTelevision = false))
    }

    @Test
    fun `resolveTvCappedPosterWidth returns smaller of cap and poster width`() {
        assertEquals(125.dp, resolveTvCappedPosterWidth(140.dp, 125.dp))
        assertEquals(140.dp, resolveTvCappedPosterWidth(140.dp, 180.dp))
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `poster landscape and compact card widths scale down on television with span alignment`() {
        var tvPosterWidth = 0.dp
        var nonTvPosterWidth = 0.dp
        var tvLandscapeWidth = 0.dp
        var nonTvLandscapeWidth = 0.dp
        var tvCompactPosterWidth = 0.dp
        var tvCompactLandscapeWidth = 0.dp

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                CompositionLocalProvider(LocalIsTelevision provides true) {
                    tvPosterWidth = CardDimensions.posterCardWidth
                    tvLandscapeWidth = CardDimensions.landscapeCardWidth
                    tvCompactPosterWidth = CardDimensions.tvCompactPosterWidth
                    tvCompactLandscapeWidth = CardDimensions.tvCompactLandscapeWidth
                }
                CompositionLocalProvider(LocalIsTelevision provides false) {
                    nonTvPosterWidth = CardDimensions.posterCardWidth
                    nonTvLandscapeWidth = CardDimensions.landscapeCardWidth
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(
            (nonTvPosterWidth * TvCardWidthScale).value,
            tvPosterWidth.value,
            0.01f,
        )
        assertTrue(tvLandscapeWidth < nonTvLandscapeWidth)
        assertEquals(
            (tvPosterWidth * 3 + CardDimensions.RowGap * 2).value,
            (tvLandscapeWidth * 2 + CardDimensions.RowGap).value,
            0.01f,
        )
        assertEquals(tvPosterWidth.value, tvCompactPosterWidth.value, 0.01f)
        assertTrue(tvCompactPosterWidth <= 140.dp)
        assertEquals(tvLandscapeWidth.value, tvCompactLandscapeWidth.value, 0.01f)
        assertEquals(
            (tvCompactPosterWidth * 3 + CardDimensions.RowGap * 2).value,
            (tvCompactLandscapeWidth * 2 + CardDimensions.RowGap).value,
            0.01f,
        )
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `grid cells fit more columns with smaller widths on television`() {
        lateinit var tvPortraitGrid: GridCells
        lateinit var nonTvPortraitGrid: GridCells
        lateinit var tvLandscapeGrid: GridCells
        lateinit var nonTvLandscapeGrid: GridCells
        lateinit var density: Density

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                density = LocalDensity.current
                CompositionLocalProvider(LocalIsTelevision provides true) {
                    tvPortraitGrid = CardDimensions.gridCells()
                    tvLandscapeGrid = CardDimensions.landscapeGridCells()
                }
                CompositionLocalProvider(LocalIsTelevision provides false) {
                    nonTvPortraitGrid = CardDimensions.gridCells()
                    nonTvLandscapeGrid = CardDimensions.landscapeGridCells()
                }
            }
        }

        composeTestRule.waitForIdle()
        val availablePx = with(density) { 928.dp.roundToPx() }
        val spacingPx = with(density) { CardDimensions.RowGap.roundToPx() }

        val tvPortraitSizes =
            with(tvPortraitGrid) { density.calculateCrossAxisCellSizes(availablePx, spacingPx) }
        val nonTvPortraitSizes =
            with(nonTvPortraitGrid) { density.calculateCrossAxisCellSizes(availablePx, spacingPx) }
        val tvLandscapeSizes =
            with(tvLandscapeGrid) { density.calculateCrossAxisCellSizes(availablePx, spacingPx) }
        val nonTvLandscapeSizes =
            with(nonTvLandscapeGrid) { density.calculateCrossAxisCellSizes(availablePx, spacingPx) }

        assertEquals(7, tvPortraitSizes.size)
        assertEquals(5, nonTvPortraitSizes.size)
        assertTrue(tvPortraitSizes.size > nonTvPortraitSizes.size)
        assertTrue(tvPortraitSizes.first() < nonTvPortraitSizes.first())
        assertEquals(5, tvLandscapeSizes.size)
        assertEquals(3, nonTvLandscapeSizes.size)
        assertTrue(tvLandscapeSizes.size > nonTvLandscapeSizes.size)
        assertTrue(tvLandscapeSizes.first() < nonTvLandscapeSizes.first())
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun `rendered home sections use smaller cards and row heights on television`() {
        val posterItems = PreviewData.posterRow.take(2)
        val continueItems = PreviewData.landscapeRow.take(2)
        val firstPosterName = posterItems.first().name
        val firstContinueName = continueItems.first().name

        var tvPosterRowHeight: Dp = 0.dp
        var nonTvPosterRowHeight: Dp = 0.dp
        var tvContinueRowHeight: Dp = 0.dp
        var nonTvContinueRowHeight: Dp = 0.dp

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                val density = LocalDensity.current
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    CompositionLocalProvider(LocalIsTelevision provides true) {
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .testTag("tv_poster_section")
                                    .onGloballyPositioned {
                                        tvPosterRowHeight = with(density) { it.size.height.toDp() }
                                    },
                        ) {
                            OptimizedLatestMoviesSection(
                                items = posterItems,
                                onItemClick = {},
                                widthSizeClass = WindowWidthSizeClass.Expanded,
                            )
                        }
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .testTag("tv_continue_section")
                                    .onGloballyPositioned {
                                        tvContinueRowHeight =
                                            with(density) { it.size.height.toDp() }
                                    },
                        ) {
                            OptimizedContinueWatchingSection(
                                items = continueItems,
                                onItemClick = {},
                                widthSizeClass = WindowWidthSizeClass.Expanded,
                            )
                        }
                    }
                    CompositionLocalProvider(LocalIsTelevision provides false) {
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .testTag("nontv_poster_section")
                                    .onGloballyPositioned {
                                        nonTvPosterRowHeight =
                                            with(density) { it.size.height.toDp() }
                                    },
                        ) {
                            OptimizedLatestMoviesSection(
                                items = posterItems,
                                onItemClick = {},
                                widthSizeClass = WindowWidthSizeClass.Expanded,
                            )
                        }
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .testTag("nontv_continue_section")
                                    .onGloballyPositioned {
                                        nonTvContinueRowHeight =
                                            with(density) { it.size.height.toDp() }
                                    },
                        ) {
                            OptimizedContinueWatchingSection(
                                items = continueItems,
                                onItemClick = {},
                                widthSizeClass = WindowWidthSizeClass.Expanded,
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val tvPosterCardWidth =
            composeTestRule
                .onNode(
                    hasContentDescription(firstPosterName) and
                        hasAnyAncestor(hasTestTag("tv_poster_section")),
                    useUnmergedTree = true,
                )
                .getUnclippedBoundsInRoot()
                .width
        val nonTvPosterCardWidth =
            composeTestRule
                .onNode(
                    hasContentDescription(firstPosterName) and
                        hasAnyAncestor(hasTestTag("nontv_poster_section")),
                    useUnmergedTree = true,
                )
                .getUnclippedBoundsInRoot()
                .width
        val tvContinueCardWidth =
            composeTestRule
                .onNode(
                    hasContentDescription(firstContinueName) and
                        hasAnyAncestor(hasTestTag("tv_continue_section")),
                    useUnmergedTree = true,
                )
                .getUnclippedBoundsInRoot()
                .width
        val nonTvContinueCardWidth =
            composeTestRule
                .onNode(
                    hasContentDescription(firstContinueName) and
                        hasAnyAncestor(hasTestTag("nontv_continue_section")),
                    useUnmergedTree = true,
                )
                .getUnclippedBoundsInRoot()
                .width

        assertTrue(
            "Expected tvPosterCardWidth ($tvPosterCardWidth) < nonTvPosterCardWidth ($nonTvPosterCardWidth)",
            tvPosterCardWidth < nonTvPosterCardWidth,
        )
        assertTrue(
            "Expected tvPosterRowHeight ($tvPosterRowHeight) < nonTvPosterRowHeight ($nonTvPosterRowHeight)",
            tvPosterRowHeight < nonTvPosterRowHeight,
        )
        assertTrue(
            "Expected tvContinueCardWidth ($tvContinueCardWidth) < nonTvContinueCardWidth ($nonTvContinueCardWidth)",
            tvContinueCardWidth < nonTvContinueCardWidth,
        )
        assertTrue(
            "Expected tvContinueRowHeight ($tvContinueRowHeight) < nonTvContinueRowHeight ($nonTvContinueRowHeight)",
            tvContinueRowHeight < nonTvContinueRowHeight,
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `phone card widths remain unchanged when not on television`() {
        var posterWidth = 0.dp
        var landscapeWidth = 0.dp

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                CompositionLocalProvider(LocalIsTelevision provides false) {
                    posterWidth = CardDimensions.posterCardWidth
                    landscapeWidth = CardDimensions.landscapeCardWidth
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(140.dp.value, posterWidth.value, 0.01f)
        assertEquals(216.dp.value, landscapeWidth.value, 0.01f)
    }

    @Test
    @Config(qualifiers = "w673dp-h841dp")
    fun `foldable card widths remain unchanged when not on television`() {
        var posterWidth = 0.dp

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                CompositionLocalProvider(LocalIsTelevision provides false) {
                    posterWidth = CardDimensions.posterCardWidth
                }
            }
        }

        composeTestRule.waitForIdle()
        val expected = 140f + 40f * ((673f - 411f) / (1200f - 411f))
        assertEquals(expected, posterWidth.value, 0.01f)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `tablet card widths remain unchanged when not on television`() {
        var posterWidth = 0.dp
        var landscapeWidth = 0.dp

        composeTestRule.setContent {
            PreviewHost(modifier = Modifier.fillMaxSize(), darkTheme = true) {
                CompositionLocalProvider(LocalIsTelevision provides false) {
                    posterWidth = CardDimensions.posterCardWidth
                    landscapeWidth = CardDimensions.landscapeCardWidth
                }
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(180.dp.value, posterWidth.value, 0.01f)
        assertEquals(276.dp.value, landscapeWidth.value, 0.01f)
    }
}
