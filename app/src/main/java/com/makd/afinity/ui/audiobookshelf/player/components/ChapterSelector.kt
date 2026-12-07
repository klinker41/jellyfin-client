package com.makd.afinity.ui.audiobookshelf.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.makd.afinity.R
import com.makd.afinity.data.models.audiobook.BookChapter
import com.makd.afinity.ui.components.AfinityModalBottomSheet
import com.makd.afinity.ui.components.formatClockSeconds
import com.makd.afinity.ui.components.formatRuntimeSeconds
import com.makd.afinity.ui.components.rememberAfinitySheetState
import com.makd.afinity.ui.theme.PauseFocusPulseWhileScrolling
import com.makd.afinity.ui.theme.focusOutline
import com.makd.afinity.ui.utils.rememberTvInitialFocusRequester

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterSelector(
    chapters: List<BookChapter>,
    currentChapterIndex: Int,
    onChapterSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberAfinitySheetState()
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex =
                if (currentChapterIndex in chapters.indices) {
                    (currentChapterIndex - 3).coerceAtLeast(0)
                } else {
                    0
                },
        )

    LaunchedEffect(currentChapterIndex) {
        if (currentChapterIndex >= 0 && currentChapterIndex < chapters.size) {
            listState.scrollToItem((currentChapterIndex - 3).coerceAtLeast(0))
        }
    }

    AfinityModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
    ) {
        val initialFocusRequester =
            rememberTvInitialFocusRequester(enabled = chapters.isNotEmpty(), key = "chapters")
        val initialFocusIndex = currentChapterIndex.takeIf { it in chapters.indices } ?: 0
        PauseFocusPulseWhileScrolling(listState)

        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Text(
                text = stringResource(R.string.abs_chapters_header),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                letterSpacing = 2.sp,
            )

            Spacer(modifier = Modifier.height(24.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
            ) {
                itemsIndexed(chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                    val isCurrent = index == currentChapterIndex
                    ChapterRow(
                        chapter = chapter,
                        index = index + 1,
                        isCurrent = isCurrent,
                        onClick = { onChapterSelected(index) },
                        modifier =
                            if (index == initialFocusIndex && initialFocusRequester != null) {
                                Modifier.focusRequester(initialFocusRequester)
                            } else {
                                Modifier
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: BookChapter,
    index: Int,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 12.dp)
                .then(modifier)
                .focusOutline(RoundedCornerShape(12.dp), focusedScale = 1.02f)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (isCurrent) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.surface,
                )
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier.size(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (isCurrent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainer,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (isCurrent) {
                Icon(
                    painterResource(id = R.drawable.ic_player_play_filled),
                    contentDescription = stringResource(R.string.cd_abs_playing),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Text(
                    text = index.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = chapter.title,
                style =
                    MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    ),
                color =
                    if (isCurrent) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "${formatClockSeconds(chapter.start)} - ${formatClockSeconds(chapter.end)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }

        Box(
            modifier =
                Modifier.clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = formatRuntimeSeconds(chapter.end - chapter.start),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
