package com.makd.afinity.ui.settings.servers

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.R
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.server.ConnectionType
import com.makd.afinity.data.models.server.Server
import com.makd.afinity.data.models.server.ServerAddress
import com.makd.afinity.data.models.server.ServerStorage
import com.makd.afinity.data.repository.DatabaseRepository
import com.makd.afinity.data.repository.JellyfinRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.SecurePreferencesRepository
import com.makd.afinity.data.repository.auth.AuthRepository
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.util.isLocalAddress
import com.makd.afinity.util.isTailscaleAddress
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Provider
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

data class ServerManagementState(
    val servers: List<ServerWithUserCount> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val serverToDelete: ServerWithUserCount? = null,
    val detailServer: ServerWithUserCount? = null,
    val detailStats: ServerDetailStats? = null,
    val detailStorage: ServerStorage? = null,
    val statsLoading: Boolean = false,
)

data class ServiceStatus(
    val tmdbConfigured: Boolean = false,
    val mdbListConfigured: Boolean = false,
    val omdbConfigured: Boolean = false,
    val lastFmConfigured: Boolean = false,
    val wikidataEnabled: Boolean = false,
    val subtitleDbEnabled: Boolean = false,
)

data class UserServiceInfo(
    val userId: String,
    val userName: String,
    val serviceStatus: ServiceStatus = ServiceStatus(),
)

data class JellyfinStats(
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val episodeCount: Int = 0,
    val boxsetCount: Int = 0,
    val albumCount: Int = 0,
    val songCount: Int = 0,
    val artistCount: Int = 0,
    val musicVideoCount: Int = 0,
    val bookCount: Int = 0,
    val trailerCount: Int = 0,
    val programCount: Int = 0,
    val itemCount: Int = 0,
)

data class ServerDetailStats(val jellyfinStats: JellyfinStats? = null)

data class ServerWithUserCount(
    val server: Server,
    val addresses: List<ServerAddress> = emptyList(),
    val userCount: Int,
    val currentUserId: String? = null,
    val currentUserServiceStatus: ServiceStatus = ServiceStatus(),
    val userServices: List<UserServiceInfo> = emptyList(),
    val addressType: ConnectionType = ConnectionType.REMOTE,
    val currentConnectionUrl: String = "",
    val currentConnectionType: ConnectionType = ConnectionType.REMOTE,
    val isActiveServer: Boolean = false,
)

@HiltViewModel
class ServerManagementViewModel
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val sessionManager: SessionManager,
    private val offlineModeManager: OfflineModeManager,
    private val databaseRepository: DatabaseRepository,
    private val securePreferencesRepository: SecurePreferencesRepository,
    private val preferencesRepository: PreferencesRepository,
    private val authRepository: AuthRepository,
    private val serverRepository: ServerRepository,
    private val jellyfinRepositoryProvider: Provider<JellyfinRepository>,
) : ViewModel() {

    private val _state = MutableStateFlow(ServerManagementState())
    val state: StateFlow<ServerManagementState> = _state.asStateFlow()

    val isAdmin: StateFlow<Boolean?> =
        sessionManager.currentSession
            .map { it?.isAdmin }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                sessionManager.currentSession.value?.isAdmin,
            )

    private var storageJob: Job? = null

    val isOffline: StateFlow<Boolean> =
        offlineModeManager.isOffline.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        loadServers()
        viewModelScope.launch {
            sessionManager.currentSession.drop(1).collect { _ -> reloadAndRefreshDetail() }
        }
    }

    fun loadServers() {
        viewModelScope.launch {
            try {
                _state.value = _state.value.copy(isLoading = true, error = null)
                loadServersInternal()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error loading servers")
                _state.value =
                    _state.value.copy(
                        error = e.message ?: context.getString(R.string.error_load_servers_failed),
                        isLoading = false,
                    )
            }
        }
    }

    private fun classifyAddress(address: String): ConnectionType {
        return when {
            isTailscaleAddress(address) -> ConnectionType.TAILSCALE
            isLocalAddress(address) -> ConnectionType.LOCAL
            else -> ConnectionType.REMOTE
        }
    }

    fun showDeleteConfirmation(serverWithUserCount: ServerWithUserCount) {
        _state.value = _state.value.copy(serverToDelete = serverWithUserCount)
    }

    fun hideDeleteConfirmation() {
        _state.value = _state.value.copy(serverToDelete = null)
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            try {
                _state.value =
                    _state.value.copy(isLoading = true, error = null, serverToDelete = null)

                val currentSession = sessionManager.currentSession.value
                if (currentSession?.serverId == serverId) {
                    _state.value =
                        _state.value.copy(
                            error = context.getString(R.string.error_delete_active_server),
                            isLoading = false,
                        )
                    return@launch
                }

                withContext(NonCancellable) {
                    securePreferencesRepository
                        .getAllServerUserTokens()
                        .filter { it.serverId == serverId }
                        .forEach { token ->
                            authRepository.revokeToken(serverId, token.userId).onFailure {
                                Timber.w(it, "Failed to revoke token for ${token.userId}")
                            }
                        }

                    databaseRepository.deleteServer(serverId)
                    databaseRepository.clearServerData(serverId)
                    securePreferencesRepository.clearAllServerTokens(serverId)
                }
                loadServers()

                Timber.d("Server deleted successfully: $serverId")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error deleting server")
                _state.value =
                    _state.value.copy(
                        error = e.message ?: context.getString(R.string.error_delete_server_failed),
                        isLoading = false,
                    )
            }
        }
    }

    fun deleteAddress(addressId: UUID) {
        viewModelScope.launch {
            try {
                databaseRepository.deleteServerAddress(addressId)
                reloadAndRefreshDetail()
                Timber.d("Server address deleted: $addressId")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error deleting server address")
                _state.value = _state.value.copy(error = e.message)
            }
        }
    }

    fun setPrimaryAddress(serverId: String, newPrimaryAddress: String) {
        viewModelScope.launch {
            try {
                val server = databaseRepository.getServer(serverId) ?: return@launch
                val oldPrimary = server.address
                if (oldPrimary != newPrimaryAddress) {
                    val oldExists = databaseRepository.getServerAddressByUrl(serverId, oldPrimary)
                    if (oldExists == null) {
                        databaseRepository.insertServerAddress(
                            ServerAddress(
                                id = UUID.randomUUID(),
                                serverId = serverId,
                                address = oldPrimary,
                            ),
                        )
                    }
                }
                databaseRepository.updateServer(server.copy(address = newPrimaryAddress))
                reloadAndRefreshDetail()
                Timber.d("Primary address updated for server $serverId: $newPrimaryAddress")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error setting primary address")
                _state.value = _state.value.copy(error = e.message)
            }
        }
    }

    fun showServerDetail(serverWithUserCount: ServerWithUserCount) {
        _state.value =
            _state.value.copy(
                detailServer = serverWithUserCount,
                detailStats = ServerDetailStats(),
                detailStorage = null,
                statsLoading = serverWithUserCount.isActiveServer,
            )
        storageJob?.cancel()
        if (serverWithUserCount.isActiveServer) {
            loadDetailStats(serverWithUserCount)
            loadDetailStorage(serverWithUserCount.server.id)
        }
    }

    fun hideServerDetail() {
        storageJob?.cancel()
        _state.value =
            _state.value.copy(detailServer = null, detailStats = null, detailStorage = null)
    }

    private fun loadDetailStorage(serverId: String) {
        storageJob = viewModelScope.launch {
            if (isAdmin.first { it != null } != true) return@launch
            jellyfinRepositoryProvider.get().getServerStorageFlow(serverId).collect { storage ->
                _state.value = _state.value.copy(detailStorage = storage)
            }
        }
    }

    private fun loadDetailStats(serverWithCount: ServerWithUserCount) {
        val serverId = serverWithCount.server.id

        viewModelScope.launch {
            try {
                val jellyfinRepository = jellyfinRepositoryProvider.get()
                jellyfinRepository.getLibraryStatsFlow(serverId).collect { freshJellyfinStats ->
                    val currentStats = _state.value.detailStats ?: ServerDetailStats()

                    _state.value =
                        _state.value.copy(
                            detailStats = currentStats.copy(jellyfinStats = freshJellyfinStats),
                            statsLoading = false,
                        )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error loading Jellyfin stats")
                _state.value = _state.value.copy(statsLoading = false)
            }
        }
    }

    private suspend fun reloadAndRefreshDetail() {
        val detailServerId = _state.value.detailServer?.server?.id
        loadServersInternal()
        if (detailServerId != null) {
            val updated = _state.value.servers.find { it.server.id == detailServerId }
            _state.value = _state.value.copy(detailServer = updated)
        }
    }

    private suspend fun loadServersInternal() {
        val currentSession = sessionManager.currentSession.value
        val currentBaseUrl = serverRepository.currentBaseUrl.value
        val servers = databaseRepository.getAllServers()
        val serversWithCounts = servers.map { server ->
            val users = databaseRepository.getUsersForServer(server.id)
            val addresses =
                databaseRepository.getServerAddresses(server.id).filter {
                    it.address != server.address
                }
            val isActive = currentSession?.serverId == server.id

            val currentUserId = currentSession?.userId?.toString()

            val userServicesList = users.map { user ->
                val userId = user.id.toString()
                val hasTmdb = securePreferencesRepository.getTmdbApiKey(server.id, userId) != null
                val hasMdbList =
                    securePreferencesRepository.getMdbListApiKey(server.id, userId) != null
                val hasOmdb = securePreferencesRepository.getOmdbApiKey(server.id, userId) != null
                val hasLastFm =
                    securePreferencesRepository.getLastFmApiKey(server.id, userId) != null
                val wikidataOn = preferencesRepository.getWikidataEnabled(server.id, userId)
                val subtitleDbOn = preferencesRepository.getSubtitleDbEnabled(server.id, userId)

                UserServiceInfo(
                    userId = userId,
                    userName = user.name,
                    serviceStatus =
                        ServiceStatus(
                            tmdbConfigured = hasTmdb,
                            mdbListConfigured = hasMdbList,
                            omdbConfigured = hasOmdb,
                            lastFmConfigured = hasLastFm,
                            wikidataEnabled = wikidataOn,
                            subtitleDbEnabled = subtitleDbOn,
                        ),
                )
            }

            val currentUserStatus =
                if (isActive && currentUserId != null) {
                    userServicesList.find { it.userId == currentUserId }?.serviceStatus
                        ?: ServiceStatus()
                } else {
                    ServiceStatus(
                        tmdbConfigured = userServicesList.any { it.serviceStatus.tmdbConfigured },
                        mdbListConfigured =
                            userServicesList.any { it.serviceStatus.mdbListConfigured },
                        omdbConfigured = userServicesList.any { it.serviceStatus.omdbConfigured },
                        lastFmConfigured =
                            userServicesList.any { it.serviceStatus.lastFmConfigured },
                        wikidataEnabled = userServicesList.any { it.serviceStatus.wikidataEnabled },
                        subtitleDbEnabled =
                            userServicesList.any { it.serviceStatus.subtitleDbEnabled },
                    )
                }
            val connectionUrl =
                if (isActive && currentBaseUrl.isNotBlank()) {
                    currentBaseUrl
                } else {
                    server.address
                }

            ServerWithUserCount(
                server = server,
                addresses = addresses,
                userCount = users.size,
                currentUserId = currentUserId,
                currentUserServiceStatus = currentUserStatus,
                userServices = userServicesList,
                addressType = classifyAddress(server.address),
                currentConnectionUrl = connectionUrl,
                currentConnectionType =
                    if (isActive) offlineModeManager.connectionType.value
                    else classifyAddress(connectionUrl),
                isActiveServer = isActive,
            )
        }

        _state.value = _state.value.copy(servers = serversWithCounts, isLoading = false)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }
}
