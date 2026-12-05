package com.makd.afinity.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.R
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.HomeRow
import com.makd.afinity.data.models.auth.QuickConnectAuthorization
import com.makd.afinity.data.models.common.CardSize
import com.makd.afinity.data.models.common.DetailLayout
import com.makd.afinity.data.models.common.DrawerLibrariesMode
import com.makd.afinity.data.models.common.EpisodeLayout
import com.makd.afinity.data.models.common.HeroStyle
import com.makd.afinity.data.models.media.AfinitySegmentType
import com.makd.afinity.data.models.player.AssRenderMode
import com.makd.afinity.data.models.player.MusicQuality
import com.makd.afinity.data.models.player.SeekStep
import com.makd.afinity.data.models.player.SkipMode
import com.makd.afinity.data.models.player.VideoQuality
import com.makd.afinity.data.models.player.VideoZoomMode
import com.makd.afinity.data.models.user.User
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.admin.ServerAdminRepository
import com.makd.afinity.data.repository.auth.AuthRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.home.HomeLayoutPreferencesRepository
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.player.audiobookshelf.AudiobookPlayerSettings
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.player.audiobookshelf.BedtimeTimerSettings
import com.makd.afinity.player.common.TrackSelection
import com.makd.afinity.ui.settings.servers.ServerWithUserCount
import com.makd.afinity.util.NetworkConnectivityMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.PluginStatus
import org.jellyfin.sdk.model.api.TaskState
import timber.log.Timber

@HiltViewModel
class SettingsViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val appDataRepository: AppDataRepository,
    private val homeLayoutPreferencesRepository: HomeLayoutPreferencesRepository,
    private val serverRepository: ServerRepository,
    private val sessionManager: SessionManager,
    private val offlineModeManager: OfflineModeManager,
    private val networkConnectivityMonitor: NetworkConnectivityMonitor,
    private val audiobookshelfPlayer: AudiobookshelfPlayer,
    private val downloadRepository: DownloadRepository,
    private val adminRepository: ServerAdminRepository,
    private val audiobookPlayerSettings: AudiobookPlayerSettings,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    val bedtimeTimer: StateFlow<BedtimeTimerSettings> = audiobookPlayerSettings.bedtime

    val controlPanelStatus: StateFlow<ControlPanelStatus> =
        combine(
                adminRepository.systemInfo,
                adminRepository.plugins,
                adminRepository.scheduledTasks,
            ) { systemInfo, plugins, tasks ->
                val restartingPlugins =
                    (plugins
                            ?.getOrNull()
                            .orEmpty()
                            .filter { it.status == PluginStatus.RESTART }
                            .map { it.name } +
                            systemInfo?.getOrNull()?.completedInstallations.orEmpty().mapNotNull {
                                it.name
                            })
                        .distinct()
                val hasConfigRestart = systemInfo?.getOrNull()?.hasPendingRestart == true
                ControlPanelStatus(
                    restartRequired = hasConfigRestart || restartingPlugins.isNotEmpty(),
                    restartingPluginNames = restartingPlugins,
                    hasPendingConfigRestart = hasConfigRestart,
                    runningTask =
                        tasks
                            ?.getOrNull()
                            .orEmpty()
                            .firstOrNull { it.state != TaskState.IDLE }
                            ?.name,
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ControlPanelStatus())

    val hasOfflineMedia: StateFlow<Boolean> =
        downloadRepository
            .getCompletedDownloadsFlow()
            .map { jellyfinDownloads -> jellyfinDownloads.isNotEmpty() }
            .catch { e ->
                Timber.e(e, "Failed to observe offline media availability")
                emit(false)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _combineLibrarySections = MutableStateFlow(false)
    val combineLibrarySections: StateFlow<Boolean> = _combineLibrarySections.asStateFlow()

    private val _homeSortByDateAdded = MutableStateFlow(true)
    val homeSortByDateAdded: StateFlow<Boolean> = _homeSortByDateAdded.asStateFlow()

    val latestRowsVisible: StateFlow<Boolean> =
        homeLayoutPreferencesRepository.hiddenRows
            .map { hidden -> HomeRow.LATEST_MOVIES !in hidden || HomeRow.LATEST_TV !in hidden }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = true,
            )

    val nextUpRowVisible: StateFlow<Boolean> =
        homeLayoutPreferencesRepository.hiddenRows
            .map { hidden -> HomeRow.NEXT_UP !in hidden }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = true,
            )

    val mergeContinueWatchingNextUp: StateFlow<Boolean> =
        preferencesRepository
            .getMergeContinueWatchingNextUpFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = false,
            )

    val nextUpMaxDays: StateFlow<Int> =
        preferencesRepository
            .getNextUpMaxDaysFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = 0,
            )

    val navigationDrawerEnabled: StateFlow<Boolean> =
        preferencesRepository
            .getNavigationDrawerEnabledFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = true,
            )

    val sideSheetEnabled: StateFlow<Boolean> =
        preferencesRepository
            .getSideSheetEnabledFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = true,
            )

    val drawerLibrariesMode: StateFlow<DrawerLibrariesMode> =
        preferencesRepository
            .getDrawerLibrariesModeFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = DrawerLibrariesMode.EACH,
            )

    val episodeLayout: StateFlow<EpisodeLayout> =
        preferencesRepository
            .getEpisodeLayoutFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = EpisodeLayout.HORIZONTAL,
            )

    val detailLayout: StateFlow<DetailLayout> =
        preferencesRepository
            .getDetailLayoutFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = DetailLayout.MODERN,
            )

    val cardSize: StateFlow<CardSize> =
        preferencesRepository
            .getCardSizeFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = CardSize.SMALL,
            )

    val heroStyle: StateFlow<HeroStyle> =
        preferencesRepository
            .getHeroStyleFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = HeroStyle.FULL_BLEED,
            )

    private val _manualOfflineMode = MutableStateFlow(false)
    val manualOfflineMode: StateFlow<Boolean> = _manualOfflineMode.asStateFlow()

    private val _isNetworkAvailable = MutableStateFlow(true)
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    val effectiveOfflineMode: StateFlow<Boolean> =
        combine(_manualOfflineMode, _isNetworkAvailable) { manual, networkAvailable ->
                manual || !networkAvailable
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val connectionType = offlineModeManager.connectionType

    val connectivity = offlineModeManager.connectivity

    val appFont: StateFlow<String> =
        preferencesRepository
            .getAppFontFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = "DEFAULT",
            )

    val showRatings: StateFlow<Boolean> =
        preferencesRepository
            .getShowRatingsFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = true,
            )

    val blurUnwatchedEpisodes: StateFlow<Boolean> =
        preferencesRepository
            .getBlurUnwatchedEpisodesFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = false,
            )

    val originalImages: StateFlow<Boolean> =
        preferencesRepository
            .getOriginalImagesFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = false,
            )

    val themeMusicEnabled: StateFlow<Boolean> =
        preferencesRepository
            .getThemeMusicEnabledFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = false,
            )

    val themeMusicVolume: StateFlow<Int> =
        preferencesRepository
            .getThemeMusicVolumeFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = 50,
            )

    val themeMusicOnMobileData: StateFlow<Boolean> =
        preferencesRepository
            .getThemeMusicOnMobileDataFlow()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = false,
            )

    init {
        loadSettings()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            combine(
                    authRepository.currentUser,
                    appDataRepository.userProfileImageUrl,
                    serverRepository.currentServer,
                ) { user, profileImageUrl, server ->
                    Triple(user, profileImageUrl, server)
                }
                .collect { (user, profileImageUrl, server) ->
                    _uiState.value =
                        _uiState.value.copy(
                            currentUser = user,
                            userProfileImageUrl = profileImageUrl,
                            serverName = server?.name,
                            serverId = server?.id,
                            serverVersion = server?.version,
                            serverUrl = serverRepository.getBaseUrl().ifEmpty { null },
                            activeServer =
                                server?.let { s ->
                                    ServerWithUserCount(
                                        server = s,
                                        userCount = 0,
                                        isActiveServer = true,
                                    )
                                },
                            isAdmin = user?.isAdmin == true,
                            isLoading = false,
                        )

                    Timber.d(
                        "SettingsViewModel - Updated uiState: user=${user?.name}, server=${server?.name}",
                    )
                }
        }

        viewModelScope.launch {
            preferencesRepository.getCombineLibrarySectionsFlow().collect { combine ->
                _combineLibrarySections.value = combine
            }
        }

        viewModelScope.launch {
            preferencesRepository.getHomeSortByDateAddedFlow().collect { sortByDateAdded ->
                _homeSortByDateAdded.value = sortByDateAdded
            }
        }

        viewModelScope.launch {
            preferencesRepository.getThemeModeFlow().collect {
                _uiState.value = _uiState.value.copy(themeMode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getDynamicColorsFlow().collect {
                _uiState.value = _uiState.value.copy(dynamicColors = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getAutoPlayFlow().collect {
                _uiState.value = _uiState.value.copy(autoPlay = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSkipIntroModeFlow().collect {
                _uiState.value = _uiState.value.copy(skipIntroMode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSkipOutroModeFlow().collect {
                _uiState.value = _uiState.value.copy(skipOutroMode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSegmentSkipModeFlow(AfinitySegmentType.RECAP).collect {
                _uiState.value = _uiState.value.copy(skipRecapMode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSegmentSkipModeFlow(AfinitySegmentType.PREVIEW).collect {
                _uiState.value = _uiState.value.copy(skipPreviewMode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSegmentSkipModeFlow(AfinitySegmentType.COMMERCIAL).collect {
                _uiState.value = _uiState.value.copy(skipCommercialMode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getPipGestureEnabledFlow().collect {
                _uiState.value = _uiState.value.copy(pipGestureEnabled = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getPipBackgroundPlayFlow().collect {
                _uiState.value = _uiState.value.copy(pipBackgroundPlay = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getOfflineModeFlow().collect { _manualOfflineMode.value = it }
        }

        viewModelScope.launch {
            networkConnectivityMonitor.isNetworkAvailable.collect { isAvailable ->
                _isNetworkAvailable.value = isAvailable
                Timber.d("Network availability changed: $isAvailable")
            }
        }

        viewModelScope.launch {
            preferencesRepository.getLogoAutoHideFlow().collect {
                _uiState.value = _uiState.value.copy(logoAutoHide = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getPauseScreenEnabledFlow().collect {
                _uiState.value = _uiState.value.copy(pauseScreenEnabled = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getPauseScreenDelaySecondsFlow().collect {
                _uiState.value = _uiState.value.copy(pauseScreenDelaySeconds = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSeekBackStepFlow().collect {
                _uiState.value = _uiState.value.copy(seekBackStep = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSeekForwardStepFlow().collect {
                _uiState.value = _uiState.value.copy(seekForwardStep = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getChapterSkipGestureFlow().collect {
                _uiState.value = _uiState.value.copy(chapterSkipGesture = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSwapGestureIndicatorsFlow().collect {
                _uiState.value = _uiState.value.copy(swapGestureIndicators = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSeekGestureEnabledFlow().collect {
                _uiState.value = _uiState.value.copy(seekGestureEnabled = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getBrightnessGestureEnabledFlow().collect {
                _uiState.value = _uiState.value.copy(brightnessGestureEnabled = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getVolumeGestureEnabledFlow().collect {
                _uiState.value = _uiState.value.copy(volumeGestureEnabled = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getDefaultVideoZoomModeFlow().collect { mode ->
                _uiState.value = _uiState.value.copy(defaultVideoZoomMode = mode)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getAssRenderModeFlow().collect { mode ->
                _uiState.value = _uiState.value.copy(assRenderMode = mode)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getPreferredAudioLanguageFlow().collect { lang ->
                _uiState.value = _uiState.value.copy(preferredAudioLanguage = lang)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getPreferredSubtitleLanguageFlow().collect { lang ->
                _uiState.value = _uiState.value.copy(preferredSubtitleLanguage = lang)
            }
        }

        viewModelScope.launch {
            combine(
                    preferencesRepository.getSubtitleModeOverrideFlow(),
                    sessionManager.currentSession,
                ) { override, session ->
                    override to
                        TrackSelection.resolveSubtitleMode(
                            override = override,
                            serverMode = session?.userConfiguration?.subtitleMode,
                        )
                }
                .collect { (override, effectiveMode) ->
                    _uiState.value =
                        _uiState.value.copy(
                            subtitleModeOverride = override,
                            sdhPreferenceApplies =
                                TrackSelection.usesHearingImpairedPreference(effectiveMode),
                        )
                }
        }

        viewModelScope.launch {
            preferencesRepository.getPreferSdhSubtitlesFlow().collect { enabled ->
                _uiState.value = _uiState.value.copy(preferSdhSubtitles = enabled)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getCastHevcEnabledFlow().collect {
                _uiState.value = _uiState.value.copy(castHevcEnabled = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getCastMaxBitrateFlow().collect {
                _uiState.value = _uiState.value.copy(castMaxBitrate = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getBufferSizeMbFlow().collect {
                _uiState.value = _uiState.value.copy(bufferSizeMb = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getVideoQualityWifiFlow().collect {
                _uiState.value = _uiState.value.copy(videoQualityWifi = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getVideoQualityCellularFlow().collect {
                _uiState.value = _uiState.value.copy(videoQualityCellular = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getTranscodeMaxAudioChannelsFlow().collect {
                _uiState.value = _uiState.value.copy(transcodeMaxAudioChannels = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getAllowHdrPassthroughFlow().collect {
                _uiState.value = _uiState.value.copy(allowHdrPassthrough = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getMusicQualityWifiFlow().collect {
                _uiState.value = _uiState.value.copy(musicQualityWifi = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getMusicQualityCellularFlow().collect {
                _uiState.value = _uiState.value.copy(musicQualityCellular = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getNeverTranscodeFlow().collect {
                _uiState.value = _uiState.value.copy(neverTranscode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getMusicNeverTranscodeFlow().collect {
                _uiState.value = _uiState.value.copy(musicNeverTranscode = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getMusicSwipeToSkipFlow().collect {
                _uiState.value = _uiState.value.copy(musicSwipeToSkip = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getAbsSwipeToSkipFlow().collect {
                _uiState.value = _uiState.value.copy(absSwipeToSkip = it)
            }
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            try {
                preferencesRepository.setThemeMode(mode)
                Timber.d("Theme mode set to: $mode")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set theme mode")
            }
        }
    }

    fun toggleDynamicColors(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setDynamicColors(enabled)
                Timber.d("Dynamic colors set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle dynamic colors")
            }
        }
    }

    fun toggleCombineLibrarySections(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCombineLibrarySections(enabled) }
    }

    fun toggleHomeSortByDateAdded(sortByDateAdded: Boolean) {
        viewModelScope.launch { preferencesRepository.setHomeSortByDateAdded(sortByDateAdded) }
    }

    fun toggleMergeContinueWatchingNextUp(merge: Boolean) {
        viewModelScope.launch { preferencesRepository.setMergeContinueWatchingNextUp(merge) }
    }

    fun setNextUpMaxDays(days: Int) {
        viewModelScope.launch { preferencesRepository.setNextUpMaxDays(days) }
    }

    fun toggleNavigationDrawer(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNavigationDrawerEnabled(enabled) }
    }

    fun setDrawerLibrariesMode(mode: DrawerLibrariesMode) {
        viewModelScope.launch { preferencesRepository.setDrawerLibrariesMode(mode) }
    }

    fun toggleSideSheet(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSideSheetEnabled(enabled) }
    }

    fun toggleAutoPlay(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setAutoPlay(enabled)
                Timber.d("Auto-play set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle auto-play")
            }
        }
    }

    fun togglePipGesture(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPipGestureEnabled(enabled)
                Timber.d("PIP gesture set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle PIP gesture")
            }
        }
    }

    fun togglePipBackgroundPlay(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPipBackgroundPlay(enabled)
                Timber.d("PIP background play set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle PIP background play")
            }
        }
    }

    fun setSkipIntroMode(mode: SkipMode) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSkipIntroMode(mode)
                Timber.d("Skip intro mode set to: ${mode.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set skip intro mode")
            }
        }
    }

    fun setSkipOutroMode(mode: SkipMode) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSkipOutroMode(mode)
                Timber.d("Skip outro mode set to: ${mode.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set skip outro mode")
            }
        }
    }

    fun setSegmentSkipMode(type: AfinitySegmentType, mode: SkipMode) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSegmentSkipMode(type, mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set skip mode for $type")
            }
        }
    }

    fun toggleOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setOfflineMode(enabled)
                Timber.d("Offline mode set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle offline mode")
            }
        }
    }

    fun toggleLogoAutoHide(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setLogoAutoHide(enabled)
                Timber.d("Logo auto-hide set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle logo auto-hide")
            }
        }
    }

    fun togglePauseScreen(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPauseScreenEnabled(enabled)
                Timber.d("Pause screen set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle pause screen")
            }
        }
    }

    fun setSeekBackStep(step: SeekStep) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSeekBackStep(step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set seek back step")
            }
        }
    }

    fun setSeekForwardStep(step: SeekStep) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSeekForwardStep(step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set seek forward step")
            }
        }
    }

    fun setPauseScreenDelaySeconds(seconds: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPauseScreenDelaySeconds(seconds)
                Timber.d("Pause screen delay set to: ${seconds}s")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set pause screen delay")
            }
        }
    }

    fun toggleChapterSkipGesture(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setChapterSkipGesture(enabled)
                Timber.d("Chapter skip gesture set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle chapter skip gesture")
            }
        }
    }

    fun toggleSwapGestureIndicators(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSwapGestureIndicators(enabled)
                Timber.d("Swap gesture indicators set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle swap gesture indicators")
            }
        }
    }

    fun toggleSeekGesture(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSeekGestureEnabled(enabled)
                Timber.d("Seek gesture set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle seek gesture")
            }
        }
    }

    fun toggleBrightnessGesture(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setBrightnessGestureEnabled(enabled)
                Timber.d("Brightness gesture set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle brightness gesture")
            }
        }
    }

    fun toggleVolumeGesture(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setVolumeGestureEnabled(enabled)
                Timber.d("Volume gesture set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle volume gesture")
            }
        }
    }

    fun setDefaultVideoZoomMode(mode: VideoZoomMode) {
        viewModelScope.launch {
            try {
                preferencesRepository.setDefaultVideoZoomMode(mode)
                Timber.d("Default video zoom mode set to: ${mode.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set default video zoom mode")
            }
        }
    }

    fun setAssRenderMode(mode: AssRenderMode) {
        viewModelScope.launch {
            try {
                preferencesRepository.setAssRenderMode(mode)
                Timber.d("ASS render mode set to: ${mode.value}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set ASS render mode")
            }
        }
    }

    fun setPreferredAudioLanguage(language: String) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPreferredAudioLanguage(language)
                Timber.d("Preferred audio language set to: $language")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set preferred audio language")
            }
        }
    }

    fun setPreferredSubtitleLanguage(language: String) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPreferredSubtitleLanguage(language)
                Timber.d("Preferred subtitle language set to: $language")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set preferred subtitle language")
            }
        }
    }

    fun togglePreferSdhSubtitles(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setPreferSdhSubtitles(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set SDH subtitle preference")
            }
        }
    }

    fun setSubtitleModeOverride(mode: String) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSubtitleModeOverride(mode)
                Timber.d("Subtitle mode override set to: $mode")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set subtitle mode override")
            }
        }
    }

    fun setCastHevcEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setCastHevcEnabled(enabled)
                Timber.d("Cast HEVC set to: $enabled")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set cast HEVC")
            }
        }
    }

    fun setCastMaxBitrate(bitrate: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setCastMaxBitrate(bitrate)
                Timber.d("Cast max bitrate set to: $bitrate")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set cast max bitrate")
            }
        }
    }

    fun setVideoQualityWifi(bitrate: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setVideoQualityWifi(bitrate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set Wi-Fi video quality")
            }
        }
    }

    fun setVideoQualityCellular(bitrate: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setVideoQualityCellular(bitrate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set cellular video quality")
            }
        }
    }

    fun setTranscodeMaxAudioChannels(channels: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setTranscodeMaxAudioChannels(channels)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set transcode audio channels")
            }
        }
    }

    fun setMusicQualityWifi(bitrate: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setMusicQualityWifi(bitrate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set Wi-Fi music quality")
            }
        }
    }

    fun setMusicQualityCellular(bitrate: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setMusicQualityCellular(bitrate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set cellular music quality")
            }
        }
    }

    fun setNeverTranscode(never: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setNeverTranscode(never)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set never transcode")
            }
        }
    }

    fun setMusicNeverTranscode(never: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setMusicNeverTranscode(never)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set music never transcode")
            }
        }
    }

    fun toggleMusicSwipeToSkip(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setMusicSwipeToSkip(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle music swipe to skip")
            }
        }
    }

    fun setBedtimeTimerEnabled(enabled: Boolean) {
        audiobookPlayerSettings.updateBedtime { it.copy(enabled = enabled) }
    }

    fun setBedtimeStart(minutes: Int) {
        audiobookPlayerSettings.updateBedtime { it.copy(startMinutes = minutes) }
    }

    fun setBedtimeEnd(minutes: Int) {
        audiobookPlayerSettings.updateBedtime { it.copy(endMinutes = minutes) }
    }

    fun setBedtimeLength(minutes: Int) {
        audiobookPlayerSettings.updateBedtime { it.copy(lengthMinutes = minutes) }
    }

    fun setBedtimeRewind(enabled: Boolean) {
        audiobookPlayerSettings.updateBedtime { it.copy(rewind = enabled) }
    }

    fun toggleAbsSwipeToSkip(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setAbsSwipeToSkip(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle audiobook swipe to skip")
            }
        }
    }

    fun setAllowHdrPassthrough(allow: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setAllowHdrPassthrough(allow)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set HDR passthrough")
            }
        }
    }

    fun setBufferSizeMb(sizeMb: Int) {
        viewModelScope.launch {
            try {
                preferencesRepository.setBufferSizeMb(sizeMb)
                Timber.d("Buffer size set to: ${sizeMb}MB")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set buffer size")
            }
        }
    }

    fun setEpisodeLayout(layout: EpisodeLayout) {
        viewModelScope.launch {
            try {
                preferencesRepository.setEpisodeLayout(layout)
                Timber.d("Episode layout set to: ${layout.getDisplayName()}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set episode layout")
            }
        }
    }

    fun setDetailLayout(layout: DetailLayout) {
        viewModelScope.launch {
            try {
                preferencesRepository.setDetailLayout(layout)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set detail layout")
            }
        }
    }

    fun setCardSize(size: CardSize) {
        viewModelScope.launch {
            try {
                preferencesRepository.setCardSize(size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set card size")
            }
        }
    }

    fun setHeroStyle(style: HeroStyle) {
        viewModelScope.launch {
            try {
                preferencesRepository.setHeroStyle(style)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set hero style")
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isLoggingOut = true)

                withContext(NonCancellable) {
                    try {
                        audiobookshelfPlayer.releaseAndAwaitFinalSave()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "Failed to stop Audiobookshelf playback before logout")
                    }

                    appDataRepository.clearAllData()

                    authRepository.logout()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Logout failed")
                _uiState.value =
                    _uiState.value.copy(
                        isLoggingOut = false,
                        error = context.getString(R.string.error_logout_failed_fmt, e.message),
                    )
            }
        }
    }

    fun setAppFont(fontName: String) {
        viewModelScope.launch { preferencesRepository.setAppFont(fontName) }
    }

    fun toggleOriginalImages(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setOriginalImages(enabled) }
    }

    fun toggleThemeMusic(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setThemeMusicEnabled(enabled) }
    }

    fun setThemeMusicVolume(percent: Int) {
        viewModelScope.launch { preferencesRepository.setThemeMusicVolume(percent) }
    }

    fun toggleThemeMusicOnMobileData(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setThemeMusicOnMobileData(enabled) }
    }

    fun toggleShowRatings(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowRatings(enabled) }
    }

    fun toggleBlurUnwatchedEpisodes(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBlurUnwatchedEpisodes(enabled) }
    }

    fun authorizeQuickConnect(code: String) {
        viewModelScope.launch {
            try {
                _uiState.value =
                    _uiState.value.copy(
                        isAuthorizingQuickConnect = true,
                        quickConnectAuthError = null,
                        quickConnectAuthSuccess = false,
                    )
                val authorized =
                    authRepository.authorizeQuickConnect(code) == QuickConnectAuthorization.APPROVED
                _uiState.value =
                    _uiState.value.copy(
                        isAuthorizingQuickConnect = false,
                        quickConnectAuthSuccess = authorized,
                        quickConnectAuthError =
                            if (!authorized)
                                context.getString(R.string.error_quickconnect_invalid_code)
                            else null,
                    )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "QuickConnect authorization failed")
                _uiState.value =
                    _uiState.value.copy(
                        isAuthorizingQuickConnect = false,
                        quickConnectAuthError =
                            context.getString(
                                R.string.error_quickconnect_failed_fmt,
                                e.message,
                            ),
                    )
            }
        }
    }

    fun clearQuickConnectAuthState() {
        _uiState.value =
            _uiState.value.copy(
                quickConnectAuthSuccess = false,
                quickConnectAuthError = null,
            )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}

data class ControlPanelStatus(
    val restartRequired: Boolean = false,
    val restartingPluginNames: List<String> = emptyList(),
    val hasPendingConfigRestart: Boolean = false,
    val runningTask: String? = null,
)

data class SettingsUiState(
    val currentUser: User? = null,
    val serverName: String? = null,
    val serverId: String? = null,
    val serverVersion: String? = null,
    val serverUrl: String? = null,
    val userProfileImageUrl: String? = null,
    val activeServer: ServerWithUserCount? = null,
    val isAdmin: Boolean = false,
    val themeMode: String = "SYSTEM",
    val dynamicColors: Boolean = true,
    val autoPlay: Boolean = true,
    val pipGestureEnabled: Boolean = false,
    val pipBackgroundPlay: Boolean = true,
    val skipIntroMode: SkipMode = SkipMode.BUTTON,
    val skipOutroMode: SkipMode = SkipMode.BUTTON,
    val skipRecapMode: SkipMode = SkipMode.DISABLED,
    val skipPreviewMode: SkipMode = SkipMode.DISABLED,
    val skipCommercialMode: SkipMode = SkipMode.DISABLED,
    val logoAutoHide: Boolean = false,
    val pauseScreenEnabled: Boolean = false,
    val pauseScreenDelaySeconds: Int = 0,
    val seekBackStep: SeekStep = SeekStep.defaultBack,
    val seekForwardStep: SeekStep = SeekStep.defaultForward,
    val chapterSkipGesture: Boolean = true,
    val swapGestureIndicators: Boolean = false,
    val seekGestureEnabled: Boolean = true,
    val brightnessGestureEnabled: Boolean = true,
    val volumeGestureEnabled: Boolean = true,
    val defaultVideoZoomMode: VideoZoomMode = VideoZoomMode.FIT,
    val assRenderMode: AssRenderMode = AssRenderMode.default,
    val preferredAudioLanguage: String = "",
    val preferredSubtitleLanguage: String = "",
    val subtitleModeOverride: String = "",
    val preferSdhSubtitles: Boolean = false,
    val sdhPreferenceApplies: Boolean = true,
    val castHevcEnabled: Boolean = false,
    val castMaxBitrate: Int = 16_000_000,
    val videoQualityWifi: Int = VideoQuality.ORIGINAL_BITRATE,
    val videoQualityCellular: Int = VideoQuality.ORIGINAL_BITRATE,
    val transcodeMaxAudioChannels: Int = 6,
    val allowHdrPassthrough: Boolean = true,
    val neverTranscode: Boolean = false,
    val musicNeverTranscode: Boolean = false,
    val musicSwipeToSkip: Boolean = true,
    val absSwipeToSkip: Boolean = true,
    val musicQualityWifi: Int = MusicQuality.ORIGINAL_BITRATE,
    val musicQualityCellular: Int = MusicQuality.CELLULAR_DEFAULT_BITRATE,
    val bufferSizeMb: Int = 64,
    val isLoading: Boolean = true,
    val isLoggingOut: Boolean = false,
    val error: String? = null,
    val isAuthorizingQuickConnect: Boolean = false,
    val quickConnectAuthSuccess: Boolean = false,
    val quickConnectAuthError: String? = null,
)
