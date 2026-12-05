package com.makd.afinity.ui.item.components.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.data.models.common.DetailLayout
import com.makd.afinity.data.models.media.AfinityBoxSet
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.navigation.LocalShowRatings
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.components.LocalDetailEdgePadding
import com.makd.afinity.ui.components.ratings.RatingDisplay
import com.makd.afinity.ui.components.ratings.communityRatingOf
import com.makd.afinity.ui.components.ratings.criticRatingOf
import com.makd.afinity.ui.theme.CardDimensions
import java.util.UUID

fun LazyListScope.baseMediaDetailItems(
    item: AfinityItem,
    specialFeatures: List<AfinityItem>,
    containingBoxSets: List<AfinityBoxSet>,
    onSpecialFeatureClick: (AfinityItem) -> Unit,
    onBoxSetClick: (AfinityBoxSet) -> Unit,
    onPersonClick: ((UUID) -> Unit)?,
    widthSizeClass: WindowWidthSizeClass,
    horizontalPadding: Dp,
    detailLayout: DetailLayout,
    selectedSourceId: String? = null,
    showExternalLinks: Boolean = true,
    typeSpecificItems: LazyListScope.() -> Unit,
) {
    detailItem("tagline", horizontalPadding) { TaglineSection(item = item) }
    detailItem("overview", horizontalPadding) { OverviewSection(item = item) }

    when (detailLayout) {
        DetailLayout.CLASSIC -> {
            if (showExternalLinks) {
                detailRowItem("external_links") { ExternalLinksSection(item = item) }
            }

            detailItem("director", horizontalPadding) { DirectorSection(item = item) }
            detailItem("writer", horizontalPadding) { WriterSection(item = item) }
            detailItem("producer", horizontalPadding) { ProducerSection(item = item) }

            detailItem("language_flags", horizontalPadding) {
                MediaLanguageFlagsSection(item = item, selectedSourceId = selectedSourceId)
            }

            typeSpecificItems()
        }

        DetailLayout.MODERN -> {
            typeSpecificItems()

            detailItem("facts", horizontalPadding) {
                DetailFactsPanel(
                    item = item,
                    selectedSourceId = selectedSourceId,
                    showExternalLinks = showExternalLinks,
                )
            }
        }
    }

    detailRowItem("cast") {
        CastSection(item = item, onPersonClick = onPersonClick, widthSizeClass = widthSizeClass)
    }

    detailRowItem("guest_stars") {
        GuestStarSection(
            item = item,
            onPersonClick = onPersonClick,
            widthSizeClass = widthSizeClass,
        )
    }

    when (detailLayout) {
        DetailLayout.CLASSIC -> {
            detailRowItem("ratings") {
                if (LocalShowRatings.current) {
                    val orderedRatings = remember(item) { orderedRatingsFor(item) }
                    RatingsAndReviews(orderedRatings = orderedRatings)
                }
            }
        }

        DetailLayout.MODERN -> Unit
    }

    detailRowItem("special_features") {
        SpecialFeaturesSection(
            specialFeatures = specialFeatures,
            onItemClick = onSpecialFeatureClick,
            widthSizeClass = widthSizeClass,
        )
    }

    detailRowItem("in_collections") {
        InCollectionsSection(
            boxSets = containingBoxSets,
            onBoxSetClick = onBoxSetClick,
            widthSizeClass = widthSizeClass,
        )
    }
}

internal fun orderedRatingsFor(item: AfinityItem): List<RatingDisplay> {
    val communityRating =
        when (item) {
            is AfinityMovie -> item.communityRating
            is AfinityShow -> item.communityRating
            is AfinityBoxSet -> item.communityRating
            is AfinityMusicVideo -> item.communityRating
            else -> null
        }

    val criticRating =
        when (item) {
            is AfinityMovie -> item.criticRating
            is AfinityMusicVideo -> item.criticRating
            else -> null
        }

    return listOfNotNull(communityRatingOf(communityRating), criticRatingOf(criticRating))
}

@Composable
fun RatingsAndReviews(orderedRatings: List<RatingDisplay>) {
    if (orderedRatings.isEmpty()) return

    val edgePadding = LocalDetailEdgePadding.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DetailSectionTitle(
            text = stringResource(R.string.section_ratings),
            modifier = Modifier.padding(start = edgePadding.start, end = edgePadding.end),
        )

        CardRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = edgePadding.asPaddingValues(),
        ) {
            items(orderedRatings) { display ->
                Scorecard(
                    sourceName = display.sourceName,
                    iconRes = display.iconRes,
                    score = display.score,
                    subtext = display.resolvedSubtext(),
                )
            }
        }
    }
}

@Composable
private fun Scorecard(sourceName: String, iconRes: Int, score: String, subtext: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
        modifier =
            Modifier.width(CardDimensions.ratingTileWidth).height(CardDimensions.ratingTileHeight),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = sourceName,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = sourceName,
                    style =
                        MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = score,
                    style =
                        MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = subtext,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
