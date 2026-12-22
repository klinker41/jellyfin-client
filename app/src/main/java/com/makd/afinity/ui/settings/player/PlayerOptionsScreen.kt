package com.makd.afinity.ui.settings.player

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.makd.afinity.R
import com.makd.afinity.data.models.player.MusicQuality
import com.makd.afinity.data.models.player.SurroundPassthrough
import com.makd.afinity.data.models.player.VideoQuality
import com.makd.afinity.navigation.LocalPlayerOffset
import com.makd.afinity.ui.components.AfinityBackButton
import com.makd.afinity.ui.components.AfinityDialogTitle
import com.makd.afinity.ui.components.AfinityScreen
import com.makd.afinity.ui.components.AfinityTopAppBarTitle
import com.makd.afinity.ui.components.AfinityTopBar
import com.makd.afinity.ui.components.EndAlignedDropdownMenu
import com.makd.afinity.ui.components.LocalPaneSubPageHost
import com.makd.afinity.ui.components.PaneSubPage
import com.makd.afinity.ui.components.SETTINGS_TEXT_START_PADDING
import com.makd.afinity.ui.components.SettingsDivider
import com.makd.afinity.ui.components.SettingsGroup
import com.makd.afinity.ui.components.SettingsItem
import com.makd.afinity.ui.components.SettingsSwitchItem
import com.makd.afinity.ui.components.afinityDialogProperties
import com.makd.afinity.ui.player.components.musicQualityLabel
import com.makd.afinity.ui.player.components.settingsQualityLabel
import com.makd.afinity.ui.settings.SettingsViewModel
import com.makd.afinity.ui.utils.LocalIsTelevision
import kotlin.coroutines.cancellation.CancellationException
import org.jellyfin.sdk.model.api.SubtitlePlaybackMode

private const val SECTION_FADE_MILLIS = 700

internal enum class PlaybackSection {
    VideoQuality,
    MusicQuality,
    Tracks,
    Chromecast,
    Advanced,
}

@Composable
private fun playbackSectionTitle(section: PlaybackSection?): String =
    when (section) {
        null -> stringResource(R.string.player_options_title)
        PlaybackSection.VideoQuality -> stringResource(R.string.playback_section_video_quality)
        PlaybackSection.MusicQuality -> stringResource(R.string.playback_section_music_quality)
        PlaybackSection.Tracks -> stringResource(R.string.playback_section_tracks)
        PlaybackSection.Chromecast -> stringResource(R.string.pref_group_chromecast)
        PlaybackSection.Advanced -> stringResource(R.string.playback_section_advanced)
    }

@Composable
fun PlayerOptionsScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var openSection by rememberSaveable { mutableStateOf<PlaybackSection?>(null) }
    val sectionTransitionState = remember { SeekableTransitionState(openSection) }
    val sectionTransition = rememberTransition(sectionTransitionState, label = "PlaybackSection")

    LaunchedEffect(openSection) { sectionTransitionState.animateTo(openSection) }

    PredictiveBackHandler(enabled = openSection != null) { events ->
        try {
            events.collect { event ->
                sectionTransitionState.seekTo(event.progress, targetState = null)
            }
            openSection = null
        } catch (_: CancellationException) {
            sectionTransitionState.animateTo(openSection)
        }
    }

    val playerOffset = LocalPlayerOffset.current

    var confirmClearPlayHistory by remember { mutableStateOf(false) }
    if (confirmClearPlayHistory) {
        ClearPlayHistoryDialog(
            onConfirm = {
                confirmClearPlayHistory = false
                viewModel.clearPlayHistory()
            },
            onDismiss = { confirmClearPlayHistory = false },
        )
    }
    AfinityScreen(
        topBar = { backgroundOpacity ->
            AfinityTopBar(
                title = { AfinityTopAppBarTitle(playbackSectionTitle(openSection)) },
                navigationIcon = {
                    if (showBackButton || openSection != null) {
                        AfinityBackButton(
                            onClick = {
                                if (openSection != null) openSection = null else onBackClick()
                            },
                        )
                    }
                },
                backgroundOpacity = backgroundOpacity,
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val customPadding =
            PaddingValues(
                top = innerPadding.calculateTopPadding(),
                start = innerPadding.calculateStartPadding(layoutDirection),
                end = innerPadding.calculateEndPadding(layoutDirection),
                bottom = max(innerPadding.calculateBottomPadding(), playerOffset),
            )
        sectionTransition.AnimatedContent(
            transitionSpec = {
                fadeIn(animationSpec = tween(SECTION_FADE_MILLIS)) togetherWith
                    fadeOut(animationSpec = tween(SECTION_FADE_MILLIS))
            },
        ) { section ->
            val isTelevision = LocalIsTelevision.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        top = customPadding.calculateTopPadding() + 16.dp,
                        start = customPadding.calculateStartPadding(layoutDirection),
                        end = customPadding.calculateEndPadding(layoutDirection),
                        bottom = customPadding.calculateBottomPadding() + 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                if (section == null)
                    item {
                        SettingsGroup {
                            SettingsItem(
                                icon = painterResource(id = R.drawable.ic_video_settings),
                                title = stringResource(R.string.playback_section_video_quality),
                                subtitle =
                                    stringResource(R.string.playback_section_video_quality_summary),
                                onClick = { openSection = PlaybackSection.VideoQuality },
                            )
                            SettingsDivider()
                            SettingsItem(
                                icon = painterResource(id = R.drawable.ic_audio),
                                title = stringResource(R.string.playback_section_music_quality),
                                subtitle =
                                    stringResource(R.string.playback_section_music_quality_summary),
                                onClick = { openSection = PlaybackSection.MusicQuality },
                            )
                            SettingsDivider()
                            SettingsItem(
                                icon = painterResource(id = R.drawable.ic_subtitles),
                                title = stringResource(R.string.playback_section_tracks),
                                subtitle = stringResource(R.string.playback_section_tracks_summary),
                                onClick = { openSection = PlaybackSection.Tracks },
                            )
                            SettingsDivider()
                            SettingsItem(
                                icon = painterResource(id = R.drawable.ic_cast),
                                title = stringResource(R.string.pref_group_chromecast),
                                subtitle = stringResource(R.string.playback_section_cast_summary),
                                onClick = { openSection = PlaybackSection.Chromecast },
                            )
                            SettingsDivider()
                            SettingsItem(
                                icon = painterResource(id = R.drawable.ic_cpu),
                                title = stringResource(R.string.playback_section_advanced),
                                subtitle =
                                    stringResource(R.string.playback_section_advanced_summary),
                                onClick = { openSection = PlaybackSection.Advanced },
                            )
                        }
                    }

                if (section == null)
                    item {
                        SettingsGroup(title = stringResource(R.string.pref_group_play_history)) {
                            SettingsSwitchItem(
                                icon = painterResource(id = R.drawable.ic_tabler_history),
                                title = stringResource(R.string.pref_remember_plays_title),
                                subtitle = stringResource(R.string.pref_remember_plays_summary),
                                checked = uiState.rememberPlayHistory,
                                onCheckedChange = viewModel::setRememberPlayHistory,
                            )
                            SettingsDivider()
                            SettingsSwitchItem(
                                icon = painterResource(id = R.drawable.ic_refresh),
                                title = stringResource(R.string.pref_sync_plays_title),
                                subtitle = stringResource(R.string.pref_sync_plays_summary),
                                checked = uiState.syncPlayHistory,
                                enabled = uiState.rememberPlayHistory,
                                onCheckedChange = viewModel::setSyncPlayHistory,
                            )
                            SettingsDivider()
                            SettingsItem(
                                icon = painterResource(id = R.drawable.ic_delete),
                                iconTint = MaterialTheme.colorScheme.error,
                                title = stringResource(R.string.pref_clear_play_history_title),
                                subtitle = stringResource(R.string.pref_clear_play_history_summary),
                                onClick = { confirmClearPlayHistory = true },
                            )
                        }
                    }

                if (section == PlaybackSection.Advanced) {
                    item {
                        SettingsGroup(title = stringResource(R.string.pref_group_engine)) {
                            BufferSizeSelectorItem(
                                selectedSizeMb = uiState.bufferSizeMb,
                                onSizeSelected = viewModel::setBufferSizeMb,
                            )
                        }
                    }
                    if (isTelevision) {
                        item {
                            SettingsGroup(
                                title = stringResource(R.string.tv_settings_group_audio),
                            ) {
                                SubtitleDropdownItem(
                                    title =
                                        stringResource(R.string.pref_surround_passthrough_title),
                                    selectedOption = uiState.surroundPassthrough,
                                    options = SurroundPassthrough.entries.toList(),
                                    onValueChange = viewModel::setSurroundPassthrough,
                                    labelProvider = { stringResource(it.labelRes) },
                                    icon = painterResource(id = R.drawable.ic_speaker),
                                    hint = stringResource(R.string.pref_surround_passthrough_hint),
                                )
                            }
                        }
                    }
                }

                if (section == PlaybackSection.Tracks)
                    item {
                        SettingsGroup(title = stringResource(R.string.pref_group_language)) {
                            LanguageSelectorItem(
                                title =
                                    stringResource(R.string.pref_preferred_audio_language_title),
                                subtitle =
                                    stringResource(R.string.pref_preferred_audio_language_summary),
                                selectedCode = uiState.preferredAudioLanguage,
                                onLanguageSelected = viewModel::setPreferredAudioLanguage,
                                icon = painterResource(id = R.drawable.ic_language),
                            )

                            SettingsDivider()

                            LanguageSelectorItem(
                                title =
                                    stringResource(R.string.pref_preferred_subtitle_language_title),
                                subtitle =
                                    stringResource(
                                        R.string.pref_preferred_subtitle_language_summary,
                                    ),
                                selectedCode = uiState.preferredSubtitleLanguage,
                                onLanguageSelected = viewModel::setPreferredSubtitleLanguage,
                                icon = painterResource(id = R.drawable.ic_subtitles),
                            )

                            SettingsDivider()

                            SubtitleModeSelectorItem(
                                icon = painterResource(id = R.drawable.ic_subtitles_settings),
                                title = stringResource(R.string.pref_subtitle_mode_title),
                                selectedMode = uiState.subtitleModeOverride,
                                onModeSelected = viewModel::setSubtitleModeOverride,
                            )

                            SettingsDivider()

                            SettingsSwitchItem(
                                icon = painterResource(id = R.drawable.ic_subtitles),
                                title = stringResource(R.string.pref_prefer_sdh_title),
                                subtitle =
                                    if (uiState.sdhPreferenceApplies) {
                                        stringResource(R.string.pref_prefer_sdh_summary)
                                    } else {
                                        stringResource(R.string.pref_prefer_sdh_unavailable)
                                    },
                                checked = uiState.preferSdhSubtitles,
                                onCheckedChange = viewModel::togglePreferSdhSubtitles,
                                enabled = uiState.sdhPreferenceApplies,
                            )
                        }
                    }

                if (section == PlaybackSection.VideoQuality)
                    item {
                        SettingsGroup(
                            title = stringResource(R.string.pref_group_streaming_quality),
                        ) {
                            val qualityOptions = VideoQuality.settingsLadder()
                            val transcodingAllowed = !uiState.neverTranscode

                            VideoQualitySelectorItem(
                                icon = painterResource(id = R.drawable.ic_wifi),
                                title = stringResource(R.string.pref_quality_wifi_title),
                                selectedBitrate = uiState.videoQualityWifi,
                                options = qualityOptions,
                                enabled = transcodingAllowed,
                                onQualitySelected = viewModel::setVideoQualityWifi,
                                hint =
                                    if (transcodingAllowed) null
                                    else stringResource(R.string.pref_requires_transcoding),
                            )

                            SettingsDivider()

                            VideoQualitySelectorItem(
                                icon = painterResource(id = R.drawable.ic_cellular_data),
                                title = stringResource(R.string.pref_quality_cellular_title),
                                selectedBitrate = uiState.videoQualityCellular,
                                options = qualityOptions,
                                enabled = transcodingAllowed,
                                onQualitySelected = viewModel::setVideoQualityCellular,
                                hint =
                                    if (transcodingAllowed) null
                                    else stringResource(R.string.pref_requires_transcoding),
                            )

                            SettingsDivider()

                            val channelOptions =
                                listOf(
                                    8 to stringResource(R.string.pref_transcode_channels_8),
                                    6 to stringResource(R.string.pref_transcode_channels_6),
                                    2 to stringResource(R.string.pref_transcode_channels_2),
                                )

                            SubtitleDropdownItem(
                                title = stringResource(R.string.pref_transcode_channels_title),
                                selectedOption = uiState.transcodeMaxAudioChannels,
                                options = channelOptions.map { it.first },
                                onValueChange = viewModel::setTranscodeMaxAudioChannels,
                                labelProvider = { channels ->
                                    channelOptions.find { it.first == channels }?.second.orEmpty()
                                },
                                icon = painterResource(id = R.drawable.ic_speaker),
                                enabled = transcodingAllowed,
                                hint =
                                    if (transcodingAllowed) null
                                    else stringResource(R.string.pref_requires_transcoding),
                            )

                            SettingsDivider()

                            SettingsSwitchItem(
                                icon = painterResource(id = R.drawable.ic_hdr),
                                title = stringResource(R.string.pref_hdr_passthrough_title),
                                subtitle =
                                    stringResource(R.string.pref_hdr_passthrough_description),
                                checked = uiState.allowHdrPassthrough,
                                onCheckedChange = { viewModel.setAllowHdrPassthrough(it) },
                            )

                            SettingsDivider()

                            SettingsSwitchItem(
                                icon = painterResource(id = R.drawable.ic_video_off),
                                title = stringResource(R.string.pref_never_transcode_title),
                                subtitle =
                                    stringResource(R.string.pref_never_transcode_description),
                                checked = uiState.neverTranscode,
                                onCheckedChange = { viewModel.setNeverTranscode(it) },
                            )
                        }
                    }

                if (section == PlaybackSection.MusicQuality)
                    item {
                        SettingsGroup(
                            title = stringResource(R.string.pref_group_streaming_quality),
                        ) {
                            val musicOptions = MusicQuality.options()
                            val musicLabels = musicOptions.associate {
                                it.maxBitrate to musicQualityLabel(it)
                            }

                            SubtitleDropdownItem(
                                title = stringResource(R.string.pref_music_quality_wifi_title),
                                selectedOption = uiState.musicQualityWifi,
                                options = musicOptions.map { it.maxBitrate },
                                onValueChange = viewModel::setMusicQualityWifi,
                                labelProvider = { bitrate -> musicLabels[bitrate].orEmpty() },
                                icon = painterResource(id = R.drawable.ic_wifi),
                                enabled = !uiState.musicNeverTranscode,
                                hint =
                                    if (uiState.musicNeverTranscode)
                                        stringResource(R.string.pref_requires_transcoding)
                                    else null,
                            )

                            SettingsDivider()

                            SubtitleDropdownItem(
                                title = stringResource(R.string.pref_music_quality_cellular_title),
                                selectedOption = uiState.musicQualityCellular,
                                options = musicOptions.map { it.maxBitrate },
                                onValueChange = viewModel::setMusicQualityCellular,
                                labelProvider = { bitrate -> musicLabels[bitrate].orEmpty() },
                                icon = painterResource(id = R.drawable.ic_cellular_data),
                                enabled = !uiState.musicNeverTranscode,
                                hint =
                                    if (uiState.musicNeverTranscode)
                                        stringResource(R.string.pref_requires_transcoding)
                                    else null,
                            )

                            SettingsDivider()

                            SettingsSwitchItem(
                                icon = painterResource(id = R.drawable.ic_file_music),
                                title = stringResource(R.string.pref_never_transcode_title),
                                subtitle =
                                    stringResource(R.string.pref_never_transcode_description),
                                checked = uiState.musicNeverTranscode,
                                onCheckedChange = { viewModel.setMusicNeverTranscode(it) },
                            )
                        }
                    }

                if (section == PlaybackSection.Chromecast)
                    item {
                        SettingsGroup(title = stringResource(R.string.pref_group_chromecast)) {
                            SettingsSwitchItem(
                                icon = painterResource(id = R.drawable.ic_cast),
                                title = stringResource(R.string.pref_cast_hevc_title),
                                subtitle = stringResource(R.string.pref_cast_hevc_description),
                                checked = uiState.castHevcEnabled,
                                onCheckedChange = { viewModel.setCastHevcEnabled(it) },
                            )

                            SettingsDivider()

                            val bitrateOptions =
                                listOf(
                                    0 to stringResource(R.string.pref_cast_max_bitrate_auto),
                                    16_000_000 to stringResource(R.string.unit_mbps_fmt, 16),
                                    8_000_000 to stringResource(R.string.unit_mbps_fmt, 8),
                                    4_000_000 to stringResource(R.string.unit_mbps_fmt, 4),
                                    2_000_000 to stringResource(R.string.unit_mbps_fmt, 2),
                                    1_000_000 to stringResource(R.string.unit_mbps_fmt, 1),
                                )

                            SubtitleDropdownItem(
                                title = stringResource(R.string.pref_cast_max_bitrate_title),
                                selectedOption = uiState.castMaxBitrate,
                                options = bitrateOptions.map { it.first },
                                onValueChange = viewModel::setCastMaxBitrate,
                                labelProvider = { bitrate ->
                                    bitrateOptions.find { it.first == bitrate }?.second
                                        ?: stringResource(R.string.unit_mbps_fmt, 16)
                                },
                                icon = painterResource(id = R.drawable.ic_broadcast),
                            )
                        }
                    }
            }
        }
    }
}

@Composable
internal fun ClearPlayHistoryDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        properties = afinityDialogProperties(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(id = R.drawable.ic_delete),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = {
            Text(
                stringResource(R.string.dialog_clear_play_history_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Text(
                stringResource(R.string.dialog_clear_play_history_message),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
            ) {
                Text(stringResource(R.string.action_clear))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
internal fun SubtitleModeSelectorItem(
    icon: Painter,
    title: String,
    selectedMode: String,
    onModeSelected: (String) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }

    SettingsItem(
        icon = icon,
        title = title,
        subtitle = getSubtitleModeDisplayName(selectedMode),
        onClick = { showDialog = true },
        trailing = {
            Icon(
                painter = painterResource(id = R.drawable.ic_keyboard_arrow_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        },
    )

    if (showDialog) {
        SubtitleModePickerDialog(
            selectedMode = selectedMode,
            onSelect = { mode ->
                onModeSelected(mode)
                showDialog = false
            },
            onDismiss = { showDialog = false },
        )
    }
}

@Composable
private fun SubtitleModePickerDialog(
    selectedMode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf("") + SubtitlePlaybackMode.entries.map { it.serialName }

    AlertDialog(
        properties = afinityDialogProperties(),
        onDismissRequest = onDismiss,
        title = { AfinityDialogTitle(text = stringResource(R.string.pref_subtitle_mode_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { mode ->
                    val isSelected = mode == selectedMode

                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (isSelected)
                                        Modifier.background(
                                            MaterialTheme.colorScheme.primaryContainer.copy(
                                                alpha = 0.3f,
                                            ),
                                        )
                                    else Modifier,
                                )
                                .clickable { onSelect(mode) }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (isSelected) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Spacer(modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = getSubtitleModeDisplayName(mode),
                                style = MaterialTheme.typography.bodyLarge,
                                color =
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = getSubtitleModeDescription(mode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun getSubtitleModeDisplayName(mode: String): String =
    when (SubtitlePlaybackMode.fromNameOrNull(mode)) {
        SubtitlePlaybackMode.DEFAULT -> stringResource(R.string.subtitle_mode_default)
        SubtitlePlaybackMode.ALWAYS -> stringResource(R.string.subtitle_mode_always)
        SubtitlePlaybackMode.SMART -> stringResource(R.string.subtitle_mode_smart)
        SubtitlePlaybackMode.ONLY_FORCED -> stringResource(R.string.subtitle_mode_only_forced)
        SubtitlePlaybackMode.NONE -> stringResource(R.string.subtitle_mode_none)
        null -> stringResource(R.string.subtitle_mode_follow_server)
    }

@Composable
private fun getSubtitleModeDescription(mode: String): String =
    when (SubtitlePlaybackMode.fromNameOrNull(mode)) {
        SubtitlePlaybackMode.DEFAULT -> stringResource(R.string.subtitle_mode_default_hint)
        SubtitlePlaybackMode.ALWAYS -> stringResource(R.string.subtitle_mode_always_hint)
        SubtitlePlaybackMode.SMART -> stringResource(R.string.subtitle_mode_smart_hint)
        SubtitlePlaybackMode.ONLY_FORCED -> stringResource(R.string.subtitle_mode_only_forced_hint)
        SubtitlePlaybackMode.NONE -> stringResource(R.string.subtitle_mode_none_hint)
        null -> stringResource(R.string.subtitle_mode_follow_server_hint)
    }

@Composable
internal fun BufferSizeSelectorItem(selectedSizeMb: Int, onSizeSelected: (Int) -> Unit) {
    val options =
        listOf(
            Triple(
                32,
                stringResource(R.string.unit_megabytes_fmt, 32),
                stringResource(R.string.buffer_desc_minimal),
            ),
            Triple(
                64,
                stringResource(R.string.unit_megabytes_fmt, 64),
                stringResource(R.string.buffer_desc_default),
            ),
            Triple(
                128,
                stringResource(R.string.unit_megabytes_fmt, 128),
                stringResource(R.string.buffer_desc_slow_networks),
            ),
            Triple(
                256,
                stringResource(R.string.unit_megabytes_fmt, 256),
                stringResource(R.string.buffer_desc_high),
            ),
            Triple(
                512,
                stringResource(R.string.unit_megabytes_fmt, 512),
                stringResource(R.string.buffer_desc_extreme),
            ),
        )

    val selectedIndex = options.indexOfFirst { it.first == selectedSizeMb }.coerceAtLeast(0)
    val selectedOption = options[selectedIndex]
    var expanded by remember { mutableStateOf(false) }

    Box {
        SettingsItem(
            icon = painterResource(id = R.drawable.ic_speed),
            title = stringResource(R.string.pref_buffer_size_title),
            subtitle =
                stringResource(
                    R.string.pref_buffer_size_value_fmt,
                    selectedOption.second,
                    selectedOption.third,
                ),
            subtitleColor =
                if (selectedIndex >= 3) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = { expanded = true },
            trailing = {
                Icon(
                    painter = painterResource(id = R.drawable.ic_keyboard_arrow_down),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            },
        )

        EndAlignedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = option.second,
                                style = MaterialTheme.typography.bodyLarge,
                                color =
                                    if (index == selectedIndex) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = option.third,
                                style = MaterialTheme.typography.bodySmall,
                                color =
                                    if (index >= 3) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        onSizeSelected(option.first)
                        expanded = false
                    },
                    leadingIcon =
                        if (index == selectedIndex) {
                            {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else null,
                )
            }
        }
    }
}

@Composable
internal fun VideoQualitySelectorItem(
    icon: Painter,
    title: String,
    selectedBitrate: Int,
    options: List<VideoQuality>,
    enabled: Boolean,
    onQualitySelected: (Int) -> Unit,
    hint: String? = null,
) {
    var showDialog by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.maxBitrate == selectedBitrate } ?: options.first()

    Column {
        SettingsItem(
            icon = icon,
            title = title,
            subtitle = settingsQualityLabel(selected),
            onClick = { showDialog = true },
            enabled = enabled,
            trailing = {
                Icon(
                    painter = painterResource(id = R.drawable.ic_keyboard_arrow_down),
                    contentDescription = null,
                    tint =
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (enabled) 1f else 0.38f,
                        ),
                    modifier = Modifier.size(24.dp),
                )
            },
        )
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier =
                    Modifier.padding(
                        start = SETTINGS_TEXT_START_PADDING,
                        end = 16.dp,
                        bottom = 12.dp,
                    ),
            )
        }
    }

    if (showDialog) {
        VideoQualityPickerDialog(
            title = title,
            selectedBitrate = selectedBitrate,
            options = options,
            onSelect = { bitrate ->
                onQualitySelected(bitrate)
                showDialog = false
            },
            onDismiss = { showDialog = false },
        )
    }
}

@Composable
private fun VideoQualityPickerDialog(
    title: String,
    selectedBitrate: Int,
    options: List<VideoQuality>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    if (LocalPaneSubPageHost.current != null) {
        PaneSubPage(title = title, onDismiss = onDismiss) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                VideoQualityOptions(
                    selectedBitrate = selectedBitrate,
                    options = options,
                    onSelect = onSelect,
                )
            }
        }
        return
    }

    AlertDialog(
        properties = afinityDialogProperties(),
        onDismissRequest = onDismiss,
        title = { AfinityDialogTitle(text = title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                VideoQualityOptions(
                    selectedBitrate = selectedBitrate,
                    options = options,
                    onSelect = onSelect,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun VideoQualityOptions(
    selectedBitrate: Int,
    options: List<VideoQuality>,
    onSelect: (Int) -> Unit,
) {
    options.forEach { quality ->
        val isSelected = quality.maxBitrate == selectedBitrate

        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (isSelected)
                            Modifier.background(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            )
                        else Modifier,
                    )
                    .clickable { onSelect(quality.maxBitrate) }
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSelected) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Spacer(modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = settingsQualityLabel(quality),
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
internal fun <T> SubtitleDropdownItem(
    title: String,
    selectedOption: T,
    options: List<T>,
    onValueChange: (T) -> Unit,
    labelProvider: @Composable (T) -> String,
    icon: Painter,
    hint: String? = null,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Column {
            SettingsItem(
                icon = icon,
                title = title,
                subtitle = labelProvider(selectedOption),
                onClick = { expanded = true },
                enabled = enabled,
                trailing = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_keyboard_arrow_down),
                        contentDescription = null,
                        tint =
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (enabled) 1f else 0.38f,
                            ),
                    )
                },
            )
            if (hint != null) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (enabled) 0.7f else 0.38f,
                        ),
                    modifier =
                        Modifier.padding(
                            start = SETTINGS_TEXT_START_PADDING,
                            end = 16.dp,
                            bottom = 12.dp,
                        ),
                )
            }
        }

        EndAlignedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(labelProvider(option)) },
                    onClick = {
                        onValueChange(option)
                        expanded = false
                    },
                    leadingIcon =
                        if (selectedOption == option) {
                            {
                                Icon(
                                    painterResource(id = R.drawable.ic_check),
                                    null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else null,
                )
            }
        }
    }
}

@Composable
internal fun LanguageSelectorItem(
    title: String,
    subtitle: String,
    selectedCode: String,
    onLanguageSelected: (String) -> Unit,
    icon: Painter,
) {
    val languages = stringArrayResource(id = R.array.languages)
    val languageCodes = stringArrayResource(id = R.array.language_values)

    val selectedIndex = languageCodes.indexOf(selectedCode).coerceAtLeast(0)
    val displayName = languages.getOrElse(selectedIndex) { languages[0] }

    var showDialog by remember { mutableStateOf(false) }

    SettingsItem(
        icon = icon,
        title = title,
        subtitle = displayName,
        onClick = { showDialog = true },
        trailing = {
            Icon(
                painter = painterResource(id = R.drawable.ic_keyboard_arrow_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )

    if (showDialog) {
        LanguagePickerDialog(
            languages = languages,
            languageCodes = languageCodes,
            selectedCode = selectedCode,
            onSelect = { code ->
                onLanguageSelected(code)
                showDialog = false
            },
            onDismiss = { showDialog = false },
        )
    }
}

@Composable
private fun LanguagePickerDialog(
    languages: Array<String>,
    languageCodes: Array<String>,
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (LocalPaneSubPageHost.current != null) {
        PaneSubPage(title = stringResource(R.string.pref_group_language), onDismiss = onDismiss) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                LanguagePickerBody(
                    languages = languages,
                    languageCodes = languageCodes,
                    selectedCode = selectedCode,
                    onSelect = onSelect,
                    fillHeight = true,
                )
            }
        }
        return
    }

    AlertDialog(
        properties = afinityDialogProperties(),
        onDismissRequest = onDismiss,
        title = { AfinityDialogTitle(text = stringResource(R.string.pref_group_language)) },
        text = {
            Column {
                LanguagePickerBody(
                    languages = languages,
                    languageCodes = languageCodes,
                    selectedCode = selectedCode,
                    onSelect = onSelect,
                    fillHeight = false,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ColumnScope.LanguagePickerBody(
    languages: Array<String>,
    languageCodes: Array<String>,
    selectedCode: String,
    onSelect: (String) -> Unit,
    fillHeight: Boolean,
) {
    val searchState = rememberTextFieldState()
    val searchQuery = searchState.text.toString()

    val filteredIndices =
        remember(searchQuery) {
            if (searchQuery.isBlank()) {
                languages.indices.toList()
            } else {
                languages.indices.filter { i ->
                    languages[i].contains(searchQuery, ignoreCase = true)
                }
            }
        }

    Box(
        modifier =
            Modifier.fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            androidx.compose.foundation.text.BasicTextField(
                state = searchState,
                textStyle =
                    MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                decorator = { innerTextField ->
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.pref_language_search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    innerTextField()
                },
            )
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { searchState.clearText() },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_clear),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    LazyColumn(
        modifier =
            if (fillHeight) Modifier.fillMaxWidth().weight(1f)
            else Modifier.fillMaxWidth().height(400.dp),
    ) {
        items(filteredIndices.size) { filterIdx ->
            val idx = filteredIndices[filterIdx]
            val isSelected = languageCodes[idx] == selectedCode

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (isSelected)
                                Modifier.background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                                )
                            else Modifier,
                        )
                        .clickable { onSelect(languageCodes[idx]) }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelected) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Spacer(modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = languages[idx],
                    style = MaterialTheme.typography.bodyLarge,
                    color =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
