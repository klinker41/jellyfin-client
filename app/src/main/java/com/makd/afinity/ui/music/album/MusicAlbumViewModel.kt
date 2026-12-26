package com.makd.afinity.ui.music.album

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.AdminChangeKind
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.download.DownloadQuality
import com.makd.afinity.data.models.download.DownloadStatus
import com.makd.afinity.data.models.download.combinedSecondsLeft
import com.makd.afinity.data.models.download.expectedTotalBytes
import com.makd.afinity.data.models.download.hasEstimatedTotal
import com.makd.afinity.data.models.media.AfinityMusicVideo
import com.makd.afinity.data.models.media.UserDataPatch
import com.makd.afinity.data.models.music.AfinityAlbum
import com.makd.afinity.data.models.music.AfinityArtist
import com.makd.afinity.data.models.music.AfinityTrack
import com.makd.afinity.data.models.player.MusicQuality
import com.makd.afinity.data.podcasts.mergeLocalPodcastTrackAssets
import com.makd.afinity.data.podcasts.syncStorePodcastTracks
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.music.MusicRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.navigation.MusicAlbumKey
import com.makd.afinity.player.music.PodcastProgressTracker
import com.makd.afinity.ui.components.DownloadConfirm
import com.makd.afinity.ui.components.DownloadConfirmKind
import com.makd.afinity.util.NetworkConnectivityMonitor
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class MusicAlbumUiState(
    val album: AfinityAlbum? = null,
    val tracks: List<AfinityTrack> = emptyList(),
    val albumArtist: AfinityArtist? = null,
    val artistImageUrl: String? = null,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val albumDownloadInfo: DownloadInfo? = null,
    val trackDownloadInfos: Map<UUID, DownloadInfo> = emptyMap(),
    val moreFromArtist: List<AfinityAlbum> = emptyList(),
    val similarAlbums: List<AfinityAlbum> = emptyList(),
    val musicVideos: List<AfinityMusicVideo> = emptyList(),
    val hasInternet: Boolean = true,
    val isPodcast: Boolean = false,
)

@HiltViewModel(assistedFactory = MusicAlbumViewModel.Factory::class)
class MusicAlbumViewModel
@AssistedInject
constructor(
    private val musicRepository: MusicRepository,
    private val downloadRepository: DownloadRepository,
    private val adminChangeBroadcaster: AdminChangeBroadcaster,
    private val appDataRepository: AppDataRepository,
    private val downloadPermissions: DownloadPermissions,
    private val itemStore: ItemStore,
    private val offlineModeManager: OfflineModeManager,
    private val networkMonitor: NetworkConnectivityMonitor,
    private val mediaRepository: MediaRepository,
    private val podcastProgressTracker: PodcastProgressTracker,
    preferencesRepository: PreferencesRepository,
    @param:Assisted private val navKey: MusicAlbumKey,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(navKey: MusicAlbumKey): MusicAlbumViewModel
    }

    val albumId: UUID = UUID.fromString(navKey.albumId)

    val defaultMusicDownloadQuality: StateFlow<Int> =
        preferencesRepository
            .getMusicDownloadQualityFlow()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                MusicQuality.ORIGINAL_BITRATE,
            )

    val isDownloadAllowedByServer: StateFlow<Boolean> = downloadPermissions.isAllowedByServer

    val canDownloadOnNetwork: StateFlow<Boolean> = downloadPermissions.isAllowedOnNetwork

    private val _uiState =
        MutableStateFlow(MusicAlbumUiState(album = itemStore.getAs<AfinityAlbum>(albumId)))
    val uiState: StateFlow<MusicAlbumUiState> =
        itemStore.project(viewModelScope, _uiState) { state ->
            val album = state.album?.let { liveOwner(it) }
            val tracks = liveOwners(state.tracks)
            val moreFromArtist = liveOwners(state.moreFromArtist)
            val similarAlbums = liveOwners(state.similarAlbums)
            val musicVideos = live(state.musicVideos)
            if (
                album === state.album &&
                    tracks === state.tracks &&
                    moreFromArtist === state.moreFromArtist &&
                    similarAlbums === state.similarAlbums &&
                    musicVideos === state.musicVideos
            ) {
                state
            } else {
                state.copy(
                    album = album,
                    tracks = tracks,
                    moreFromArtist = moreFromArtist,
                    similarAlbums = similarAlbums,
                    musicVideos = musicVideos,
                )
            }
        }

    private var loadJob: Job? = null
    private var lastAllDownloads: List<DownloadInfo> = emptyList()

    init {
        load()
        observeDownloads()

        viewModelScope.launch {
            adminChangeBroadcaster.changes.collect { change ->
                if (change.kind == AdminChangeKind.DELETED) return@collect
                val state = _uiState.value
                val ownIds =
                    state.tracks.mapTo(mutableSetOf(albumId.toString())) { it.id.toString() }
                if (change.itemId in ownIds) load(showLoading = false)
            }
        }

        viewModelScope.launch {
            networkMonitor.isNetworkAvailable
                .filter { it }
                .drop(1)
                .collect { _uiState.update { it.copy(hasInternet = true) } }
        }
    }

    fun removeTrack(trackId: UUID): Int {
        _uiState.update { state ->
            state.copy(tracks = state.tracks.filterNot { it.id == trackId })
        }
        return _uiState.value.tracks.size
    }

    private fun synthesizeAlbumFromTracks(tracks: List<AfinityTrack>): AfinityAlbum? {
        val first = tracks.firstOrNull() ?: return null
        return AfinityAlbum(
            id = albumId,
            name = first.album.orEmpty(),
            artist = first.artist,
            artistId = first.artistId,
            artists = first.artists,
            productionYear = first.productionYear,
            songCount = tracks.size,
            runtimeTicks = tracks.sumOf { it.runtimeTicks },
            images = first.images,
            genres = emptyList(),
            overview = null,
            favorite = false,
            played = false,
            playCount = null,
        )
    }

    private fun mergeLocalAlbumAssets(
        online: AfinityAlbum?,
        cached: AfinityAlbum?,
    ): AfinityAlbum? {
        if (online == null) return cached
        val localCover = cached?.images?.primary?.takeIf { it.scheme == "file" } ?: return online
        return online.copy(images = online.images.copy(primary = localCover))
    }

    private fun mergeLocalTracksAssets(
        online: List<AfinityTrack>,
        cachedById: Map<UUID, AfinityTrack>,
    ): List<AfinityTrack> {
        if (cachedById.isEmpty()) return online
        return online.map { track ->
            val cached = cachedById[track.id] ?: return@map track
            mergeLocalPodcastTrackAssets(track, cached)
        }
    }

    private fun load(showLoading: Boolean = true) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val cachedAlbumDeferred = async {
                musicRepository.getCachedAlbumById(albumId)
                    ?: itemStore.getAs<AfinityAlbum>(albumId)
            }
            val cachedTracksDeferred = async { musicRepository.getCachedAlbumTracks(albumId) }
            val cachedIsPodcastDeferred = async {
                podcastProgressTracker.isPodcastAlbumCached(albumId)
            }
            val cachedAlbum = cachedAlbumDeferred.await()
            val cachedTracks = cachedTracksDeferred.await()
            val cachedIsPodcast = cachedIsPodcastDeferred.await()
            val initialAlbum = cachedAlbum ?: synthesizeAlbumFromTracks(cachedTracks)
            val cachedArtistImage =
                initialAlbum?.artistId?.let { musicRepository.getCachedArtistImageUrl(it) }
            val hasLocal = cachedTracks.isNotEmpty()

            if (hasLocal) {
                itemStore.putCached(cachedTracks)
                _uiState.update {
                    it.copy(
                        album = initialAlbum,
                        tracks = cachedTracks,
                        artistImageUrl = cachedArtistImage ?: it.artistImageUrl,
                        isLoading = false,
                        loadFailed = false,
                        isPodcast = cachedIsPodcast,
                    )
                }
                updateDownloadState(lastAllDownloads)
            } else if (showLoading) {
                _uiState.update { it.copy(isLoading = true, loadFailed = false) }
            }

            if (offlineModeManager.isCurrentlyOffline()) {
                _uiState.update { it.copy(isLoading = false, hasInternet = false) }
                initialAlbum?.let { loadRelatedSections(it) }
                return@launch
            }

            try {
                coroutineScope {
                    val albumDeferred = async { musicRepository.getAlbumByIdResult(albumId) }
                    val tracksDeferred = async { musicRepository.getAlbumTracks(albumId) }
                    val isPodcastDeferred = async { podcastProgressTracker.isPodcastAlbum(albumId) }
                    val albumResult = albumDeferred.await()
                    if (albumResult.isFailure && !showLoading && _uiState.value.album != null) {
                        return@coroutineScope
                    }
                    val album = albumResult.getOrNull()
                    val artistDeferred = async {
                        album?.artistId?.let {
                            musicRepository.getArtistsByIds(listOf(it)).firstOrNull()
                        }
                    }
                    val tracks = tracksDeferred.await()
                    val isPodcast = isPodcastDeferred.await()
                    val albumArtist = artistDeferred.await()
                    val artistImageUrl = albumArtist?.images?.primary?.toString()
                    val hasInternet = offlineModeManager.isInternetAvailable()
                    val mergedAlbum = mergeLocalAlbumAssets(album, cachedAlbum)
                    val mergedTracks =
                        mergeLocalTracksAssets(tracks, cachedTracks.associateBy { it.id })
                    val resolvedAlbum = mergedAlbum ?: initialAlbum
                    val resolvedTracks = mergedTracks.ifEmpty { cachedTracks }
                    syncStorePodcastTracks(itemStore, mergedTracks)
                    _uiState.update {
                        it.copy(
                            album = resolvedAlbum,
                            tracks = resolvedTracks,
                            albumArtist = albumArtist ?: it.albumArtist,
                            artistImageUrl =
                                artistImageUrl ?: cachedArtistImage ?: it.artistImageUrl,
                            isLoading = false,
                            loadFailed = albumResult.isFailure && !hasLocal,
                            hasInternet = hasInternet,
                            isPodcast = isPodcast || cachedIsPodcast,
                        )
                    }
                    updateDownloadState(lastAllDownloads)
                    resolvedAlbum?.let { loadRelatedSections(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (hasLocal) {
                    Timber.d(e, "Background refresh failed for downloaded album $albumId")
                    return@launch
                }
                Timber.e(e, "Failed to load album $albumId")
                _uiState.update {
                    it.copy(
                        album = if (it.tracks.isEmpty()) null else it.album,
                        isLoading = false,
                        loadFailed = true,
                    )
                }
            }
        }
    }

    private fun loadRelatedSections(album: AfinityAlbum) {
        val artistId = album.artistId

        if (artistId != null) {
            viewModelScope.launch {
                runCatching {
                    musicRepository.getArtistAlbums(
                        artistId = artistId,
                        excludeAlbumId = album.id,
                    )
                }
                    .onSuccess { albums ->
                        if (albums.isNotEmpty()) {
                            _uiState.update { it.copy(moreFromArtist = albums) }
                        }
                    }
                    .onFailure { Timber.e(it, "Failed to load more albums from artist $artistId") }
            }

            viewModelScope.launch {
                if (offlineModeManager.isCurrentlyOffline()) return@launch
                val videos =
                    mediaRepository.getMusicVideos(artistIds = listOf(artistId)).filter { video ->
                        video.albumId == album.id ||
                            video.album?.trim().equals(album.name.trim(), ignoreCase = true)
                    }
                if (videos.isNotEmpty()) _uiState.update { it.copy(musicVideos = videos) }
            }
        }

        viewModelScope.launch {
            runCatching {
                musicRepository.getSimilarAlbums(
                    itemId = album.id,
                    limit = 12,
                    excludeArtistId = artistId,
                )
            }
                .onSuccess { albums ->
                    if (albums.isNotEmpty()) {
                        _uiState.update { it.copy(similarAlbums = albums) }
                    }
                }
                .onFailure { Timber.e(it, "Failed to load similar albums for ${album.id}") }
        }
    }

    fun toggleFavorite() {
        val album = uiState.value.album ?: return
        val newFavorite = !album.favorite
        itemStore.applyPatch(album.id, UserDataPatch(favorite = newFavorite))
        viewModelScope.launch {
            runCatching { musicRepository.setFavorite(album.id, newFavorite) }
                .onSuccess {
                    appDataRepository.updateAlbumFavoriteStatus(album, newFavorite)
                    adminChangeBroadcaster.notifyItemChanged(album.id.toString())
                }
                .onFailure {
                    itemStore.applyPatch(album.id, UserDataPatch(favorite = album.favorite))
                }
        }
    }

    fun toggleTrackFavorite(trackId: UUID) {
        val track = uiState.value.tracks.find { it.id == trackId } ?: return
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

    private fun observeDownloads() {
        viewModelScope.launch {
            downloadRepository.getAllDownloadsFlow().collect { allDownloads ->
                lastAllDownloads = allDownloads
                updateDownloadState(allDownloads)
            }
        }
    }

    private fun updateDownloadState(allDownloads: List<DownloadInfo>) {
        val albumTracks = allDownloads.filter { it.seriesId == albumId.toString() }
        val totalTracks = _uiState.value.tracks.size
        val albumInfo = aggregateAlbumDownloadInfo(albumTracks, totalTracks)
        val trackMap = allDownloads.filter { it.itemType == "Audio" }.associateBy { it.itemId }
        _uiState.update { it.copy(albumDownloadInfo = albumInfo, trackDownloadInfos = trackMap) }
    }

    private fun aggregateAlbumDownloadInfo(
        downloads: List<DownloadInfo>,
        totalTracks: Int,
    ): DownloadInfo? {
        if (downloads.isEmpty()) return null
        val hasActive = downloads.any {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
        val allComplete = downloads.all { it.status == DownloadStatus.COMPLETED }
        if (!hasActive && !(allComplete && totalTracks > 0 && downloads.size >= totalTracks))
            return null
        val status =
            when {
                downloads.any { it.status == DownloadStatus.DOWNLOADING } ->
                    DownloadStatus.DOWNLOADING
                downloads.any { it.status == DownloadStatus.QUEUED } -> DownloadStatus.QUEUED
                downloads.all { it.status == DownloadStatus.COMPLETED } -> DownloadStatus.COMPLETED
                downloads.any { it.status == DownloadStatus.FAILED } -> DownloadStatus.FAILED
                else -> DownloadStatus.PAUSED
            }
        val first = downloads.first()
        return DownloadInfo(
            id = albumId,
            itemId = albumId,
            itemName = first.seriesName ?: first.itemName,
            itemType = "Album",
            sourceId = "",
            sourceName = "",
            status = status,
            progress = downloads.map { it.progress }.average().toFloat(),
            bytesDownloaded = downloads.sumOf { it.bytesDownloaded },
            totalBytes = downloads.expectedTotalBytes(),
            filePath = null,
            error = null,
            createdAt = downloads.minOf { it.createdAt },
            updatedAt = downloads.maxOf { it.updatedAt },
            serverId = first.serverId,
            userId = first.userId,
            isTotalEstimated = downloads.hasEstimatedTotal(),
            secondsLeft = downloads.combinedSecondsLeft(),
        )
    }

    fun downloadAlbum(quality: DownloadQuality? = null, volumeId: String? = null) {
        viewModelScope.launch {
            downloadRepository
                .startAlbumDownload(albumId, volumeId = volumeId, quality = quality)
                .onFailure { Timber.e(it, "Failed to start album download") }
        }
    }

    private fun albumDownloadTargets(deleteCompleted: Boolean): List<DownloadInfo> =
        _uiState.value.trackDownloadInfos.values
            .filter { it.seriesId == albumId.toString() }
            .filter { (it.status == DownloadStatus.COMPLETED) == deleteCompleted }

    fun albumDownloadConfirm(): DownloadConfirm? {
        val isDelete = _uiState.value.albumDownloadInfo?.status == DownloadStatus.COMPLETED
        val targets = albumDownloadTargets(isDelete)
        if (targets.isEmpty()) return null
        return DownloadConfirm(
            kind = if (isDelete) DownloadConfirmKind.DELETE else DownloadConfirmKind.CANCEL,
            title = _uiState.value.album?.name.orEmpty(),
            count = targets.size,
            bytes = targets.sumOf { it.totalBytes },
        )
    }

    fun cancelAlbumDownload(deleteCompleted: Boolean) {
        viewModelScope.launch {
            albumDownloadTargets(deleteCompleted).forEach {
                downloadRepository.cancelDownload(it.id)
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

    fun refresh() = load()
}
