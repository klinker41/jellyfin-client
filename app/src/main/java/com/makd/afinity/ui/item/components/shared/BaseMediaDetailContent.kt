package com.makd.afinity.ui.item.components.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.makd.afinity.R
import com.makd.afinity.data.models.media.AfinityBoxSet
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.AfinityPerson
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.components.LocalDetailEdgePadding
import com.makd.afinity.ui.components.ratings.RatingDisplay
import com.makd.afinity.ui.components.ratings.RatingScorecard
import com.makd.afinity.ui.components.ratings.communityRatingOf
import com.makd.afinity.ui.components.ratings.criticRatingOf
import com.makd.afinity.ui.theme.CardDimensions

fun LazyListScope.baseMediaDetailItems(
    item: AfinityItem,
    specialFeatures: List<AfinityItem>,
    containingBoxSets: List<AfinityBoxSet>,
    onSpecialFeatureClick: (AfinityItem) -> Unit,
    onBoxSetClick: (AfinityBoxSet) -> Unit,
    onPersonClick: ((AfinityPerson) -> Unit)?,
    widthSizeClass: WindowWidthSizeClass,
    horizontalPadding: Dp,
    selectedSourceId: String? = null,
    showExternalLinks: Boolean = true,
    typeSpecificItems: LazyListScope.() -> Unit,
) {
    detailItem("tagline", horizontalPadding) { TaglineSection(item = item) }
    detailItem("overview", horizontalPadding) { OverviewSection(item = item) }

    typeSpecificItems()

    detailItem("facts", horizontalPadding) {
        DetailFactsPanel(
            item = item,
            selectedSourceId = selectedSourceId,
            showExternalLinks = showExternalLinks,
        )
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
        verticalArrangement = Arrangement.spacedBy(CardDimensions.RowTitleGap),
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
                RatingScorecard(
                    sourceName = display.sourceName,
                    iconRes = display.iconRes,
                    score = display.score,
                    subtext = display.resolvedSubtext(),
                )
            }
        }
    }
}
