package com.makd.afinity.ui.podcast

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.R
import com.makd.afinity.data.autodownload.PlayedItemEventBus
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.MediaRefreshBus
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.RefreshTrigger
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.extensions.toAfinityTrack
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.podcasts.PODCAST_EPISODE_DETAIL_FIELDS
import com.makd.afinity.data.podcasts.applyPendingLocalTrackProgress
import com.makd.afinity.data.podcasts.loadLocalPodcastTrack
import com.makd.afinity.data.podcasts.mergeLocalPodcastTrackAssets
import com.makd.afinity.data.podcasts.overlayFreshPodcastTrackMetadata
import com.makd.afinity.data.podcasts.syncLocalPodcastTrackMetadata
import com.makd.afinity.data.podcasts.syncLocalTrackUserDataIfSynced
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.NoActiveSessionException
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.data.repository.userdata.UserDataRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.navigation.PodcastEpisodeDetailKey
import com.makd.afinity.ui.components.DownloadConfirm
import com.makd.afinity.ui.components.singleDownloadConfirm
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

private const val TICKS_PER_MS = 10_000L

@Immutable
data class PodcastEpisodeDetailUiState(
    val episode: AfinityTrack? = null,
    val isLoading: Boolean = true,
    @param:StringRes val errorRes: Int? = null,
)

@HiltViewModel(assistedFactory = PodcastEpisodeDetailViewModel.Factory::class)
class PodcastEpisodeDetailViewModel
@AssistedInject
constructor(
    private val mediaRepository: MediaRepository,
    private val musicRepository: MusicRepository,
    private val userDataRepository: UserDataRepository,
    private val databaseRepository: DatabaseRepository,
    private val appDataRepository: AppDataRepository,
    private val sessionManager: SessionManager,
    private val mediaRefreshBus: MediaRefreshBus,
    private val playedItemEventBus: PlayedItemEventBus,
    private val itemStore: ItemStore,
    private val downloadRepository: DownloadRepository,
    private val offlineModeManager: OfflineModeManager,
    downloadPermissions: DownloadPermissions,
    @param:Assisted private val navKey: PodcastEpisodeDetailKey,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(navKey: PodcastEpisodeDetailKey): PodcastEpisodeDetailViewModel
    }

    val itemId: UUID = UUID.fromString(navKey.itemId)

    val isOffline: StateFlow<Boolean> = offlineModeManager.isOffline

    val isDownloadAllowedByServer: StateFlow<Boolean> = downloadPermissions.isAllowedByServer

    val canDownloadOnNetwork: StateFlow<Boolean> = downloadPermissions.isAllowedOnNetwork

    private val _uiState = MutableStateFlow(PodcastEpisodeDetailUiState())
    val uiState: StateFlow<PodcastEpisodeDetailUiState> =
        itemStore.project(viewModelScope, _uiState) { state ->
            val episode = state.episode?.let { liveOwner(it) }
            if (episode === state.episode) state else state.copy(episode = episode)
        }

    val downloadInfo: StateFlow<DownloadInfo?> =
        downloadRepository
            .getAllDownloadsFlow()
            .map { downloads -> downloads.find { it.itemId == itemId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var loadJob: Job? = null

    init {
        load()
    }

    fun retry() {
        load()
    }

    private fun mergeCachedWithStoreMetadata(cached: AfinityTrack): AfinityTrack {
        val stored = itemStore.getAs<AfinityTrack>(itemId) ?: return cached
        if (!itemStore.isContentStale(itemId)) {
            return overlayFreshPodcastTrackMetadata(cached, stored)
        }
        return cached.copy(
            overview = cached.overview ?: stored.overview,
            premiereDate = cached.premiereDate ?: stored.premiereDate,
            dateCreated = cached.dateCreated ?: stored.dateCreated,
        )
    }

    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val cached =
                loadLocalPodcastTrack(itemId, sessionManager, databaseRepository)?.let {
                    applyPendingLocalTrackProgress(it, sessionManager, databaseRepository)
                }
            if (cached != null) {
                val initial = mergeCachedWithStoreMetadata(cached)
                itemStore.put(initial)
                _uiState.update {
                    it.copy(episode = initial, isLoading = false, errorRes = null)
                }
            } else {
                _uiState.update { it.copy(isLoading = true, errorRes = null) }
            }

            if (offlineModeManager.isCurrentlyOffline()) {
                if (cached == null) {
                    _uiState.update {
                        it.copy(isLoading = false, errorRes = R.string.item_error_not_found)
                    }
                }
                return@launch
            }

            mediaRepository
                .getItemResult(itemId, fields = PODCAST_EPISODE_DETAIL_FIELDS)
                .onSuccess { dto ->
                    val onlineTrack = dto?.toAfinityTrack(mediaRepository.getBaseUrl())
                    if (onlineTrack != null) {
                        val merged =
                            if (cached != null) {
                                mergeLocalPodcastTrackAssets(onlineTrack, cached)
                            } else {
                                onlineTrack
                            }
                        val resolved =
                            applyPendingLocalTrackProgress(
                                merged,
                                sessionManager,
                                databaseRepository,
                            )
                        if (cached != null) {
                            syncLocalTrackUserDataIfSynced(
                                resolved,
                                sessionManager,
                                databaseRepository,
                            )
                            syncLocalPodcastTrackMetadata(
                                resolved,
                                sessionManager,
                                databaseRepository,
                            )
                        }
                        itemStore.put(resolved)
                        _uiState.update {
                            it.copy(episode = resolved, isLoading = false, errorRes = null)
                        }
                    } else if (cached == null) {
                        _uiState.update {
                            it.copy(isLoading = false, errorRes = R.string.item_error_not_found)
                        }
                    }
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    if (cached != null) {
                        Timber.d(
                            e,
                            "Background refresh failed for downloaded podcast episode $itemId",
                        )
                        return@onFailure
                    }
                    if (e !is NoActiveSessionException) {
                        Timber.e(e, "Failed to load podcast episode $itemId")
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorRes = R.string.error_load_content_generic,
                        )
                    }
                }
        }
    }

    fun togglePlayed() {
        val episode = uiState.value.episode ?: return
        val target = !episode.played
        val patch = UserDataPatch(played = target, playbackPositionTicks = 0L)
        val revert =
            UserDataPatch(
                played = episode.played,
                playbackPositionTicks = episode.playbackPositionTicks,
            )
        itemStore.putIfAbsent(listOf(episode))
        itemStore.applyPatch(episode.id, patch)
        viewModelScope.launch {
            try {
                val success =
                    if (target) userDataRepository.markWatched(episode.id)
                    else userDataRepository.markUnwatched(episode.id)
                if (success) {
                    mediaRepository.updateContinueListeningPodcast(
                        episode.copy(played = target, playbackPositionTicks = 0L),
                    )
                    mediaRefreshBus.emit(RefreshTrigger.USER_DATA_CHANGED)
                    if (target) {
                        playedItemEventBus.emitPlayed(episode.id)
                    }
                } else {
                    itemStore.applyPatch(episode.id, revert)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle played state for podcast episode ${episode.id}")
                itemStore.applyPatch(episode.id, revert)
            }
        }
    }

    fun toggleFavorite() {
        val episode = uiState.value.episode ?: return
        val target = !episode.favorite
        itemStore.putIfAbsent(listOf(episode))
        itemStore.applyPatch(episode.id, UserDataPatch(favorite = target))
        viewModelScope.launch {
            try {
                musicRepository.setFavorite(episode.id, target)
                appDataRepository.updateTrackFavoriteStatus(episode, target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to toggle favorite state for podcast episode ${episode.id}")
                itemStore.applyPatch(episode.id, UserDataPatch(favorite = episode.favorite))
            }
        }
    }

    fun startDownload(volumeId: String? = null) {
        viewModelScope.launch {
            downloadRepository.startDownload(itemId, "", volumeId = volumeId).onFailure { e ->
                if (e is CancellationException) throw e
                Timber.w(e, "Failed to start podcast episode download for $itemId")
            }
        }
    }

    fun pauseDownload() {
        val info = downloadInfo.value ?: return
        viewModelScope.launch { downloadRepository.pauseDownload(info.id) }
    }

    fun resumeDownload() {
        val info = downloadInfo.value ?: return
        viewModelScope.launch { downloadRepository.resumeDownload(info.id) }
    }

    fun cancelOrDeleteDownload() {
        val info = downloadInfo.value ?: return
        viewModelScope.launch {
            if (info.status == DownloadStatus.COMPLETED) {
                downloadRepository.deleteDownload(info.id)
            } else {
                downloadRepository.cancelDownload(info.id)
            }
        }
    }

    fun downloadConfirm(title: String): DownloadConfirm? =
        downloadInfo.value?.singleDownloadConfirm(title)
}

fun AfinityTrack.resumePositionMs(): Long =
    if (!played && playbackPositionTicks > 0L) {
        (playbackPositionTicks / TICKS_PER_MS).coerceAtLeast(0L)
    } else {
        0L
    }
