package com.makd.afinity.ui.music.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.AdminChangeKind
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.models.music.AfinityAlbum
import com.makd.afinity.data.models.music.AfinityArtist
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.navigation.MusicArtistKey
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class MusicArtistUiState(
    val artist: AfinityArtist? = null,
    val preview: AfinityArtist? = null,
    val topTracks: List<AfinityTrack> = emptyList(),
    val albums: List<AfinityAlbum> = emptyList(),
    val appearsOn: List<AfinityAlbum> = emptyList(),
    val musicVideos: List<AfinityMusicVideo> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val trackDownloadInfos: Map<UUID, DownloadInfo> = emptyMap(),
)

@HiltViewModel(assistedFactory = MusicArtistViewModel.Factory::class)
class MusicArtistViewModel
@AssistedInject
constructor(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val adminChangeBroadcaster: AdminChangeBroadcaster,
    private val appDataRepository: AppDataRepository,
    private val downloadPermissions: DownloadPermissions,
    private val itemStore: ItemStore,
    private val offlineModeManager: OfflineModeManager,
    private val mediaRepository: MediaRepository,
    @param:Assisted private val navKey: MusicArtistKey,
    @Assisted openedArtist: AfinityArtist?,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(navKey: MusicArtistKey, openedArtist: AfinityArtist?): MusicArtistViewModel
    }

    val artistId: UUID = UUID.fromString(navKey.artistId)

    val isDownloadAllowedByServer: StateFlow<Boolean> = downloadPermissions.isAllowedByServer

    val canDownloadOnNetwork: StateFlow<Boolean> = downloadPermissions.isAllowedOnNetwork

    private val _uiState =
        MutableStateFlow(
            MusicArtistUiState(
                preview =
                    itemStore.getAs<AfinityArtist>(artistId)
                        ?: openedArtist?.takeIf { it.name.isNotBlank() },
            ),
        )
    val uiState: StateFlow<MusicArtistUiState> =
        itemStore.project(viewModelScope, _uiState) { state ->
            val artist = state.artist?.let { liveOwner(it) }
            val topTracks = liveOwners(state.topTracks)
            val albums = liveOwners(state.albums)
            val appearsOn = liveOwners(state.appearsOn)
            val musicVideos = live(state.musicVideos)
            if (
                artist === state.artist &&
                    topTracks === state.topTracks &&
                    albums === state.albums &&
                    appearsOn === state.appearsOn &&
                    musicVideos === state.musicVideos
            ) {
                state
            } else {
                state.copy(
                    artist = artist,
                    topTracks = topTracks,
                    albums = albums,
                    appearsOn = appearsOn,
                    musicVideos = musicVideos,
                )
            }
        }

    init {
        load()
        observeDownloads()

        viewModelScope.launch {
            adminChangeBroadcaster.changes.collect { change ->
                if (change.kind == AdminChangeKind.DELETED) return@collect
                val state = _uiState.value
                val ownIds = mutableSetOf(artistId.toString())
                state.albums.mapTo(ownIds) { it.id.toString() }
                state.topTracks.mapTo(ownIds) { it.id.toString() }
                if (change.itemId in ownIds) load(showLoading = false)
            }
        }
    }

    private fun observeDownloads() {
        viewModelScope.launch {
            downloadRepository.getAllDownloadsFlow().collect { allDownloads ->
                _uiState.update {
                    it.copy(
                        trackDownloadInfos =
                            allDownloads
                                .filter { d -> d.itemType == "Audio" }
                                .associateBy { d -> d.itemId },
                    )
                }
            }
        }
    }

    suspend fun allTracks(): List<AfinityTrack> =
        musicRepository.getArtistTracks(artistId).ifEmpty { _uiState.value.topTracks }

    fun removeTrack(trackId: UUID) {
        _uiState.update { state ->
            state.copy(topTracks = state.topTracks.filterNot { it.id == trackId })
        }
    }

    private fun load(showLoading: Boolean = true) {
        viewModelScope.launch {
            if (showLoading) _uiState.update { it.copy(isLoading = true, loadFailed = false) }
            try {
                val artistDeferred = async { musicRepository.getArtistByIdResult(artistId) }
                val tracksDeferred = async {
                    musicRepository.getArtistTopTracks(artistId, limit = POPULAR_COUNT)
                }
                val albumsDeferred = async { musicRepository.getArtistAlbums(artistId) }
                val appearsDeferred = async { musicRepository.getArtistAppearsOn(artistId) }
                val musicVideosDeferred = async {
                    if (offlineModeManager.isCurrentlyOffline()) emptyList()
                    else mediaRepository.getMusicVideos(artistIds = listOf(artistId))
                }

                val artistResult = artistDeferred.await()
                if (artistResult.isFailure && !showLoading && _uiState.value.artist != null) {
                    return@launch
                }
                val artist = artistResult.getOrNull()
                val topTracks = tracksDeferred.await()
                val albums = albumsDeferred.await()
                val appearsOn = appearsDeferred.await()
                val musicVideos = musicVideosDeferred.await()
                _uiState.update {
                    it.copy(
                        artist = artist,
                        topTracks = topTracks,
                        albums = albums,
                        appearsOn = appearsOn,
                        musicVideos = musicVideos,
                        isLoading = false,
                        loadFailed = artistResult.isFailure,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to load artist $artistId")
                _uiState.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    fun refresh() = load()

    fun toggleTrackFavorite(trackId: UUID) {
        val track = uiState.value.topTracks.find { it.id == trackId } ?: return
        val newFavorite = !track.favorite
        itemStore.applyPatch(trackId, UserDataPatch(favorite = newFavorite))
        viewModelScope.launch {
            runCatching { musicRepository.setFavorite(trackId, newFavorite) }
                .onSuccess { appDataRepository.updateTrackFavoriteStatus(track, newFavorite) }
                .onFailure {
                    itemStore.applyPatch(trackId, UserDataPatch(favorite = track.favorite))
                }
        }
    }

    fun toggleFavorite() {
        val artist = uiState.value.artist ?: return
        val newFavorite = !artist.favorite
        itemStore.applyPatch(artist.id, UserDataPatch(favorite = newFavorite))
        viewModelScope.launch {
            runCatching { musicRepository.setFavorite(artist.id, newFavorite) }
                .onSuccess {
                    appDataRepository.updateArtistFavoriteStatus(artist, newFavorite)
                    adminChangeBroadcaster.notifyItemChanged(artist.id.toString())
                }
                .onFailure {
                    itemStore.applyPatch(artist.id, UserDataPatch(favorite = artist.favorite))
                }
        }
    }

    fun downloadArtist() {
        viewModelScope.launch {
            downloadRepository.startArtistDownload(artistId).onFailure {
                Timber.e(it, "Failed to initMonitoring artist download")
            }
        }
    }

    fun downloadAlbum(albumId: UUID) {
        viewModelScope.launch {
            downloadRepository.startAlbumDownload(albumId).onFailure {
                Timber.e(it, "Failed to initMonitoring album download for $albumId")
            }
        }
    }

    fun downloadTrack(trackId: UUID, volumeId: String? = null) {
        viewModelScope.launch {
            downloadRepository.startDownload(trackId, "", volumeId = volumeId).onFailure {
                Timber.e(it, "Failed to download track $trackId")
            }
        }
    }

    fun cancelTrackDownload(trackId: UUID) {
        val info = _uiState.value.trackDownloadInfos[trackId] ?: return
        viewModelScope.launch { downloadRepository.cancelDownload(info.id) }
    }

    private companion object {
        const val POPULAR_COUNT = 10
    }
}
