package com.makd.afinity.ui.home.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.makd.afinity.R
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.ui.components.CardRow
import com.makd.afinity.ui.components.ContinueWatchingCard
import com.makd.afinity.ui.components.rememberCardRowListState
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.theme.CardDimensions.landscapeWidth

@Composable
fun NextUpSection(
    episodes: List<AfinityEpisode>,
    onEpisodeClick: (AfinityEpisode) -> Unit,
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    scrollState: LazyListState = rememberCardRowListState(),
) {
    val cardWidth = widthSizeClass.landscapeWidth
    val fixedRowHeight = CardDimensions.rowHeight(cardWidth, CardDimensions.ASPECT_RATIO_LANDSCAPE)

    DisposableEffect(episodes.firstOrNull()?.id) {
        if (
            episodes.isNotEmpty() &&
                scrollState.firstVisibleItemIndex == 0 &&
                !scrollState.isScrollInProgress
        ) {
            scrollState.requestScrollToItem(0)
        }
        onDispose {}
    }

    Column(modifier = modifier) {
        HomeSectionHeader(
            title = stringResource(R.string.home_next_up),
            modifier = Modifier.padding(horizontal = CardDimensions.RowGutter),
        )

        CardRow(
            state = scrollState,
            modifier = Modifier.fillMaxWidth().height(fixedRowHeight),
            contentPadding = CardDimensions.RowContentPadding,
            closesGaps = true,
        ) {
            items(
                items = episodes,
                key = { episode -> "nextup_${episode.id}" },
                contentType = { "nextup_card" },
            ) { episode ->
                ContinueWatchingCard(
                    item = episode,
                    onClick = { onEpisodeClick(episode) },
                    cardWidth = cardWidth,
                )
            }
        }
    }
}
