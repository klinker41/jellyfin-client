package com.makd.afinity.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.data.models.extensions.backdropBlurHash
import com.makd.afinity.data.models.extensions.backdropImageUrl
import com.makd.afinity.data.models.extensions.primaryBlurHash
import com.makd.afinity.data.models.extensions.primaryImageUrl
import com.makd.afinity.data.models.media.AfinityBoxSet
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinitySeason
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.data.models.media.AfinityVideoPlaylist
import com.makd.afinity.navigation.LocalShowRatings
import com.makd.afinity.ui.preview.FontScalePreviews
import com.makd.afinity.ui.preview.PreviewCardRow
import com.makd.afinity.ui.preview.PreviewData
import com.makd.afinity.ui.preview.PreviewHost
import com.makd.afinity.ui.preview.StressPreviews
import com.makd.afinity.ui.preview.WidthPreviews
import com.makd.afinity.ui.theme.CardDimensions

fun AfinityItem.hasCardMetadata(showRatings: Boolean): Boolean {
    val year =
        when (this) {
            is AfinityMovie -> productionYear
            is AfinityShow -> productionYear
            else -> null
        }
    if (year != null) return true
    if (!showRatings) return false
    val communityRating =
        when (this) {
            is AfinityMovie -> communityRating
            is AfinityShow -> communityRating
            else -> null
        }
    if (communityRating != null) return true
    return this is AfinityMovie && criticRating != null
}

@Composable
@ReadOnlyComposable
fun mediaItemRowHeight(items: List<AfinityItem>, cardWidth: Dp, aspectRatio: Float): Dp {
    val hasSecondLine = items.any {
        it is AfinityMovie || it is AfinityShow || it is AfinityEpisode
    }
    return CardDimensions.rowHeight(
        cardWidth,
        aspectRatio,
        metadataHeight = if (hasSecondLine) CardDimensions.metadataLine else 0.dp,
    )
}

@Composable
fun MediaItemCard(
    item: AfinityItem,
    onClick: () -> Unit,
    cardWidth: Dp,
    modifier: Modifier = Modifier,
    isUnavailable: Boolean = false,
    aspectRatio: Float = CardDimensions.ASPECT_RATIO_PORTRAIT,
    subtitle: String? = null,
    imageUrlOverride: String? = null,
    blurHashOverride: String? = null,
) {
    val effectiveAspectRatio =
        if (item is AfinityVideoPlaylist) CardDimensions.ASPECT_RATIO_SQUARE else aspectRatio

    Column(modifier = modifier.width(cardWidth)) {
        ItemCard(
            item = item,
            onClick = onClick,
            shape = CardDefaults.shape,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().aspectRatio(effectiveAspectRatio),
        ) {
            val imageUrl =
                imageUrlOverride ?: item.images.primaryImageUrl ?: item.images.backdropImageUrl
            val blurHash =
                if (imageUrlOverride != null) {
                    blurHashOverride
                } else {
                    item.images.primaryBlurHash ?: item.images.backdropBlurHash
                }
            AsyncImage(
                imageUrl = imageUrl,
                contentDescription = item.name,
                blurHash = blurHash,
                targetWidth = cardWidth,
                targetHeight = cardWidth / effectiveAspectRatio,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(if (isUnavailable) 0.4f else 1f),
            )

            if (isUnavailable) {
                UnavailableBadge(modifier = Modifier.align(Alignment.TopStart))
            }

            val visuallyPlayed = item.played

            when {
                visuallyPlayed -> {
                    PlayedBadge(modifier = Modifier.align(Alignment.TopEnd))
                }

                item is AfinityShow || item is AfinitySeason -> {
                    val displayCount =
                        when (item) {
                            is AfinityShow -> item.unplayedItemCount ?: item.episodeCount
                            is AfinitySeason -> item.unplayedItemCount ?: item.episodeCount
                            else -> 0
                        }

                    displayCount?.let { count ->
                        if (count > 0) {
                            MediaCountBadge(
                                text =
                                    if (count > 99) stringResource(R.string.home_episode_count_plus)
                                    else stringResource(R.string.home_episode_count_fmt, count),
                                modifier = Modifier.align(Alignment.TopEnd),
                                cardWidth = cardWidth,
                            )
                        }
                    }
                }

                item is AfinityVideoPlaylist -> {
                    val displayCount = item.itemCount
                    displayCount?.let { count ->
                        if (count > 0) {
                            MediaCountBadge(
                                text = "$count",
                                modifier = Modifier.align(Alignment.TopEnd),
                                cardWidth = cardWidth,
                            )
                        }
                    }
                }

                item is AfinityBoxSet -> {
                    val displayCount = item.unplayedItemCount ?: item.itemCount
                    displayCount?.let { count ->
                        if (count > 0) {
                            MediaCountBadge(
                                text = "$count",
                                modifier = Modifier.align(Alignment.TopEnd),
                                cardWidth = cardWidth,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val bodyMedium = MaterialTheme.typography.bodyMedium
        val titleStyle = remember(bodyMedium) { bodyMedium.copy(fontWeight = FontWeight.SemiBold) }
        Text(
            text = item.name,
            style = titleStyle,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            return@Column
        }

        val showRatings = LocalShowRatings.current
        val year =
            when (item) {
                is AfinityMovie -> item.productionYear
                is AfinityShow -> item.productionYear
                else -> null
            }
        val communityRating =
            if (showRatings) {
                when (item) {
                    is AfinityMovie -> item.communityRating
                    is AfinityShow -> item.communityRating
                    else -> null
                }
            } else {
                null
            }
        val criticRating = if (showRatings && item is AfinityMovie) item.criticRating else null

        MediaMetadataRow(
            year = year,
            communityRating = communityRating,
            criticRating = criticRating,
            spacing = 4.dp,
            showSeparators = true,
        )
    }
}

@Composable
private fun MediaItemCardRowPreviewContent() {
    PreviewHost {
        PreviewCardRow { cardWidth ->
            PreviewData.posterRow.forEach { item ->
                MediaItemCard(item = item, onClick = {}, cardWidth = cardWidth)
            }
        }
    }
}

@WidthPreviews
@Composable
private fun MediaItemCardWidthPreview() {
    MediaItemCardRowPreviewContent()
}

@FontScalePreviews
@Composable
private fun MediaItemCardFontScalePreview() {
    MediaItemCardRowPreviewContent()
}

@StressPreviews
@Composable
private fun MediaItemCardStressPreview() {
    MediaItemCardRowPreviewContent()
}
