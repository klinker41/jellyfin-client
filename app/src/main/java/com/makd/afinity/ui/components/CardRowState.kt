package com.makd.afinity.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

private val MediaGridCacheWindow =
    LazyLayoutCacheWindow(aheadFraction = 1.0f, behindFraction = 0.5f)
private val HomeListCacheWindow =
    LazyLayoutCacheWindow(aheadFraction = 0.75f, behindFraction = 0.5f)

/** Returns horizontal nested prefetch count tuned for folded/phone vs unfolded/tablet widths. */
fun nestedPrefetchCountForWidth(screenWidthDp: Int): Int =
    when {
        screenWidthDp < 600 -> 3
        screenWidthDp < 840 -> 5
        else -> 6
    }

/** Remembers a [LazyListState] for horizontal card rows with adaptive nested prefetching. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberCardRowListState(
    nestedPrefetchItemCount: Int = nestedPrefetchCountForWidth(windowWidthDp().value.toInt()),
): LazyListState {
    val prefetchStrategy =
        remember(nestedPrefetchItemCount) {
            LazyListPrefetchStrategy(nestedPrefetchItemCount = nestedPrefetchItemCount)
        }
    return rememberLazyListState(prefetchStrategy = prefetchStrategy)
}

/** Remembers a [LazyGridState] with a cache window tuned for multi-column media grids. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberMediaGridState(): LazyGridState =
    rememberLazyGridState(cacheWindow = MediaGridCacheWindow)

/** Remembers a [LazyListState] with a cache window tuned for vertical home rows. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberHomeListState(): LazyListState =
    rememberLazyListState(cacheWindow = HomeListCacheWindow)
