package com.makd.afinity.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.util.formatOneDecimal

private const val METADATA_SEPARATOR = "•"
private const val METADATA_ELLIPSIS = "…"

@Immutable
data class CardRatingPainters(
    val imdb: Painter,
    val rtFresh: Painter,
    val rtRotten: Painter,
)

@Suppress("ComposeCompositionLocalUsage")
val LocalCardRatingPainters = staticCompositionLocalOf<CardRatingPainters?> { null }

@Composable
fun rememberCardRatingPainters(): CardRatingPainters {
    LocalCardRatingPainters.current?.let {
        return it
    }
    val imdb = painterResource(id = R.drawable.ic_community_rating)
    val rtFresh = painterResource(id = R.drawable.ic_rotten_tomato_fresh)
    val rtRotten = painterResource(id = R.drawable.ic_rotten_tomato_rotten)
    return remember(imdb, rtFresh, rtRotten) {
        CardRatingPainters(imdb = imdb, rtFresh = rtFresh, rtRotten = rtRotten)
    }
}

@Composable
fun MediaMetadataRow(
    year: Int?,
    communityRating: Float?,
    criticRating: Float?,
    modifier: Modifier = Modifier,
    spacing: Dp = 4.dp,
    showSeparators: Boolean = true,
    @StringRes rtContentDescriptionRes: Int = R.string.cd_rotten_tomatoes,
) {
    val itemCount =
        (if (year != null) 1 else 0) +
            (if (communityRating != null) 1 else 0) +
            (if (criticRating != null) 1 else 0)
    if (itemCount == 0) return

    val ratingScale = rememberRatingMetadataScale()
    val painters = rememberCardRatingPainters()
    val bodySmall = MaterialTheme.typography.bodySmall
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val scaledTextStyle =
        if (ratingScale.textScale == 1f) {
            bodySmall
        } else {
            remember(bodySmall, ratingScale.textScale) {
                bodySmall.copy(fontSize = bodySmall.fontSize * ratingScale.textScale)
            }
        }

    Layout(
        modifier = modifier,
        content = {
            var emitted = false
            if (year != null) {
                Text(
                    text = year.toString(),
                    style = scaledTextStyle,
                    color = textColor,
                )
                emitted = true
            }
            if (communityRating != null) {
                if (showSeparators && emitted) {
                    MetadataSymbol(text = METADATA_SEPARATOR, style = bodySmall, color = textColor)
                }
                RatingItem(
                    painter = painters.imdb,
                    contentDescription = stringResource(R.string.cd_imdb),
                    valueText = formatOneDecimal(communityRating),
                    iconSize = ratingScale.rtIconSize,
                    textStyle = scaledTextStyle,
                    textColor = textColor,
                )
                emitted = true
            }
            if (criticRating != null) {
                if (showSeparators && emitted) {
                    MetadataSymbol(text = METADATA_SEPARATOR, style = bodySmall, color = textColor)
                }
                RatingItem(
                    painter = if (criticRating > 60) painters.rtFresh else painters.rtRotten,
                    contentDescription = stringResource(rtContentDescriptionRes),
                    valueText = "${criticRating.toInt()}%",
                    iconSize = ratingScale.rtIconSize,
                    textStyle = scaledTextStyle,
                    textColor = textColor,
                )
            }
            MetadataSymbol(text = METADATA_ELLIPSIS, style = bodySmall, color = textColor)
        },
    ) { measurables, constraints ->
        measureMetadataOverflowRow(
            measurables = measurables,
            constraints = constraints,
            itemCount = itemCount,
            spacing = spacing,
            showSeparators = showSeparators,
        )
    }
}

@Composable
private fun RatingItem(
    painter: Painter,
    contentDescription: String,
    valueText: String,
    iconSize: Dp,
    textStyle: TextStyle,
    textColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            tint = Color.Unspecified,
            modifier = Modifier.size(iconSize),
        )
        Text(
            text = valueText,
            style = textStyle,
            color = textColor,
        )
    }
}

@Composable
private fun MetadataSymbol(text: String, style: TextStyle, color: Color) {
    Text(
        text = text,
        style = style,
        color = color,
    )
}
