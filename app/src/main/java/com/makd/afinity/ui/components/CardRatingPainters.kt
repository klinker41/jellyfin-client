package com.makd.afinity.ui.components

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateSemantics
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.makd.afinity.R
import com.makd.afinity.util.formatOneDecimal

private const val METADATA_SEPARATOR = "•"
private const val METADATA_ELLIPSIS = "…"
private const val CARD_TEXT_MEASURER_CACHE_SIZE = 256
private val RatingIconGap = 2.dp

@Immutable
data class CardRatingPainters(
    val imdb: Painter,
    val rtFresh: Painter,
    val rtRotten: Painter,
)

@Immutable
data class CardBadgePainters(
    val watchedCheck: Painter,
    val audiobook: Painter,
    val fourK: Painter,
    val unavailable: Painter,
)

@Suppress("ComposeCompositionLocalUsage")
val LocalCardRatingPainters = staticCompositionLocalOf<CardRatingPainters?> { null }

@Suppress("ComposeCompositionLocalUsage")
val LocalCardBadgePainters = staticCompositionLocalOf<CardBadgePainters?> { null }

@Suppress("ComposeCompositionLocalUsage")
val LocalCardTextMeasurer = staticCompositionLocalOf<TextMeasurer?> { null }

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
fun rememberCardBadgePainters(): CardBadgePainters {
    LocalCardBadgePainters.current?.let {
        return it
    }
    val watchedCheck = painterResource(id = R.drawable.ic_check)
    val audiobook = painterResource(id = R.drawable.ic_headphones)
    val fourK = painterResource(id = R.drawable.ic_4k)
    val unavailable = painterResource(id = R.drawable.ic_cloud_off)
    return remember(watchedCheck, audiobook, fourK, unavailable) {
        CardBadgePainters(
            watchedCheck = watchedCheck,
            audiobook = audiobook,
            fourK = fourK,
            unavailable = unavailable,
        )
    }
}

@Composable
fun rememberCardTextMeasurer(): TextMeasurer =
    LocalCardTextMeasurer.current ?: rememberTextMeasurer(cacheSize = CARD_TEXT_MEASURER_CACHE_SIZE)

internal data class MetadataRowPlan(
    val visibleCount: Int,
    val showEllipsis: Boolean,
    val contentWidth: Int,
)

internal fun resolveMetadataRowLayout(
    itemWidths: IntArray,
    separatorWidth: Int,
    ellipsisWidth: Int,
    spacingPx: Int,
    maxWidth: Int,
    showSeparators: Boolean,
): MetadataRowPlan =
    resolveMetadataRowLayout(
        itemWidths = itemWidths,
        separatorWidth = separatorWidth,
        ellipsisWidthProvider = { ellipsisWidth },
        spacingPx = spacingPx,
        maxWidth = maxWidth,
        showSeparators = showSeparators,
    )

internal inline fun resolveMetadataRowLayout(
    itemWidths: IntArray,
    separatorWidth: Int,
    ellipsisWidthProvider: () -> Int,
    spacingPx: Int,
    maxWidth: Int,
    showSeparators: Boolean,
): MetadataRowPlan {
    val itemCount = itemWidths.size
    if (itemCount == 0) {
        return MetadataRowPlan(visibleCount = 0, showEllipsis = false, contentWidth = 0)
    }
    val itemEnds = IntArray(itemCount)
    var runningWidth = 0
    for (index in 0 until itemCount) {
        if (index > 0) {
            runningWidth += spacingPx
            if (showSeparators) {
                runningWidth += separatorWidth + spacingPx
            }
        }
        runningWidth += itemWidths[index]
        itemEnds[index] = runningWidth
    }

    val fitsAll = itemEnds[itemCount - 1] <= maxWidth
    if (fitsAll || itemCount == 1) {
        return MetadataRowPlan(
            visibleCount = itemCount,
            showEllipsis = false,
            contentWidth = itemEnds[itemCount - 1],
        )
    }
    val ellipsisGapPlusWidth = spacingPx + ellipsisWidthProvider()
    val visibleCount =
        (itemEnds.indexOfLast { it + ellipsisGapPlusWidth <= maxWidth } + 1).coerceIn(
            1,
            itemCount - 1,
        )
    val showEllipsis = itemEnds[visibleCount - 1] + ellipsisGapPlusWidth <= maxWidth
    val contentWidth = itemEnds[visibleCount - 1] + if (showEllipsis) ellipsisGapPlusWidth else 0
    return MetadataRowPlan(
        visibleCount = visibleCount,
        showEllipsis = showEllipsis,
        contentWidth = contentWidth,
    )
}

private class MetadataSegment(
    val textLayout: TextLayoutResult,
    val painter: Painter?,
    val accessibilityLabel: String?,
    val width: Int,
    val height: Int,
)

private class MetadataRowDrawState {
    var segments: Array<MetadataSegment> = emptyArray()
    var separatorLayout: TextLayoutResult? = null
    var ellipsisLayout: TextLayoutResult? = null
    var visibleCount: Int = 0
    var showEllipsis: Boolean = false
    var showSeparators: Boolean = true
    var spacingPx: Int = 0
    var iconPx: Int = 0
    var iconGapPx: Int = 0
    var rowHeight: Int = 0
    var textColor: Color = Color.Unspecified
    var accessibilityDescription: String = ""
        private set

    var onInvalidateDraw: (() -> Unit)? = null
    var onInvalidateSemantics: (() -> Unit)? = null

    fun notifyDrawChanged() {
        onInvalidateDraw?.invoke()
    }

    fun updateAccessibilityDescription(next: String) {
        if (accessibilityDescription != next) {
            accessibilityDescription = next
            onInvalidateSemantics?.invoke()
        }
    }

    fun buildContentDescription(): String {
        if (visibleCount <= 0 || segments.isEmpty()) return ""
        val separator = if (showSeparators) " $METADATA_SEPARATOR " else " "
        val sb = StringBuilder()
        val count = minOf(visibleCount, segments.size)
        for (i in 0 until count) {
            if (i > 0) sb.append(separator)
            val seg = segments[i]
            if (seg.accessibilityLabel != null) {
                sb.append(seg.accessibilityLabel).append(' ')
            }
            sb.append(seg.textLayout.layoutInput.text.text)
        }
        if (showEllipsis) {
            sb.append(' ').append(METADATA_ELLIPSIS)
        }
        return sb.toString()
    }
}

private data class MetadataRowElement(
    val drawState: MetadataRowDrawState,
) : ModifierNodeElement<MetadataRowNode>() {
    override fun create(): MetadataRowNode = MetadataRowNode(drawState)

    override fun update(node: MetadataRowNode) {
        node.updateDrawState(drawState)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "metadataRow"
    }
}

private class MetadataRowNode(
    private var drawState: MetadataRowDrawState,
) : Modifier.Node(), DrawModifierNode, SemanticsModifierNode {
    private val invalidateDrawCallback: () -> Unit = {
        if (isAttached) {
            invalidateDraw()
        }
    }
    private val invalidateSemanticsCallback: () -> Unit = {
        if (isAttached) {
            invalidateSemantics()
        }
    }

    fun updateDrawState(next: MetadataRowDrawState) {
        if (drawState === next) return
        drawState.onInvalidateDraw = null
        drawState.onInvalidateSemantics = null
        drawState = next
        if (isAttached) {
            drawState.onInvalidateDraw = invalidateDrawCallback
            drawState.onInvalidateSemantics = invalidateSemanticsCallback
            invalidateDraw()
            invalidateSemantics()
        }
    }

    override fun onAttach() {
        drawState.onInvalidateDraw = invalidateDrawCallback
        drawState.onInvalidateSemantics = invalidateSemanticsCallback
    }

    override fun onDetach() {
        drawState.onInvalidateDraw = null
        drawState.onInvalidateSemantics = null
    }

    override fun SemanticsPropertyReceiver.applySemantics() {
        contentDescription = drawState.accessibilityDescription
    }

    override fun ContentDrawScope.draw() {
        val count = minOf(drawState.visibleCount, drawState.segments.size)
        if (count > 0) {
            val totalWidth = size.width.toInt()
            val isRtl = layoutDirection == LayoutDirection.Rtl
            val rowH = drawState.rowHeight
            val color = drawState.textColor
            val sep = drawState.separatorLayout
            val ellipsis = drawState.ellipsisLayout
            val spacingPx = drawState.spacingPx
            val iconPx = drawState.iconPx
            val iconGapPx = drawState.iconGapPx

            var x = 0
            for (index in 0 until count) {
                if (index > 0) {
                    x += spacingPx
                    if (drawState.showSeparators && sep != null) {
                        val sepX = if (isRtl) totalWidth - x - sep.size.width else x
                        drawText(
                            textLayoutResult = sep,
                            color = color,
                            topLeft =
                                Offset(
                                    sepX.toFloat(),
                                    ((rowH - sep.size.height) / 2).toFloat(),
                                ),
                        )
                        x += sep.size.width + spacingPx
                    }
                }

                val seg = drawState.segments[index]
                val segLeft = if (isRtl) totalWidth - x - seg.width else x
                val painter = seg.painter
                if (painter != null) {
                    val iconLeft =
                        if (isRtl) segLeft + seg.textLayout.size.width + iconGapPx else segLeft
                    val textLeft = if (isRtl) segLeft else segLeft + iconPx + iconGapPx
                    translate(
                        left = iconLeft.toFloat(),
                        top = ((rowH - iconPx) / 2).toFloat(),
                    ) {
                        with(painter) {
                            draw(Size(iconPx.toFloat(), iconPx.toFloat()))
                        }
                    }
                    drawText(
                        textLayoutResult = seg.textLayout,
                        color = color,
                        topLeft =
                            Offset(
                                textLeft.toFloat(),
                                ((rowH - seg.textLayout.size.height) / 2).toFloat(),
                            ),
                    )
                } else {
                    drawText(
                        textLayoutResult = seg.textLayout,
                        color = color,
                        topLeft =
                            Offset(
                                segLeft.toFloat(),
                                ((rowH - seg.textLayout.size.height) / 2).toFloat(),
                            ),
                    )
                }
                x += seg.width
            }

            if (drawState.showEllipsis && ellipsis != null) {
                val ellipsisLeft =
                    if (isRtl) totalWidth - (x + spacingPx) - ellipsis.size.width else x + spacingPx
                drawText(
                    textLayoutResult = ellipsis,
                    color = color,
                    topLeft =
                        Offset(
                            ellipsisLeft.toFloat(),
                            ((rowH - ellipsis.size.height) / 2).toFloat(),
                        ),
                )
            }
        }
        drawContent()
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
    val textMeasurer = rememberCardTextMeasurer()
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
    val imdbDesc = if (communityRating != null) stringResource(R.string.cd_imdb) else null
    val rtDesc = if (criticRating != null) stringResource(rtContentDescriptionRes) else null
    val yearText = year?.toString()
    val imdbText = communityRating?.let(::formatOneDecimal)
    val rtText = criticRating?.let { "${it.toInt()}%" }
    val drawState = remember { MetadataRowDrawState() }

    Layout(
        content = {},
        modifier = modifier.then(MetadataRowElement(drawState)),
    ) { _, constraints ->
        val spacingPx = spacing.roundToPx()
        val iconPx = ratingScale.rtIconSize.roundToPx()
        val iconGapPx = RatingIconGap.roundToPx()
        val density = this
        val layoutDir = layoutDirection

        fun measureText(text: String, style: TextStyle): TextLayoutResult =
            textMeasurer.measure(
                text = text,
                style = style,
                maxLines = 1,
                softWrap = false,
                layoutDirection = layoutDir,
                density = density,
            )

        val segments = ArrayList<MetadataSegment>(itemCount)
        if (yearText != null) {
            val layout = measureText(yearText, scaledTextStyle)
            segments.add(
                MetadataSegment(
                    textLayout = layout,
                    painter = null,
                    accessibilityLabel = null,
                    width = layout.size.width,
                    height = layout.size.height,
                ),
            )
        }
        if (imdbText != null) {
            val layout = measureText(imdbText, scaledTextStyle)
            segments.add(
                MetadataSegment(
                    textLayout = layout,
                    painter = painters.imdb,
                    accessibilityLabel = imdbDesc,
                    width = iconPx + iconGapPx + layout.size.width,
                    height = maxOf(iconPx, layout.size.height),
                ),
            )
        }
        if (rtText != null) {
            val layout = measureText(rtText, scaledTextStyle)
            val rtPainter = if (criticRating > 60f) painters.rtFresh else painters.rtRotten
            segments.add(
                MetadataSegment(
                    textLayout = layout,
                    painter = rtPainter,
                    accessibilityLabel = rtDesc,
                    width = iconPx + iconGapPx + layout.size.width,
                    height = maxOf(iconPx, layout.size.height),
                ),
            )
        }

        val sepLayout =
            if (showSeparators && segments.size > 1) measureText(METADATA_SEPARATOR, bodySmall)
            else null
        val sepWidth = sepLayout?.size?.width ?: 0
        val itemWidths = IntArray(segments.size) { segments[it].width }
        val maxWidth = constraints.maxWidth
        var ellipsisLayout: TextLayoutResult? = null
        val plan =
            resolveMetadataRowLayout(
                itemWidths = itemWidths,
                separatorWidth = sepWidth,
                ellipsisWidthProvider = {
                    measureText(METADATA_ELLIPSIS, bodySmall)
                        .also { ellipsisLayout = it }
                        .size
                        .width
                },
                spacingPx = spacingPx,
                maxWidth = maxWidth,
                showSeparators = showSeparators,
            )

        var contentHeight = if (plan.showEllipsis) ellipsisLayout?.size?.height ?: 0 else 0
        for (index in 0 until plan.visibleCount) {
            contentHeight = maxOf(contentHeight, segments[index].height)
        }
        if (showSeparators && plan.visibleCount > 1 && sepLayout != null) {
            contentHeight = maxOf(contentHeight, sepLayout.size.height)
        }

        val width = plan.contentWidth.coerceIn(constraints.minWidth, maxWidth)
        val height = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)

        drawState.segments = segments.toTypedArray()
        drawState.separatorLayout = sepLayout
        drawState.ellipsisLayout = ellipsisLayout
        drawState.visibleCount = plan.visibleCount
        drawState.showEllipsis = plan.showEllipsis
        drawState.showSeparators = showSeparators
        drawState.spacingPx = spacingPx
        drawState.iconPx = iconPx
        drawState.iconGapPx = iconGapPx
        drawState.rowHeight = height
        drawState.textColor = textColor
        drawState.notifyDrawChanged()
        drawState.updateAccessibilityDescription(drawState.buildContentDescription())

        layout(width, height) {}
    }
}
