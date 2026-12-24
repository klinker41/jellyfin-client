package com.makd.afinity.ui.item.components.shared

import androidx.annotation.StringRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.data.models.extensions.primaryBlurHash
import com.makd.afinity.data.models.extensions.primaryImageUrl
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityVideo
import com.makd.afinity.ui.components.AsyncImage
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.components.LocalDetailEdgePadding
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.theme.CardDimensions.landscapeWidth
import com.makd.afinity.ui.utils.tvFocusRing
import org.jellyfin.sdk.model.api.ExtraType

@Composable
fun SpecialFeaturesSection(
    specialFeatures: List<AfinityItem>,
    onItemClick: (AfinityItem) -> Unit,
    widthSizeClass: WindowWidthSizeClass,
) {
    val cardWidth = widthSizeClass.landscapeWidth
    val fixedRowHeight =
        CardDimensions.rowHeight(
            cardWidth,
            CardDimensions.ASPECT_RATIO_LANDSCAPE,
            titleHeight = CardDimensions.textHeight(MaterialTheme.typography.labelSmall),
        )
    val edgePadding = LocalDetailEdgePadding.current

    if (specialFeatures.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(CardDimensions.RowTitleGap)) {
            DetailSectionTitle(
                text = stringResource(R.string.special_features_title),
                modifier = Modifier.padding(start = edgePadding.start, end = edgePadding.end),
            )

            CardRow(
                modifier = Modifier.fillMaxWidth().height(fixedRowHeight),
                contentPadding = edgePadding.asPaddingValues(),
            ) {
                items(
                    items = specialFeatures,
                    key = { it.id.toString() },
                    contentType = { "special_feature_card" },
                ) { feature ->
                    SpecialFeatureCard(
                        feature = feature,
                        onClick = { onItemClick(feature) },
                        cardWidth = cardWidth,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecialFeatureCard(feature: AfinityItem, onClick: () -> Unit, cardWidth: Dp) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(modifier = Modifier.width(cardWidth)) {
        Card(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier =
                Modifier.fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .tvFocusRing(interactionSource, CardDefaults.shape),
            colors =
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    imageUrl = feature.images.primaryImageUrl,
                    contentDescription = feature.name,
                    blurHash = feature.images.primaryBlurHash,
                    targetWidth = cardWidth,
                    targetHeight = cardWidth * 9f / 16f,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val extraTypeRes = (feature as? AfinityVideo)?.extraType?.toStringRes()
        Text(
            text = extraTypeRes?.let { stringResource(it) } ?: "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier.height(CardDimensions.textHeight(MaterialTheme.typography.labelSmall)),
        )

        Text(
            text = feature.name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
        )
    }
}

@StringRes
private fun ExtraType.toStringRes(): Int? =
    when (this) {
        ExtraType.CLIP -> R.string.extra_type_clip
        ExtraType.TRAILER -> R.string.extra_type_trailer
        ExtraType.BEHIND_THE_SCENES -> R.string.extra_type_behind_the_scenes
        ExtraType.DELETED_SCENE -> R.string.extra_type_deleted_scene
        ExtraType.INTERVIEW -> R.string.extra_type_interview
        ExtraType.SCENE -> R.string.extra_type_scene
        ExtraType.SAMPLE -> R.string.extra_type_sample
        ExtraType.THEME_SONG -> R.string.extra_type_theme_song
        ExtraType.THEME_VIDEO -> R.string.extra_type_theme_video
        ExtraType.FEATURETTE -> R.string.extra_type_featurette
        ExtraType.SHORT -> R.string.extra_type_short
        ExtraType.UNKNOWN -> null
    }
