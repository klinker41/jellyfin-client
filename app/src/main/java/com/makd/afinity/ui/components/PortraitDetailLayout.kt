package com.makd.afinity.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.makd.afinity.ui.utils.bottomOverlap

private val ImageHeroMaxBackdropHeight = 560.dp
private const val ImageHeroBackdropFraction = 0.5f
private const val ImageHeroPhotoFraction = 0.6f
private val ImageHeroOverlap = 110.dp
private val CoverHeroTopOffset = 60.dp

enum class ImageHeroKind {
    Backdrop,
    Photo,
}

sealed interface PortraitHero {
    data class Image(
        val kind: ImageHeroKind,
        val backdrop: List<Pair<String, String?>>,
        val contentDescription: String? = null,
    ) : PortraitHero

    data class Cover(
        val backdrop: List<Pair<String, String?>>,
        val customBackdrop: (@Composable () -> Unit)? = null,
    ) : PortraitHero
}

@Composable
fun PortraitDetailLayout(
    hero: PortraitHero,
    listState: LazyListState,
    header: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    listVerticalArrangement: Arrangement.Vertical = Arrangement.Top,
    edgeToEdgeItems: Boolean = false,
    title: @Composable ColumnScope.() -> Unit = {},
    isLoaded: Boolean = true,
    items: LazyListScope.() -> Unit,
) {
    val drawerStartInset = LocalPinnedDrawerStartInset.current
    val edgePadding =
        DetailEdgePadding(
            start = DetailGutter + drawerStartInset,
            end = DetailGutter,
        )
    val itemEdgePadding = if (edgeToEdgeItems) edgePadding else DetailEdgePadding.Zero

    CompositionLocalProvider(LocalDetailEdgePadding provides itemEdgePadding) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = detailListBottomPadding()),
            verticalArrangement = listVerticalArrangement,
        ) {
            when (hero) {
                is PortraitHero.Image -> {
                    item(key = "hero") { ImageHero(hero) }
                    item(key = "header") {
                        DetailHeader(
                            isLoaded = isLoaded,
                            title = {
                                CompositionLocalProvider(
                                    LocalDetailEdgePadding provides DetailEdgePadding.Zero,
                                    LocalPinnedDrawerStartInset provides 0.dp,
                                ) {
                                    title()
                                }
                            },
                            modifier =
                                Modifier.padding(start = edgePadding.start, end = edgePadding.end),
                        ) {
                            CompositionLocalProvider(
                                LocalDetailEdgePadding provides DetailEdgePadding.Zero,
                                LocalPinnedDrawerStartInset provides 0.dp,
                            ) {
                                header()
                            }
                        }
                    }
                }
                is PortraitHero.Cover ->
                    item(key = "header") { CoverHero(hero, edgePadding, header) }
            }
            if (!edgeToEdgeItems && drawerStartInset > 0.dp) {
                StartInsetLazyListScope(this, drawerStartInset).items()
            } else {
                items()
            }
        }
    }
}

private class StartInsetLazyListScope(
    private val delegate: LazyListScope,
    private val startInset: Dp,
) : LazyListScope by delegate {
    override fun item(
        key: Any?,
        contentType: Any?,
        content: @Composable LazyItemScope.() -> Unit,
    ) {
        val inset = startInset
        delegate.item(key = key, contentType = contentType) {
            PinnedDrawerStartInsetItemBox(inset) { content() }
        }
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        val inset = startInset
        delegate.items(count = count, key = key, contentType = contentType) { index ->
            PinnedDrawerStartInsetItemBox(inset) { itemContent(index) }
        }
    }
}

@Composable
private fun PinnedDrawerStartInsetItemBox(startInset: Dp, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(start = startInset)) {
        CompositionLocalProvider(
            LocalDetailEdgePadding provides DetailEdgePadding.Zero,
            LocalPinnedDrawerStartInset provides 0.dp,
        ) {
            content()
        }
    }
}

@Composable
fun portraitHeroHeight(kind: ImageHeroKind = ImageHeroKind.Backdrop): Dp {
    val screenHeight = windowHeightDp()
    return when (kind) {
        ImageHeroKind.Backdrop ->
            (screenHeight * ImageHeroBackdropFraction).coerceAtMost(ImageHeroMaxBackdropHeight)
        ImageHeroKind.Photo -> screenHeight * ImageHeroPhotoFraction
    }
}

@Composable
private fun ImageHero(hero: PortraitHero.Image) {
    val screenWidth = windowWidthDp()
    val heroHeight = portraitHeroHeight(hero.kind)

    var urlIndex by remember(hero.backdrop) { mutableIntStateOf(0) }
    val current = hero.backdrop.getOrNull(urlIndex)
    val fadeColor = MaterialTheme.colorScheme.background

    Box(modifier = Modifier.bottomOverlap(ImageHeroOverlap).fillMaxWidth().height(heroHeight)) {
        AsyncImage(
            imageUrl = current?.first,
            contentDescription = hero.contentDescription,
            blurHash = current?.second,
            targetWidth = screenWidth,
            targetHeight = heroHeight,
            useLowResPlaceholder = true,
            onError = {
                if (urlIndex < hero.backdrop.lastIndex) {
                    urlIndex++
                }
            },
            modifier =
                Modifier.fillMaxSize().drawWithCache {
                    val fadeStart =
                        (size.height - HeroFadeHeight.toPx()).coerceAtLeast(size.height * 0.35f)
                    val fadeColors = heroFadeOverlayColors(fadeColor)
                    val gradient =
                        Brush.verticalGradient(
                            colors = fadeColors,
                            startY = fadeStart,
                            endY = size.height,
                        )
                    onDrawWithContent {
                        drawContent()
                        drawRect(gradient)
                    }
                },
            contentScale = ContentScale.Crop,
            alignment =
                when (hero.kind) {
                    ImageHeroKind.Backdrop -> Alignment.TopCenter
                    ImageHeroKind.Photo -> Alignment.Center
                },
        )
    }
}

@Composable
fun DetailCoverImage(
    imageUrl: String?,
    contentDescription: String?,
    blurHash: String? = null,
    width: Dp = DetailCoverSize,
    height: Dp = DetailCoverSize,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    if (imageUrl != null) {
        AsyncImage(
            imageUrl = imageUrl,
            contentDescription = contentDescription,
            blurHash = blurHash,
            targetWidth = width,
            targetHeight = height,
            useLowResPlaceholder = true,
            modifier = modifier.size(width, height).shadow(12.dp, shape).clip(shape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Card(
            modifier = modifier.size(width, height),
            shape = shape,
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
        ) {}
    }
}

@Composable
fun DetailCoverTitle(title: String, subtitle: String? = null) {
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
    if (subtitle != null) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CoverHero(
    hero: PortraitHero.Cover,
    edgePadding: DetailEdgePadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.matchParentSize()) {
            if (hero.customBackdrop != null) hero.customBackdrop.invoke()
            else DetailBackdrop(BackdropStyle.BlurredCover, hero.backdrop)
        }
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = edgePadding.start, end = edgePadding.end)
                    .statusBarsPadding()
                    .padding(top = CoverHeroTopOffset),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CompositionLocalProvider(
                LocalDetailEdgePadding provides DetailEdgePadding.Zero,
                LocalPinnedDrawerStartInset provides 0.dp,
            ) {
                content()
            }
        }
    }
}
