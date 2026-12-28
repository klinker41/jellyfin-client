package com.makd.afinity.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import com.makd.afinity.R
import com.makd.afinity.data.models.extensions.backdropBlurHash
import com.makd.afinity.data.models.extensions.backdropImageUrl
import com.makd.afinity.data.models.extensions.logoImageUrlWithTransparency
import com.makd.afinity.data.models.extensions.primaryBlurHash
import com.makd.afinity.data.models.extensions.primaryImageUrl
import com.makd.afinity.data.models.media.AfinityEpisode
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.data.models.media.AfinityMovie
import com.makd.afinity.data.models.media.AfinityShow
import com.makd.afinity.navigation.LocalShowRatings
import com.makd.afinity.ui.theme.AfinityMaterialTheme
import com.makd.afinity.ui.theme.CardDimensions
import com.makd.afinity.ui.utils.LocalIsTelevision
import com.makd.afinity.ui.utils.bottomOverlap
import com.makd.afinity.util.formatOneDecimal
import com.makd.afinity.util.perfTraceAsync
import java.util.UUID
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber

internal const val DEFAULT_HERO_SLIDE_SECONDS = 5
private val HeroMaxHeight = 560.dp
internal val HeroFadeHeight = 135.dp
private const val HeroDimAlpha = 0.25f
private const val HeroPortraitFraction = 0.65f
private const val HeroLandscapeFraction = 0.95f
private const val HeroSplitFraction = 0.85f
internal val HeroSplitOverlap = 100.dp
private const val HeroSplitArtworkFraction = 0.8f
private const val HeroSplitDimAlpha = 0.1f
private const val HeroSplitFadeCenterY = 0.2f
private const val HeroSplitFadeReachX = 1f
private const val HeroSplitFadeReachY = 1.4f
private const val HeroSplitFadeSolid = 0.4f
private const val HeroSplitDetailsFraction = 0.4f
private val HeroSplitTopGap = 8.dp
private const val HeroSlideZoom = 1.1f
private const val HeroSlideFadeSpan = 0.75f
private val HeroSplitArtworkAlignment = BiasAlignment(0.3f, -0.2f)
private val HeroLogoHeight = 140.dp
private const val HeroLogoPortraitWidthFraction = 0.8f
private const val HeroLogoLandscapeWidthFraction = 0.4f
private const val HeroLandscapeLogoHeightFraction = 0.25f
internal const val LIGHT_BACKGROUND_LUMINANCE = 0.5f

private const val HeroToneSampleWidth = 160
private const val HeroCenteredToneWidthFraction = 0.7f
private val HeroDarkText = Color(0xFF111111)
private val HeroTextShadowBlur = 6.dp
private const val HeroTextShadowAlpha = 0.45f

private val HeroButtonSize = 48.dp
private val HeroButtonIconSize = 22.dp
private val HeroButtonPlayIconSize = 24.dp
private val HeroRichButtonSize = 36.dp
private val HeroButtonMinSize = 40.dp
private val HeroButtonMaxSize = 56.dp

internal val HeroFadeStops =
    listOf(
        Color.Black,
        Color.Black.copy(alpha = 0.98f),
        Color.Black.copy(alpha = 0.91f),
        Color.Black.copy(alpha = 0.82f),
        Color.Black.copy(alpha = 0.70f),
        Color.Black.copy(alpha = 0.57f),
        Color.Black.copy(alpha = 0.43f),
        Color.Black.copy(alpha = 0.30f),
        Color.Black.copy(alpha = 0.18f),
        Color.Black.copy(alpha = 0.09f),
        Color.Black.copy(alpha = 0.02f),
        Color.Transparent,
    )

internal val LocalHeroPictureShown = staticCompositionLocalOf<((UUID) -> Unit)?> { null }

private val HeroFadeStopAlphas = FloatArray(HeroFadeStops.size) { HeroFadeStops[it].alpha }

private fun PagerState.offsetFrom(page: Int): Float =
    (currentPage - page) + currentPageOffsetFraction

internal fun heroFadeOverlayColors(fadeColor: Color): List<Color> = HeroFadeStops.map {
    fadeColor.copy(alpha = 1f - it.alpha)
}

private val LocalHeroPageColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

private val LocalHeroTextShadow = staticCompositionLocalOf<Shadow?> { null }

private class HeroTextRegionTracker {
    var container: LayoutCoordinates? = null
    var column: LayoutCoordinates? = null
    var logo: LayoutCoordinates? = null
    var region by mutableStateOf<HeroTextRegion?>(null)
        private set

    fun update() {
        val container = container?.takeIf { it.isAttached } ?: return
        val column = column?.takeIf { it.isAttached } ?: return
        val bounds = container.localBoundingBoxOf(column, clipBounds = false)
        val top =
            logo
                ?.takeIf { it.isAttached }
                ?.let { container.localBoundingBoxOf(it, clipBounds = false).bottom } ?: bounds.top
        val nextRegion =
            HeroTextRegion(
                left = bounds.left,
                top = top,
                right = bounds.right,
                bottom = bounds.bottom,
                heroWidth = container.size.width.toFloat(),
                heroHeight = container.size.height.toFloat(),
            )
        if (region != nextRegion) {
            region = nextRegion
        }
    }
}

internal fun heroLogoUrl(item: AfinityItem): String? = item.images.logoImageUrlWithTransparency()

private fun heroArtworkUrl(item: AfinityItem): String? =
    item.images.backdropImageUrl ?: item.images.primaryImageUrl

internal fun heroSplitArtworkWidth(screenWidth: Dp): Dp = screenWidth * HeroSplitArtworkFraction

internal fun heroGenres(item: AfinityItem): List<String> =
    when (item) {
        is AfinityMovie -> item.genres
        is AfinityShow -> item.genres
        else -> emptyList()
    }

private fun heroBackdropUrl(item: AfinityItem): String? =
    item.images.backdropImageUrl ?: item.images.primaryImageUrl

private suspend fun loadHeroBackdropSample(context: Context, url: String): HeroBackdropSample? {
    val request =
        ImageRequest.Builder(context)
            .data(optimizedImageUrl(url, HeroToneSampleWidth))
            .size(HeroToneSampleWidth, HeroToneSampleWidth)
            .allowHardware(false)
            .build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
    return withContext(Dispatchers.Default) {
        val decoded = result.image.asDrawable(context.resources).toBitmap()
        val bitmap =
            if (decoded.config == Bitmap.Config.HARDWARE) {
                decoded.copy(Bitmap.Config.ARGB_8888, false) ?: return@withContext null
            } else {
                decoded
            }
        if (bitmap.width <= 0 || bitmap.height <= 0) return@withContext null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        HeroBackdropSample(bitmap.width, bitmap.height, pixels)
    }
}

private fun heroTextTone(
    sample: HeroBackdropSample?,
    region: HeroTextRegion?,
    fadeHeight: Float,
    pageColor: Color,
): HeroTextTone? {
    if (sample == null || region == null) return null
    val inset = (region.right - region.left) * (1f - HeroCenteredToneWidthFraction) / 2f
    val sampled = region.copy(left = region.left + inset, right = region.right - inset)
    return measureHeroTextTone(
            sample = sample,
            region = sampled,
            fadeStart = max(region.heroHeight - fadeHeight, region.heroHeight * 0.35f),
            fadeStops = HeroFadeStopAlphas,
            dimAlpha = HeroDimAlpha,
            pageArgb = pageColor.toArgb(),
            darkTextArgb = HeroDarkText.toArgb(),
            zoom = HeroSlideZoom,
        )
        ?.tone
}

internal fun heroFullBleedHeight(screenHeightDp: Dp, isLandscape: Boolean): Dp =
    (screenHeightDp * (if (isLandscape) HeroSplitFraction else HeroPortraitFraction)).coerceAtMost(
        HeroMaxHeight,
    )

private fun heroLandscapeLogoHeight(containerHeight: Dp, maxHeight: Dp): Dp =
    minOf(maxHeight, containerHeight * HeroLandscapeLogoHeightFraction)

@Composable
@ReadOnlyComposable
fun heroCarouselLayoutHeight(): Dp {
    val screenHeightDp = windowHeightDp()
    val isLandscape = isLandscapeWindow()
    val isTelevision = LocalIsTelevision.current
    return when {
        isLandscape -> heroFullBleedHeight(screenHeightDp, isLandscape = true) - HeroSplitOverlap
        else -> heroFullBleedHeight(screenHeightDp, isLandscape = false)
    }
}

@Composable
fun HeroCarousel(
    items: List<AfinityItem>,
    onWatchNowClick: (AfinityItem) -> Unit,
    onPlayTrailerClick: (AfinityItem) -> Unit,
    onMoreInformationClick: (AfinityItem) -> Unit,
    modifier: Modifier = Modifier,
    isScrolling: Boolean = false,
    isScrollingProvider: (() -> Boolean)? = null,
    slideSeconds: Int = DEFAULT_HERO_SLIDE_SECONDS,
) {
    if (items.isEmpty()) return

    val isLandscape = isLandscapeWindow()
    val isTelevision = LocalIsTelevision.current

    val density = LocalDensity.current
    val screenWidthDp = windowWidthDp()
    val screenHeightDp = windowHeightDp()

    val infinitePageCount = Int.MAX_VALUE
    val middleStart = infinitePageCount / 2
    val adjustedStart = middleStart - (middleStart % items.size)

    val pagerState =
        rememberPagerState(initialPage = adjustedStart, pageCount = { infinitePageCount })

    val fullBleedHeight = heroFullBleedHeight(screenHeightDp, isLandscape)
    val logoSize =
        DpSize(
            screenWidthDp *
                (if (isLandscape) HeroLogoLandscapeWidthFraction
                else HeroLogoPortraitWidthFraction),
            minOf(HeroLogoHeight, fullBleedHeight * 0.25f),
        )

    var isHeroFocused by remember { mutableStateOf(false) }

    HeroCarouselAutoScrollAndPrefetch(
        pagerState = pagerState,
        items = items,
        isScrolling = isScrolling,
        isScrollingProvider = isScrollingProvider,
        isFocused = isHeroFocused,
        slideSeconds = slideSeconds,
        logoWidthPx = with(density) { logoSize.width.toPx().toInt() },
        logoHeightPx = with(density) { logoSize.height.toPx().toInt() },
    )

    HeroFullBleed(
        pagerState = pagerState,
        items = items,
        isLandscape = isLandscape,
        isTelevision = isTelevision,
        screenWidthDp = screenWidthDp,
        screenHeightDp = screenHeightDp,
        logoHeight = logoSize.height,
        onWatchNowClick = onWatchNowClick,
        onPlayTrailerClick = onPlayTrailerClick,
        onMoreInformationClick = onMoreInformationClick,
        modifier = modifier.onFocusChanged { isHeroFocused = it.hasFocus },
    )
}

@Composable
private fun HeroFullBleed(
    pagerState: PagerState,
    items: List<AfinityItem>,
    isLandscape: Boolean,
    isTelevision: Boolean,
    screenWidthDp: Dp,
    screenHeightDp: Dp,
    logoHeight: Dp,
    onWatchNowClick: (AfinityItem) -> Unit,
    onPlayTrailerClick: (AfinityItem) -> Unit,
    onMoreInformationClick: (AfinityItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val heroHeight = heroFullBleedHeight(screenHeightDp, isLandscape)

    val currentItem by
        remember(items) { derivedStateOf { items[pagerState.currentPage % items.size] } }
    val contentAlphaProvider: () -> Float =
        remember(pagerState) {
            { 1f - (kotlin.math.abs(pagerState.currentPageOffsetFraction) * 2f).coerceIn(0f, 1f) }
        }

    val colorScheme = MaterialTheme.colorScheme
    val isLightTheme = colorScheme.background.luminance() > LIGHT_BACKGROUND_LUMINANCE
    val pageColor = colorScheme.surface
    val context = LocalContext.current
    val urlRewriter = LocalImageUrlRewriter.current

    val sampleCache = remember(urlRewriter) { LruCache<String, HeroBackdropSample>(12) }
    val toneCache = remember(urlRewriter) { LruCache<String, HeroTextTone>(24) }
    val toneTracker = remember(isLandscape) { HeroTextRegionTracker() }
    val fadeHeightPx = with(LocalDensity.current) { HeroFadeHeight.toPx() }
    val currentUrl = remember(currentItem) { heroBackdropUrl(currentItem) }
    val textRegion = toneTracker.region
    val toneKey =
        remember(currentUrl, textRegion, isLandscape, fadeHeightPx, pageColor) {
            if (isLandscape) null
            else currentUrl?.let { "$it|$textRegion|$fadeHeightPx|${pageColor.toArgb()}" }
        }
    val cachedTone = remember(toneKey, toneCache) { toneKey?.let { toneCache.get(it) } }
    val measuredTone by
        produceState<HeroTextTone?>(
            initialValue = cachedTone,
            toneKey,
            toneCache,
            urlRewriter,
        ) {
            if (cachedTone != null) {
                value = cachedTone
                return@produceState
            }
            val url = currentUrl
            val key = toneKey
            val region = textRegion
            if (url == null || key == null || region == null) {
                value = null
                return@produceState
            }
            toneCache.get(key)?.let { cached ->
                value = cached
                return@produceState
            }
            val tone =
                perfTraceAsync("HeroTone.sampleAndMeasure") {
                    val sample =
                        sampleCache.get(url)
                            ?: run {
                                val rewritten = urlRewriter?.invoke(url) ?: url
                                loadHeroBackdropSample(context, rewritten)
                                    ?: if (rewritten != url) {
                                        loadHeroBackdropSample(context, url)
                                    } else {
                                        null
                                    }
                            }
                                ?.also { sampleCache.put(url, it) }
                    withContext(Dispatchers.Default) {
                        heroTextTone(sample, region, fadeHeightPx, pageColor)
                    }
                }
            if (tone != null) {
                toneCache.put(key, tone)
            }
            value = tone
        }

    LaunchedEffect(pagerState.settledPage, items, isLandscape, urlRewriter) {
        if (isLandscape || items.size < 2) return@LaunchedEffect
        val settled = pagerState.settledPage.mod(items.size)
        val neighbors = listOf(settled + 1, settled - 1).map { it.mod(items.size) }.distinct()
        for (index in neighbors) {
            val url = heroBackdropUrl(items[index]) ?: continue
            if (sampleCache.get(url) != null) continue
            val rewritten = urlRewriter?.invoke(url) ?: url
            val sample =
                loadHeroBackdropSample(context, rewritten)
                    ?: if (rewritten != url) loadHeroBackdropSample(context, url) else null
            if (sample != null) sampleCache.put(url, sample)
        }
    }

    val themeTone = if (isLightTheme) HeroTextTone.DARK else HeroTextTone.LIGHT
    val textTone = if (isLandscape) themeTone else cachedTone ?: measuredTone ?: themeTone

    val overlap = if (isLandscape) HeroSplitOverlap else 0.dp

    val pinnedDrawerInset = LocalPinnedDrawerStartInset.current

    Box(
        modifier =
            modifier.bottomOverlap(overlap).fillMaxWidth().height(heroHeight).onPlaced {
                toneTracker.container = it
                toneTracker.update()
            },
    ) {
        HeroBackdrop(
            pagerState = pagerState,
            items = items,
            screenWidthDp = screenWidthDp,
            height = heroHeight,
            isLandscape = isLandscape,
        )

        Box(modifier = Modifier.fillMaxSize().padding(start = pinnedDrawerInset)) {
            HeroTextColors(tone = textTone, shadow = !isLandscape) {
                if (isLandscape) {
                    HeroContentRich(
                        currentItem = currentItem,
                        items = items,
                        pagerState = pagerState,
                        contentAlpha = contentAlphaProvider,
                        screenWidthDp = screenWidthDp,
                        logoHeight = logoHeight,
                        heroHeight = heroHeight,
                        onWatchNowClick = onWatchNowClick,
                        onPlayTrailerClick = onPlayTrailerClick,
                        onMoreInformationClick = onMoreInformationClick,
                    )
                } else {
                    HeroContentCentered(
                        currentItem = currentItem,
                        items = items,
                        pagerState = pagerState,
                        contentAlpha = contentAlphaProvider,
                        toneTracker = toneTracker,
                        screenWidthDp = screenWidthDp,
                        logoHeight = logoHeight,
                        onWatchNowClick = onWatchNowClick,
                        onPlayTrailerClick = onPlayTrailerClick,
                        onMoreInformationClick = onMoreInformationClick,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeroTextColors(
    tone: HeroTextTone = HeroTextTone.LIGHT,
    shadow: Boolean = false,
    content: @Composable () -> Unit,
) {
    val base = MaterialTheme.colorScheme
    val scheme =
        remember(base, tone) {
            when (tone) {
                HeroTextTone.LIGHT ->
                    base.copy(
                        onSurface = Color.White,
                        onSurfaceVariant = Color.White.copy(alpha = 0.8f),
                        surface = Color.Black,
                    )
                HeroTextTone.DARK ->
                    base.copy(
                        onSurface = HeroDarkText,
                        onSurfaceVariant = HeroDarkText.copy(alpha = 0.8f),
                    )
            }
        }
    val shadowBlur = with(LocalDensity.current) { HeroTextShadowBlur.toPx() }
    val textShadow =
        remember(tone, shadow, shadowBlur) {
            if (shadow) {
                val halo = if (tone == HeroTextTone.LIGHT) Color.Black else Color.White
                Shadow(color = halo.copy(alpha = HeroTextShadowAlpha), blurRadius = shadowBlur)
            } else {
                null
            }
        }
    CompositionLocalProvider(
        LocalHeroPageColorScheme provides base,
        LocalHeroTextShadow provides textShadow,
    ) {
        AfinityMaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable
@ReadOnlyComposable
internal fun heroButtonColors(): Pair<Color, Color> {
    val scheme = LocalHeroPageColorScheme.current ?: MaterialTheme.colorScheme
    return if (scheme.background.luminance() > LIGHT_BACKGROUND_LUMINANCE) {
        Color.Black to Color.White
    } else {
        scheme.surface to scheme.onSurface
    }
}

@Composable
internal fun HeroCarouselAutoScrollAndPrefetch(
    pagerState: PagerState,
    items: List<AfinityItem>,
    isScrolling: Boolean,
    isScrollingProvider: (() -> Boolean)?,
    isFocused: Boolean,
    slideSeconds: Int,
    logoWidthPx: Int,
    logoHeightPx: Int,
    artworkSize: IntSize? = null,
) {
    val context = LocalContext.current
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val scrollInProgress by
        remember(isScrollingProvider, isScrolling) {
            derivedStateOf { isScrollingProvider?.invoke() ?: isScrolling }
        }

    LaunchedEffect(pagerState.settledPage, scrollInProgress, isDragged, isFocused, slideSeconds) {
        if (!isDragged && !isFocused && !scrollInProgress && items.size > 1) {
            if (
                !pagerState.isScrollInProgress &&
                    kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.001f
            ) {
                try {
                    pagerState.animateScrollToPage(pagerState.currentPage)
                } catch (e: Exception) {
                    Timber.w("Carousel recovery interrupted: ${e.message}")
                }
            }

            if (slideSeconds <= 0) return@LaunchedEffect

            delay(slideSeconds.seconds)

            try {
                pagerState.animateScrollToPage(
                    page = pagerState.currentPage + 1,
                    animationSpec = tween(durationMillis = 800),
                )
            } catch (e: Exception) {
                Timber.w("Hero carousel animation interrupted: ${e.message}")
            }
        }
    }

    val originalImages = LocalOriginalImages.current
    LaunchedEffect(
        pagerState.currentPage,
        items,
        logoWidthPx,
        logoHeightPx,
        artworkSize,
        originalImages,
    ) {
        if (items.size < 2) return@LaunchedEffect
        val current = pagerState.currentPage
        val neighbours = listOf(current + 1, current - 1).map { it.mod(items.size) }.distinct()
        for (index in neighbours) {
            val item = items[index]
            val logoUrl = heroLogoUrl(item)
            if (logoUrl != null) {
                val logoData =
                    if (originalImages) originalImageUrl(logoUrl)
                    else optimizedImageUrl(logoUrl, logoWidthPx, heightPx = logoHeightPx)
                val logoRequest =
                    ImageRequest.Builder(context)
                        .data(logoData)
                        .size(logoWidthPx, logoHeightPx)
                        .build()
                context.imageLoader.enqueue(logoRequest)
            }
            val artworkUrl = heroArtworkUrl(item)
            if (artworkSize != null && artworkUrl != null) {
                val artworkData =
                    if (originalImages) originalImageUrl(artworkUrl)
                    else
                        optimizedImageUrl(
                            artworkUrl,
                            artworkSize.width,
                            heightPx = artworkSize.height,
                        )
                val artworkRequest =
                    ImageRequest.Builder(context)
                        .data(artworkData)
                        .size(artworkSize.width, artworkSize.height)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .build()
                context.imageLoader.enqueue(artworkRequest)
            }
        }
    }
}

@Composable
internal fun HeroBackdrop(
    pagerState: PagerState,
    items: List<AfinityItem>,
    screenWidthDp: Dp,
    height: Dp,
    isLandscape: Boolean,
    pagesKeptReady: Int = 1,
) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = pagesKeptReady,
        key = { page -> "hero_page_$page" },
    ) { page ->
        val actualIndex = page % items.size
        val item = items[actualIndex]
        val slide = { pagerState.offsetFrom(page) * direction }
        val heldInPlace =
            Modifier.fillMaxSize().graphicsLayer { translationX = slide() * size.width }
        val onLoaded = rememberHeroPictureLoaded(item.id, page, pagerState)
        if (isLandscape) {
            HeroSplitArtwork(
                item = item,
                width = heroSplitArtworkWidth(screenWidthDp),
                height = height,
                slide = slide,
                onLoaded = onLoaded,
                modifier = heldInPlace.wrapContentWidth(Alignment.End),
            )
        } else {
            AsyncImage(
                imageUrl = item.images.backdropImageUrl ?: item.images.primaryImageUrl,
                contentDescription = item.name,
                onSuccess = onLoaded,
                onError = onLoaded,
                blurHash = item.images.backdropBlurHash ?: item.images.primaryBlurHash,
                targetWidth = screenWidthDp,
                targetHeight = height,
                contentScale = ContentScale.Crop,
                modifier =
                    heldInPlace
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            alpha = heroSlideAlpha(slide())
                        }
                        .drawWithCache {
                            val fadeStart =
                                (size.height - HeroFadeHeight.toPx()).coerceAtLeast(
                                    size.height * 0.35f,
                                )
                            val gradient =
                                Brush.verticalGradient(
                                    colors = HeroFadeStops,
                                    startY = fadeStart,
                                    endY = size.height,
                                )
                            onDrawWithContent {
                                drawContent()
                                drawRect(Color.Black.copy(alpha = HeroDimAlpha))
                                drawRect(gradient, blendMode = BlendMode.DstIn)
                            }
                        }
                        .heroDrift(slide),
            )
        }
    }
}

@Composable
private fun rememberHeroPictureLoaded(
    itemId: UUID,
    page: Int,
    pagerState: PagerState,
): () -> Unit {
    val onPictureShown = LocalHeroPictureShown.current
    var isLoaded by remember(itemId) { mutableStateOf(false) }
    LaunchedEffect(itemId, page, pagerState, onPictureShown) {
        if (onPictureShown == null) return@LaunchedEffect
        snapshotFlow { isLoaded && pagerState.currentPage == page }.first { it }
        onPictureShown(itemId)
    }
    return remember(itemId) { { isLoaded = true } }
}

@Composable
private fun HeroSplitArtwork(
    item: AfinityItem,
    width: Dp,
    height: Dp,
    slide: () -> Float,
    onLoaded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AsyncImage(
        imageUrl = heroArtworkUrl(item),
        contentDescription = item.name,
        onSuccess = onLoaded,
        onError = onLoaded,
        blurHash = item.images.backdropBlurHash ?: item.images.primaryBlurHash,
        targetWidth = width,
        targetHeight = height,
        contentScale = ContentScale.Crop,
        alignment = HeroSplitArtworkAlignment,
        modifier =
            modifier
                .width(width)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    alpha = heroSlideAlpha(slide())
                }
                .drawWithCache {
                    val center = Offset(size.width, size.height * HeroSplitFadeCenterY)
                    val radius = size.width * HeroSplitFadeReachX
                    val scaleY = size.height * HeroSplitFadeReachY / radius
                    val radial =
                        Brush.radialGradient(
                            0f to Color.Black,
                            HeroSplitFadeSolid to Color.Black,
                            1f to Color.Transparent,
                            center = center,
                            radius = radius,
                        )
                    val top = center.y - center.y / scaleY
                    val bottom = center.y + (size.height - center.y) / scaleY
                    val fadeStart =
                        (size.height - HeroFadeHeight.toPx()).coerceAtLeast(size.height * 0.35f)
                    val vertical =
                        Brush.verticalGradient(
                            colors = HeroFadeStops,
                            startY = fadeStart,
                            endY = size.height,
                        )
                    onDrawWithContent {
                        drawContent()
                        drawRect(Color.Black.copy(alpha = HeroSplitDimAlpha))
                        scale(scaleX = 1f, scaleY = scaleY, pivot = center) {
                            drawRect(
                                brush = radial,
                                topLeft = Offset(0f, top),
                                size = Size(size.width, bottom - top),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                        drawRect(vertical, blendMode = BlendMode.DstIn)
                    }
                }
                .heroDrift(slide),
    )
}

private fun heroSlideAlpha(slide: Float): Float =
    ((1f - kotlin.math.abs(slide)) / HeroSlideFadeSpan).coerceIn(0f, 1f)

private fun Modifier.heroDrift(slide: () -> Float): Modifier = graphicsLayer {
    scaleX = HeroSlideZoom
    scaleY = HeroSlideZoom
    translationX = -slide().coerceIn(-1f, 1f) * size.width * (HeroSlideZoom - 1f) / 2f
}

@Composable
@ReadOnlyComposable
internal fun heroButtonScale(baseSize: Dp): Float =
    CardDimensions.fontScaled(baseSize)
        .coerceIn(minOf(baseSize, HeroButtonMinSize), HeroButtonMaxSize) / baseSize

@Composable
internal fun HeroPagerIndicator(
    pagerState: PagerState,
    size: Int,
    modifier: Modifier = Modifier,
) {
    val colorScheme = LocalHeroPageColorScheme.current ?: MaterialTheme.colorScheme
    WormPagerIndicator(
        pageCount = size,
        pageFractionProvider = {
            pagerState.currentPage % size + pagerState.currentPageOffsetFraction
        },
        activeColor = colorScheme.primary,
        inactiveColor = colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        modifier = modifier,
    )
}

@Composable
private fun BoxScope.HeroContentCentered(
    currentItem: AfinityItem,
    items: List<AfinityItem>,
    pagerState: PagerState,
    contentAlpha: () -> Float,
    toneTracker: HeroTextRegionTracker,
    screenWidthDp: Dp,
    logoHeight: Dp,
    onWatchNowClick: (AfinityItem) -> Unit,
    onPlayTrailerClick: (AfinityItem) -> Unit,
    onMoreInformationClick: (AfinityItem) -> Unit,
) {
    val buttonScale = heroButtonScale(HeroButtonSize)
    val (buttonContainer, buttonContent) = heroButtonColors()
    val bottomPad = if (logoHeight < 120.dp) 64.dp else 80.dp
    val textShadow = LocalHeroTextShadow.current

    Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Column(
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = bottomPad)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = contentAlpha() }
                    .onPlaced {
                        toneTracker.column = it
                        toneTracker.update()
                    },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier.fillMaxWidth(HeroLogoPortraitWidthFraction)
                        .height(logoHeight)
                        .onPlaced {
                            toneTracker.logo = it
                            toneTracker.update()
                        },
                contentAlignment = Alignment.Center,
            ) {
                currentItem.images.logo?.let { _ ->
                    AsyncImage(
                        imageUrl = heroLogoUrl(currentItem),
                        contentDescription = currentItem.name,
                        blurHash = null,
                        targetWidth = screenWidthDp * HeroLogoPortraitWidthFraction,
                        targetHeight = logoHeight,
                        modifier =
                            Modifier.fillMaxHeight().wrapContentWidth(Alignment.CenterHorizontally),
                        contentScale = ContentScale.Fit,
                    )
                }
                    ?: run {
                        Text(
                            text = currentItem.name,
                            style =
                                (if (logoHeight < 110.dp) MaterialTheme.typography.headlineLarge
                                    else MaterialTheme.typography.displaySmall)
                                    .copy(fontWeight = FontWeight.Bold, shadow = textShadow),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
            }

            HeroMetadata(currentItem)

            val genres = heroGenres(currentItem)
            if (genres.isNotEmpty()) {
                Text(
                    text = genres.take(3).joinToString(", "),
                    style =
                        MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium,
                            shadow = textShadow,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    Box(
        modifier =
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        IconButton(
            onClick = { onMoreInformationClick(currentItem) },
            modifier =
                Modifier.align(Alignment.CenterStart)
                    .size(HeroButtonSize * buttonScale)
                    .background(buttonContainer.copy(alpha = 0.8f), CircleShape),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_info),
                contentDescription = stringResource(R.string.hero_btn_more_info),
                tint = buttonContent,
                modifier = Modifier.size(HeroButtonIconSize * buttonScale),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            IconButton(
                onClick = { onPlayTrailerClick(currentItem) },
                modifier =
                    Modifier.size(HeroButtonSize * buttonScale)
                        .background(buttonContainer.copy(alpha = 0.8f), CircleShape),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_video),
                    contentDescription = stringResource(R.string.hero_btn_play_trailer),
                    tint = buttonContent,
                    modifier = Modifier.size(HeroButtonIconSize * buttonScale),
                )
            }
            IconButton(
                onClick = { onWatchNowClick(currentItem) },
                modifier =
                    Modifier.size(HeroButtonSize * buttonScale)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_player_play_filled),
                    contentDescription = stringResource(R.string.hero_btn_play_media),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(HeroButtonPlayIconSize * buttonScale),
                )
            }
        }
    }

    if (items.size > 1) {
        HeroPagerIndicator(
            pagerState = pagerState,
            size = items.size,
            modifier = Modifier.align(Alignment.BottomCenter).padding(40.dp),
        )
    }
}

@Composable
private fun HeroContentRich(
    currentItem: AfinityItem,
    items: List<AfinityItem>,
    pagerState: PagerState,
    contentAlpha: () -> Float,
    screenWidthDp: Dp,
    logoHeight: Dp,
    heroHeight: Dp,
    onWatchNowClick: (AfinityItem) -> Unit,
    onPlayTrailerClick: (AfinityItem) -> Unit,
    onMoreInformationClick: (AfinityItem) -> Unit,
) {
    val buttonScale = heroButtonScale(HeroRichButtonSize)
    val (buttonContainer, buttonContent) = heroButtonColors()
    val textShadow = LocalHeroTextShadow.current
    val isTelevision = LocalIsTelevision.current
    val isCompactHeight = heroHeight < 380.dp

    Box(
        modifier =
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(start = 14.dp, end = CardDimensions.RowGutter),
    ) {
        val topPad =
            if (isCompactHeight) 24.dp
            else
                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                    afinityTopAppBarHeight() +
                    HeroSplitTopGap
        val bottomPad = HeroSplitOverlap + if (isCompactHeight) 8.dp else 16.dp
        val logoGap = if (isCompactHeight) 8.dp else 16.dp
        val detailsGap = if (isCompactHeight) 4.dp else 8.dp
        val buttonsGap = if (isCompactHeight) 12.dp else 24.dp
        val clampedLogoHeight = if (isCompactHeight) minOf(logoHeight, 80.dp) else logoHeight

        Column(
            modifier =
                Modifier.align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(top = topPad, bottom = bottomPad),
            verticalArrangement = Arrangement.spacedBy(buttonsGap),
        ) {
            Column(
                modifier =
                    Modifier.weight(1f, fill = false)
                        .width(screenWidthDp * HeroSplitDetailsFraction)
                        .graphicsLayer { alpha = contentAlpha() },
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(max = clampedLogoHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        currentItem.images.logo?.let { _ ->
                            AsyncImage(
                                imageUrl = heroLogoUrl(currentItem),
                                contentDescription = currentItem.name,
                                blurHash = null,
                                targetWidth = screenWidthDp * HeroLogoLandscapeWidthFraction,
                                targetHeight = clampedLogoHeight,
                                modifier =
                                    Modifier.fillMaxHeight().wrapContentWidth(Alignment.Start),
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                            )
                        }
                            ?: run {
                                Text(
                                    text = currentItem.name,
                                    style =
                                        MaterialTheme.typography.displayMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            shadow = textShadow,
                                        ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                    }
                }

                Spacer(modifier = Modifier.height(logoGap))

                HeroMetadata(currentItem)

                val genres = heroGenres(currentItem)
                if (genres.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(detailsGap))
                    Text(
                        text = genres.take(3).joinToString(", "),
                        style =
                            MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Medium,
                                shadow = textShadow,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    IconButton(
                        onClick = { onWatchNowClick(currentItem) },
                        modifier =
                            Modifier.size(HeroRichButtonSize * buttonScale)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_player_play_filled),
                            contentDescription = stringResource(R.string.hero_btn_watch_now),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(HeroButtonPlayIconSize * buttonScale),
                        )
                    }
                    IconButton(
                        onClick = { onPlayTrailerClick(currentItem) },
                        modifier =
                            Modifier.size(HeroRichButtonSize * buttonScale)
                                .background(buttonContainer.copy(alpha = 0.8f), CircleShape),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_video),
                            contentDescription = stringResource(R.string.hero_btn_play_trailer),
                            tint = buttonContent,
                            modifier = Modifier.size(HeroButtonPlayIconSize * buttonScale),
                        )
                    }
                    IconButton(
                        onClick = { onMoreInformationClick(currentItem) },
                        modifier =
                            Modifier.size(HeroRichButtonSize * buttonScale)
                                .background(buttonContainer.copy(alpha = 0.8f), CircleShape),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_info),
                            contentDescription = stringResource(R.string.hero_btn_more_info),
                            tint = buttonContent,
                            modifier = Modifier.size(HeroButtonPlayIconSize * buttonScale),
                        )
                    }
                }

                if (items.size > 1) {
                    HeroPagerIndicator(pagerState = pagerState, size = items.size)
                }
            }
        }
    }
}

@Composable
internal fun HeroMetadata(
    item: AfinityItem,
    modifier: Modifier = Modifier,
) {
    val communityRating =
        when (item) {
            is AfinityMovie -> item.communityRating
            is AfinityShow -> item.communityRating
            is AfinityEpisode -> item.communityRating
            else -> null
        }
    val ratingScale = rememberRatingMetadataScale()
    val textStyle =
        MaterialTheme.typography.bodyLarge.copy(
            fontWeight = FontWeight.Medium,
            shadow = LocalHeroTextShadow.current,
        )

    val items =
        buildList<@Composable () -> Unit> {
            if (LocalShowRatings.current) {
                communityRating?.let { rating ->
                    add {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_community_rating),
                                contentDescription = stringResource(R.string.cd_imdb),
                                tint = Color.Unspecified,
                                modifier = Modifier.size(ratingScale.rtIconSize),
                            )
                            Text(
                                text = formatOneDecimal(rating),
                                style = textStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (item is AfinityMovie) {
                    item.criticRating?.let { rtRating ->
                        add {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    painter =
                                        painterResource(
                                            id =
                                                if (rtRating > 60) R.drawable.ic_rotten_tomato_fresh
                                                else R.drawable.ic_rotten_tomato_rotten,
                                        ),
                                    contentDescription = null,
                                    tint = Color.Unspecified,
                                    modifier = Modifier.size(ratingScale.rtIconSize),
                                )
                                Text(
                                    text = "${rtRating.toInt()}%",
                                    style = textStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (item is AfinityMovie) {
                item.premiereDate?.let { date ->
                    add {
                        Text(
                            text = date.year.toString(),
                            style = textStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val officialRating =
                when (item) {
                    is AfinityMovie -> item.officialRating
                    is AfinityShow -> item.officialRating
                    else -> null
                }

            officialRating?.let { rating ->
                add {
                    Text(
                        text = rating,
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier =
                            Modifier.background(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                    RoundedCornerShape(4.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            if (item is AfinityShow) {
                item.seasonCount?.let { count ->
                    add {
                        Text(
                            text = pluralStringResource(R.plurals.hero_season_plural, count, count),
                            style = textStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

    if (items.isNotEmpty()) {
        MetadataOverflowRow(
            items = items,
            spacing = 12.dp,
            showSeparators = false,
            modifier = modifier,
        )
    }
}
