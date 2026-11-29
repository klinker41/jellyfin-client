package com.makd.afinity.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.ui.theme.focusOutline
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlinx.coroutines.launch

internal const val HeroTvHeightFraction = 2f / 3f
private const val HeroTvPageStepDurationMs = 400

internal fun resolveHeroHeightFraction(
    isLandscape: Boolean,
    isTelevision: Boolean,
    portraitFraction: Float,
    landscapeFraction: Float,
): Float =
    when {
        isTelevision -> HeroTvHeightFraction
        isLandscape -> landscapeFraction
        else -> portraitFraction
    }

internal fun resolveNextHeroPage(currentTargetPage: Int, pageCount: Int, delta: Int): Int =
    (currentTargetPage + delta).coerceIn(0, (pageCount - 1).coerceAtLeast(0))

internal suspend fun PagerState.animateHeroPageStep(delta: Int) {
    val target = resolveNextHeroPage(targetPage, pageCount, delta)
    animateScrollToPage(
        page = target,
        animationSpec = tween(durationMillis = HeroTvPageStepDurationMs),
    )
}

@Composable
internal fun HeroTvPagerControls(
    pagerState: PagerState,
    itemCount: Int,
    buttonSize: Dp,
    iconSize: Dp,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    indicatorContent: @Composable () -> Unit,
) {
    if (!LocalIsTelevision.current || itemCount <= 1) {
        indicatorContent()
        return
    }

    val coroutineScope = rememberCoroutineScope()
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(
            onClick = { coroutineScope.launch { pagerState.animateHeroPageStep(-1) } },
            modifier =
                Modifier.size(buttonSize)
                    .focusOutline(CircleShape)
                    .background(containerColor, CircleShape),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_chevron_left),
                contentDescription = stringResource(R.string.hero_btn_previous_slide),
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }

        indicatorContent()

        IconButton(
            onClick = { coroutineScope.launch { pagerState.animateHeroPageStep(1) } },
            modifier =
                Modifier.size(buttonSize)
                    .focusOutline(CircleShape)
                    .background(containerColor, CircleShape),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.hero_btn_next_slide),
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}
