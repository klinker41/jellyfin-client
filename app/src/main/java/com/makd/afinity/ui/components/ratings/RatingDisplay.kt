package com.makd.afinity.ui.components.ratings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.makd.afinity.R
import com.makd.afinity.util.formatOneDecimal

data class RatingDisplay(
    val sourceName: String,
    @param:DrawableRes val iconRes: Int,
    val score: String,
    val subtext: String,
    @param:StringRes val subtextRes: Int? = null,
) {
    @Composable
    @ReadOnlyComposable
    fun resolvedSubtext(): String = subtextRes?.let { stringResource(it) } ?: subtext
}

fun communityRatingOf(rating: Float?): RatingDisplay? = rating?.let {
    RatingDisplay(
        sourceName = "Community",
        iconRes = R.drawable.ic_community_rating,
        score = formatOneDecimal(it.toDouble()),
        subtext = "/ 10",
    )
}

fun criticRatingOf(rating: Float?): RatingDisplay? = rating?.let {
    val rawValue = it.toDouble()
    val formattedScore =
        if (rawValue % 1.0 == 0.0) rawValue.toInt().toString() else rawValue.toString()
    val isFresh = rawValue > 60.0
    RatingDisplay(
        sourceName = "Rotten Tomatoes",
        iconRes =
            if (isFresh) R.drawable.ic_rotten_tomato_fresh else R.drawable.ic_rotten_tomato_rotten,
        score = "$formattedScore%",
        subtext = if (isFresh) "Fresh" else "Rotten",
        subtextRes = if (isFresh) R.string.rating_fresh else R.string.rating_rotten,
    )
}
