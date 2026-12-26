package com.makd.afinity.ui.person

import android.widget.Toast
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makd.afinity.R
import com.makd.afinity.data.models.media.AfinityItem
import com.makd.afinity.ui.admin.refresh.RefreshMetadataDialog
import com.makd.afinity.ui.components.AfinityScreen
import com.makd.afinity.ui.components.AfinityScreenMode
import com.makd.afinity.ui.components.AfinityTopAppBar
import com.makd.afinity.ui.components.DetailMenuAction
import com.makd.afinity.ui.components.FullScreenError
import com.makd.afinity.ui.components.FullScreenLoading
import com.makd.afinity.ui.components.isLandscapeWindow
import com.makd.afinity.ui.components.rememberDetailTopBarBlurState
import com.makd.afinity.ui.person.components.PersonDetailContent
import com.makd.afinity.ui.utils.rememberTopBarOpacity

@Composable
fun PersonScreen(
    onItemClick: (AfinityItem) -> Unit,
    onBackClick: () -> Unit,
    onHomeClick: (() -> Unit)?,
    widthSizeClass: WindowWidthSizeClass,
    modifier: Modifier = Modifier,
    onShowSnackbar: (String) -> Unit = {},
    viewModel: PersonViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    var showRefreshDialog by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onScreenResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isLandscape = isLandscapeWindow()
    val lazyListState = rememberLazyListState()
    val topBarBlurState = rememberDetailTopBarBlurState(lazyListState, hasHeroSlot = !isLandscape)
    val topBarOpacity by rememberTopBarOpacity(lazyListState)
    val titlesFocus = remember { FocusRequester() }

    AfinityScreen(
        topBar = { backgroundOpacity ->
            AfinityTopAppBar(
                title = {},
                onBackClick = onBackClick,
                onHomeClick = onHomeClick,
                backgroundOpacity = backgroundOpacity,
            )
        },
        modifier = modifier,
        mode = AfinityScreenMode.Hero,
        topBarBlurState = topBarBlurState,
        topBarBlurContainerColor =
            if (isLandscape) Color.Black else MaterialTheme.colorScheme.background,
        scrollOpacity = { topBarOpacity },
        preferredFocus = {
            val person = uiState.person
            val hasTitles =
                uiState.movies.isNotEmpty() ||
                    uiState.shows.isNotEmpty() ||
                    uiState.books.isNotEmpty() ||
                    uiState.audiobooks.isNotEmpty() ||
                    uiState.musicVideos.isNotEmpty()
            val expectsTitles = person == null && uiState.error == null || hasTitles
            if (expectsTitles) titlesFocus else null
        },
    ) {
        val person = uiState.person ?: uiState.preview
        when {
            uiState.person == null && uiState.error != null -> {
                FullScreenError(
                    message = uiState.error,
                    actionText = stringResource(R.string.action_retry),
                    onActionClick = { viewModel.retry() },
                )
            }

            person != null -> {
                val personId = person.id.toString()
                val adminActions =
                    if (isAdmin) {
                        listOf(
                            DetailMenuAction(
                                label = stringResource(R.string.admin_action_refresh_metadata),
                                iconRes = R.drawable.ic_refresh,
                                onClick = { showRefreshDialog = true },
                            ),
                        )
                    } else emptyList()
                if (showRefreshDialog) {
                    val refreshQueuedMessage = stringResource(R.string.admin_refresh_queued)
                    val context = LocalContext.current
                    RefreshMetadataDialog(
                        itemId = personId,
                        itemName = person.name,
                        onDismiss = { showRefreshDialog = false },
                        showTrickplay = false,
                        onQueued = {
                            Toast.makeText(context, refreshQueuedMessage, Toast.LENGTH_SHORT).show()
                        },
                    )
                }
                PersonDetailContent(
                    person = person,
                    isLoaded = uiState.person != null,
                    adminActions = adminActions,
                    onShowSnackbar = onShowSnackbar,
                    movies = uiState.movies,
                    shows = uiState.shows,
                    books = uiState.books,
                    audiobooks = uiState.audiobooks,
                    musicVideos = uiState.musicVideos,
                    onItemClick = onItemClick,
                    onToggleFavorite = { viewModel.toggleFavorite() },
                    widthSizeClass = widthSizeClass,
                    lazyListState = lazyListState,
                )
            }

            else -> {
                FullScreenLoading()
            }
        }
    }
}
