package com.makd.afinity.ui.tv.homebutton

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makd.afinity.R
import com.makd.afinity.homebutton.HomeButtonState
import com.makd.afinity.ui.components.AfinityScreen
import com.makd.afinity.ui.components.AfinityTopAppBar
import com.makd.afinity.ui.components.AfinityTopAppBarTitle
import com.makd.afinity.ui.components.SETTINGS_TEXT_START_PADDING
import com.makd.afinity.ui.components.SettingsGroup
import com.makd.afinity.ui.components.SettingsSwitchItem
import com.makd.afinity.ui.components.afinityTopAppBarHeight
import com.makd.afinity.ui.tv.audio.TvOtherAppMusicViewModel
import com.makd.afinity.ui.utils.scrollStopOnTv

internal const val LONG_SUBTITLE_LINES = 4

@Composable
fun homeButtonSummary(state: HomeButtonState): String =
    stringResource(
        when {
            state.replacement.isRealHome -> R.string.home_replace_summary_on
            state.replacement.isPrepared -> R.string.home_replace_summary_prepared
            else -> R.string.home_button_summary_off
        },
    )

@Composable
fun TvHomeButtonSettingsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    viewModel: TvHomeButtonViewModel = hiltViewModel(),
    otherMusicViewModel: TvOtherAppMusicViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val backStartsScreensaver by viewModel.backStartsScreensaver.collectAsStateWithLifecycle()
    val isOtherMusicOn by otherMusicViewModel.isOn.collectAsStateWithLifecycle()
    val isOtherMusicAllowed by otherMusicViewModel.isAllowed.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel, otherMusicViewModel) {
        viewModel.checkTvSettings()
        otherMusicViewModel.checkAccess()
        onPauseOrDispose {}
    }

    AfinityScreen(
        topBar = { backgroundOpacity ->
            AfinityTopAppBar(
                title = { AfinityTopAppBarTitle(stringResource(R.string.home_button_title)) },
                onBackClick = if (showBackButton) onBackClick else null,
                backgroundOpacity = backgroundOpacity,
            )
        },
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = afinityTopAppBarHeight() + 8.dp,
                    bottom = 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "replace") {
                TvReplaceHomeGroup(
                    replacement = state.replacement,
                    setHomeCommand = viewModel.setHomeCommand,
                    onPrepare = viewModel::prepareReplacement,
                    onEnd = viewModel::endReplacement,
                )
            }
            if (state.isHomeScreen) {
                backStartsScreensaver?.let { isOn ->
                    item(key = "screensaver") {
                        ScreensaverGroup(
                            isOn = isOn,
                            onChange = viewModel::setBackStartsScreensaver,
                        )
                    }
                }
            }
            item(key = "other_music") {
                OtherAppMusicGroup(isOn = isOtherMusicOn, onChange = otherMusicViewModel::setOn)
            }
            if (isOtherMusicOn && !isOtherMusicAllowed) {
                item(key = "other_music_allow") {
                    OtherAppMusicAllowGroup(command = otherMusicViewModel.allowCommand)
                }
            }
        }
    }
}

@Composable
internal fun CommandList(text: String, commands: List<String>) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .scrollStopOnTv()
                .padding(
                    start = SETTINGS_TEXT_START_PADDING,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        commands.forEach { command -> CommandText(command) }
    }
}

@Composable
internal fun CommandText(command: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = command,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ScreensaverGroup(isOn: Boolean, onChange: (Boolean) -> Unit) {
    SettingsGroup(title = stringResource(R.string.home_screensaver_group)) {
        SettingsSwitchItem(
            icon = painterResource(R.drawable.ic_moon),
            title = stringResource(R.string.home_screensaver_title),
            subtitle = stringResource(R.string.home_screensaver_summary),
            checked = isOn,
            onCheckedChange = onChange,
        )
    }
}
