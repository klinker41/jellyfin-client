package com.makd.afinity.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.R
import com.makd.afinity.data.history.PlayHistoryRecorder
import com.makd.afinity.data.history.sync.PlayHistorySync
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.auth.QuickConnectAuthorization
import com.makd.afinity.data.models.player.MusicQuality
import com.makd.afinity.data.models.player.SurroundPassthrough
import com.makd.afinity.data.models.player.VideoQuality
import com.makd.afinity.data.models.user.User
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.auth.AuthRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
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
import timber.log.Timber

@HiltViewModel
class SettingsViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val appDataRepository: AppDataRepository,
    private val serverRepository: ServerRepository,
    private val sessionManager: SessionManager,
    private val offlineModeManager: OfflineModeManager,
    private val networkConnectivityMonitor: NetworkConnectivityMonitor,
    private val audiobookshelfPlayer: AudiobookshelfPlayer,
    private val downloadRepository: DownloadRepository,
    private val playHistoryRecorder: PlayHistoryRecorder,
    private val playHistorySync: PlayHistorySync,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    val hasOfflineMedia: StateFlow<Boolean> =
        downloadRepository
            .getCompletedDownloadsFlow()
            .map { jellyfinDownloads -> jellyfinDownloads.isNotEmpty() }
            .catch { e ->
                Timber.e(e, "Failed to observe offline media availability")
                emit(false)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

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
                            isLoading = false,
                        )

                    Timber.d(
                        "SettingsViewModel - Updated uiState: user=${user?.name}, server=${server?.name}",
                    )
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
            preferencesRepository.getSurroundPassthroughFlow().collect { mode ->
                _uiState.value = _uiState.value.copy(surroundPassthrough = mode)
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
            preferencesRepository.getRememberPlayHistoryFlow().collect {
                _uiState.value = _uiState.value.copy(rememberPlayHistory = it)
            }
        }

        viewModelScope.launch {
            preferencesRepository.getSyncPlayHistoryFlow().collect {
                _uiState.value = _uiState.value.copy(syncPlayHistory = it)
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

    fun setSurroundPassthrough(mode: SurroundPassthrough) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSurroundPassthrough(mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set surround passthrough")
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

    fun setRememberPlayHistory(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setRememberPlayHistory(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set remember play history")
            }
        }
    }

    fun setSyncPlayHistory(enabled: Boolean) {
        viewModelScope.launch {
            try {
                preferencesRepository.setSyncPlayHistory(enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to set sync play history")
            }
        }
    }

    fun clearPlayHistory() {
        val session = sessionManager.currentSession.value ?: return
        viewModelScope.launch {
            try {
                playHistoryRecorder.clear(session.serverId, session.userId)
                playHistorySync.clearRemote()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to clear play history")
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

data class SettingsUiState(
    val currentUser: User? = null,
    val serverName: String? = null,
    val serverId: String? = null,
    val serverVersion: String? = null,
    val serverUrl: String? = null,
    val userProfileImageUrl: String? = null,
    val activeServer: ServerWithUserCount? = null,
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
    val rememberPlayHistory: Boolean = true,
    val syncPlayHistory: Boolean = true,
    val musicQualityWifi: Int = MusicQuality.ORIGINAL_BITRATE,
    val musicQualityCellular: Int = MusicQuality.CELLULAR_DEFAULT_BITRATE,
    val bufferSizeMb: Int = 64,
    val surroundPassthrough: SurroundPassthrough = SurroundPassthrough.default,
    val isLoading: Boolean = true,
    val isLoggingOut: Boolean = false,
    val error: String? = null,
    val isAuthorizingQuickConnect: Boolean = false,
    val quickConnectAuthSuccess: Boolean = false,
    val quickConnectAuthError: String? = null,
)
