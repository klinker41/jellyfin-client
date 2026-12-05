package com.makd.afinity.ui.music.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makd.afinity.R
import com.makd.afinity.ui.components.DetailMenuAction

@Composable
fun musicAdminMenuActions(
    isAdmin: Boolean,
    canDelete: Boolean,
    @StringRes deleteLabel: Int?,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
): List<DetailMenuAction> {
    if (!isAdmin) return emptyList()
    return buildList {
        add(
            DetailMenuAction(
                label = stringResource(R.string.admin_action_refresh_metadata),
                iconRes = R.drawable.ic_refresh,
                onClick = onRefresh,
                dividerBefore = true,
            ),
        )
        if (canDelete && deleteLabel != null) {
            add(
                DetailMenuAction(
                    label = stringResource(deleteLabel),
                    iconRes = R.drawable.ic_delete,
                    onClick = onDelete,
                    destructive = true,
                ),
            )
        }
    }
}

@Composable
fun rememberTrackAdminActions(
    adminViewModel: MusicAdminViewModel,
    onRequest: (MusicAdminRequest) -> Unit,
): TrackAdminActions? {
    val isAdmin by adminViewModel.isAdmin.collectAsStateWithLifecycle()
    val deletableIds by adminViewModel.deletableIds.collectAsStateWithLifecycle()
    val currentOnRequest by rememberUpdatedState(onRequest)
    return remember(isAdmin, deletableIds, adminViewModel) {
        if (!isAdmin) {
            null
        } else {
            TrackAdminActions(
                deletableIds = deletableIds,
                onMenuOpened = { track -> adminViewModel.checkCanDelete(track.id) },
                onRefresh = { track ->
                    currentOnRequest(MusicAdminRequest.Refresh(track.id, track.name, false))
                },
                onDelete = { track ->
                    currentOnRequest(
                        MusicAdminRequest.Delete(track.id, track.name, MusicDeleteKind.TRACK),
                    )
                },
            )
        }
    }
}
