package com.makd.afinity.ui.theme

import androidx.compose.ui.unit.Dp

internal const val TvCardWidthScale = 0.75f

internal fun resolveTvScaledCardWidth(baseWidth: Dp, isTelevision: Boolean): Dp =
    if (isTelevision) baseWidth * TvCardWidthScale else baseWidth

internal fun resolveTvCappedPosterWidth(tvCapWidth: Dp, posterWidth: Dp): Dp =
    minOf(tvCapWidth, posterWidth)
