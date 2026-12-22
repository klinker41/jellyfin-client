package com.makd.afinity.ui.tv.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.makd.afinity.ui.settings.SettingsViewModel
import com.makd.afinity.ui.settings.player.PlayerOptionsScreen

@Composable
fun TvPlaybackSettingsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    PlayerOptionsScreen(
        onBackClick = onBackClick,
        modifier = modifier,
        showBackButton = showBackButton,
        viewModel = viewModel,
    )
}
