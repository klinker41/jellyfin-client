package com.makd.afinity.ui.tv.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makd.afinity.R
import com.makd.afinity.navigation.LocalSettingsTwoPane
import com.makd.afinity.ui.components.SettingsDivider
import com.makd.afinity.ui.components.SettingsGroup
import com.makd.afinity.ui.components.SettingsItem
import com.makd.afinity.ui.settings.AccountItems
import com.makd.afinity.ui.settings.PlaybackItem
import com.makd.afinity.ui.settings.SettingsListLayout
import com.makd.afinity.ui.settings.SettingsPaneDestination
import com.makd.afinity.ui.settings.SettingsSectionFrame
import com.makd.afinity.ui.settings.SettingsSectionScreen
import com.makd.afinity.ui.settings.SettingsViewModel
import com.makd.afinity.ui.settings.downloads.StorageSettingsScreen
import com.makd.afinity.ui.settings.isOpenSettingsSection
import com.makd.afinity.ui.tv.homebutton.TvHomeButtonSettingsScreen
import com.makd.afinity.ui.tv.homebutton.TvHomeButtonViewModel
import com.makd.afinity.ui.tv.homebutton.homeButtonSummary

@Composable
fun TvSettingsScreen(
    openSection: SettingsPaneDestination?,
    onBackClick: () -> Unit,
    onSectionClick: (SettingsPaneDestination) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
    homeButtonViewModel: TvHomeButtonViewModel = hiltViewModel(),
) {
    val isOffline by viewModel.effectiveOfflineMode.collectAsStateWithLifecycle()
    val homeButtonState by homeButtonViewModel.state.collectAsStateWithLifecycle()

    SettingsListLayout(
        openSection = openSection,
        onBackClick = onBackClick,
        onSectionClick = onSectionClick,
        modifier = modifier,
        viewModel = viewModel,
    ) { endPadding ->
        item {
            SettingsGroup(
                title = stringResource(R.string.pref_group_general),
                endPadding = endPadding,
            ) {
                PlaybackItem(onSectionClick = onSectionClick)
                SettingsDivider()
                SettingsItem(
                    icon = painterResource(id = R.drawable.ic_database),
                    title = stringResource(R.string.tv_settings_storage_title),
                    subtitle = stringResource(R.string.tv_settings_storage_summary),
                    onClick = { onSectionClick(SettingsPaneDestination.StorageSettings) },
                    isOpen = isOpenSettingsSection(SettingsPaneDestination.StorageSettings),
                )
                SettingsDivider()
                SettingsItem(
                    icon = painterResource(id = R.drawable.ic_home),
                    title = stringResource(R.string.home_button_title),
                    subtitle = homeButtonSummary(homeButtonState),
                    onClick = { onSectionClick(SettingsPaneDestination.HomeButton) },
                    isOpen = isOpenSettingsSection(SettingsPaneDestination.HomeButton),
                )
            }
        }

        item {
            SettingsGroup(
                title = stringResource(R.string.pref_group_account),
                endPadding = endPadding,
            ) {
                AccountItems(isOffline = isOffline, onSectionClick = onSectionClick)
            }
        }
    }
}

@Composable
fun TvSettingsSectionScreen(
    section: SettingsPaneDestination,
    onBackClick: () -> Unit,
    onAddServerClick: () -> Unit,
    onEditServerClick: (String) -> Unit,
    onAddAccountClick: (serverUrl: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val showBackButton = !LocalSettingsTwoPane.current

    when (section) {
        SettingsPaneDestination.Player ->
            SettingsSectionFrame(modifier = modifier) {
                TvPlaybackSettingsScreen(
                    onBackClick = onBackClick,
                    showBackButton = showBackButton,
                )
            }
        SettingsPaneDestination.StorageSettings ->
            SettingsSectionFrame(modifier = modifier) {
                StorageSettingsScreen(
                    onBackClick = onBackClick,
                    showBackButton = showBackButton,
                )
            }
        SettingsPaneDestination.HomeButton ->
            SettingsSectionFrame(modifier = modifier) {
                TvHomeButtonSettingsScreen(
                    onBackClick = onBackClick,
                    showBackButton = showBackButton,
                )
            }
        else ->
            SettingsSectionScreen(
                section = section,
                onBackClick = onBackClick,
                onAddServerClick = onAddServerClick,
                onEditServerClick = onEditServerClick,
                onAddAccountClick = onAddAccountClick,
                modifier = modifier,
            )
    }
}
