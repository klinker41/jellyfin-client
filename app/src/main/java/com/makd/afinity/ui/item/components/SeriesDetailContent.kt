package com.makd.afinity.ui.item.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.makd.afinity.R
import com.makd.afinity.data.models.extensions.primaryBlurHash
import com.makd.afinity.data.models.extensions.primaryImageUrl
import com.makd.afinity.data.models.extensions.showPrimaryImageUrl
import com.makd.afinity.data.models.media.AfinityBoxSet
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityPerson
import com.makd.afinity.data.models.media.AfinitySeason
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.components.LocalDetailEdgePadding
import com.makd.afinity.ui.components.MediaCountBadge
import com.makd.afinity.ui.components.PlayedBadge
import com.makd.afinity.ui.item.components.shared.DetailSectionTitle
import com.makd.afinity.ui.item.components.shared.NextUpSection
import com.makd.afinity.ui.item.components.shared.SeasonPosterCard
import com.makd.afinity.ui.item.components.shared.baseMediaDetailItems
import com.makd.afinity.ui.item.components.shared.detailItem
import com.makd.afinity.ui.item.components.shared.detailRowItem
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.theme.CardDimensions.portraitWidth
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun LazyListScope.seriesDetailItems(
    item: AfinityShow,
    seasons: List<AfinitySeason>,
    nextEpisode: AfinityEpisode?,
    specialFeatures: List<AfinityItem>,
    containingBoxSets: List<AfinityBoxSet>,
    onEpisodeClick: (AfinityEpisode) -> Unit,
    onEpisodeMoreClick: (AfinityEpisode) -> Unit,
    onSpecialFeatureClick: (AfinityItem) -> Unit,
    onItemClick: (AfinityItem) -> Unit,
    onSeasonClick: (AfinitySeason) -> Unit,
    onPersonClick: ((AfinityPerson) -> Unit)?,
    widthSizeClass: WindowWidthSizeClass,
    horizontalPadding: Dp,
    showExternalLinks: Boolean = true,
) {
    baseMediaDetailItems(
        item = item,
        showExternalLinks = showExternalLinks,
        specialFeatures = specialFeatures,
        containingBoxSets = containingBoxSets,
        onSpecialFeatureClick = onSpecialFeatureClick,
        onBoxSetClick = onItemClick,
        onPersonClick = onPersonClick,
        widthSizeClass = widthSizeClass,
        horizontalPadding = horizontalPadding,
    ) {
        if (nextEpisode != null) {
            detailItem("next_up", horizontalPadding) {
                NextUpSection(
                    episode = nextEpisode,
                    onEpisodeClick = onEpisodeClick,
                    widthSizeClass = widthSizeClass,
                    onEpisodeMoreClick = onEpisodeMoreClick,
                )
            }
        }

        if (seasons.isNotEmpty()) {
            detailRowItem("seasons") {
                SeasonsSection(
                    seasons = seasons,
                    onSeasonClick = onSeasonClick,
                    widthSizeClass = widthSizeClass,
                )
            }
        }
    }
}

@Composable
internal fun SeasonsSection(
    seasons: List<AfinitySeason>,
    onSeasonClick: (AfinitySeason) -> Unit,
    widthSizeClass: WindowWidthSizeClass,
) {
    val edgePadding = LocalDetailEdgePadding.current

    Column(verticalArrangement = Arrangement.spacedBy(CardDimensions.RowTitleGap)) {
        DetailSectionTitle(
            text = stringResource(R.string.seasons_title),
            modifier = Modifier.padding(start = edgePadding.start, end = edgePadding.end),
        )

        val cardWidth = widthSizeClass.portraitWidth
        val fixedRowHeight =
            CardDimensions.rowHeight(
                cardWidth,
                CardDimensions.ASPECT_RATIO_PORTRAIT,
                titleHeight = CardDimensions.textHeight(MaterialTheme.typography.bodySmall),
            )

        CardRow(
            modifier = Modifier.fillMaxWidth().height(fixedRowHeight),
            contentPadding = edgePadding.asPaddingValues(),
        ) {
            items(
                items = seasons,
                key = { it.id.toString() },
                contentType = { "season_card" },
            ) { season ->
                SeasonCard(
                    season = season,
                    onClick = { onSeasonClick(season) },
                    cardWidth = cardWidth,
                )
            }
        }
    }
}

@Composable
internal fun SeasonCard(season: AfinitySeason, onClick: () -> Unit, cardWidth: Dp) {
    SeasonPosterCard(
        name = season.name,
        imageUrl = season.images.primaryImageUrl ?: season.images.showPrimaryImageUrl,
        blurHash = season.images.primaryBlurHash ?: season.images.showPrimaryImageBlurHash,
        subtitle =
            if (season.missing) {
                seasonDateText(season.premiereDate?.toLocalDate(), season.productionYear)
            } else {
                season.productionYear?.toString()
            },
        cardWidth = cardWidth,
        onClick = onClick,
        isMissing = season.missing,
    ) {
        if (season.missing) return@SeasonPosterCard
        if (season.played) {
            PlayedBadge(modifier = Modifier.align(Alignment.TopEnd))
        } else {
            season.unplayedItemCount?.let { unwatchedCount ->
                if (unwatchedCount > 0) {
                    MediaCountBadge(
                        text =
                            if (unwatchedCount > 99)
                                stringResource(R.string.home_episode_count_plus)
                            else
                                stringResource(
                                    R.string.home_episode_count_fmt,
                                    unwatchedCount,
                                ),
                        modifier = Modifier.align(Alignment.TopEnd),
                    )
                }
            }
        }
    }
}

@Composable
private fun seasonDateText(date: LocalDate?, year: Int?): String? =
    if (date != null && date.isAfter(LocalDate.now())) {
        stringResource(
            R.string.season_starts_fmt,
            date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
        )
    } else {
        year?.toString()
    }
