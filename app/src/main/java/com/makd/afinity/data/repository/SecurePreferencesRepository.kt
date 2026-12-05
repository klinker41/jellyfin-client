package com.makd.afinity.data.repository

import java.util.UUID
import kotlinx.coroutines.flow.Flow

data class ServerUserToken(
    val serverId: String,
    val userId: UUID,
    val accessToken: String,
    val username: String,
    val serverUrl: String,
)

interface SecurePreferencesRepository {

    suspend fun saveAuthenticationData(
        accessToken: String,
        userId: UUID,
        serverId: String,
        serverUrl: String,
        username: String,
    )

    suspend fun getAccessToken(): String?

    suspend fun getSavedUserId(): String?

    suspend fun getSavedServerId(): String?

    suspend fun getSavedServerUrl(): String?

    suspend fun getSavedUsername(): String?

    suspend fun clearAuthenticationData()

    suspend fun hasValidAuthData(): Boolean

    suspend fun getSavedAuthSnapshot(): SavedAuthSnapshot

    fun getAuthenticationStateFlow(): Flow<Boolean>

    suspend fun saveServerUserToken(
        serverId: String,
        userId: UUID,
        accessToken: String,
        username: String,
        serverUrl: String,
    )

    suspend fun getServerUserToken(serverId: String, userId: UUID): String?

    suspend fun getLastUserIdForServer(serverId: String): UUID?

    suspend fun getAllServerUserTokens(): List<ServerUserToken>

    suspend fun clearServerUserToken(serverId: String, userId: UUID)

    suspend fun clearAllServerTokens(serverId: String)

    suspend fun saveDeviceId(deviceId: String)

    suspend fun getDeviceId(): String?

    suspend fun saveApiKey(key: String)

    suspend fun getApiKey(): String?

    suspend fun clearAllSecureData()

    suspend fun saveTmdbApiKey(serverId: String, userId: String, apiKey: String)

    suspend fun getTmdbApiKey(serverId: String, userId: String): String?

    suspend fun saveMdbListApiKey(serverId: String, userId: String, apiKey: String)

    suspend fun getMdbListApiKey(serverId: String, userId: String): String?

    suspend fun saveOmdbApiKey(serverId: String, userId: String, apiKey: String)

    suspend fun getOmdbApiKey(serverId: String, userId: String): String?

    suspend fun saveLastFmApiKey(serverId: String, userId: String, apiKey: String)

    suspend fun getLastFmApiKey(serverId: String, userId: String): String?

    fun getCachedJellyfinToken(): String?

    fun getCachedJellyfinServerUrl(): String?

    fun setCachedJellyfinAuth(accessToken: String, serverUrl: String) {}

    suspend fun saveActiveSession(serverId: String, userId: UUID, serverUrl: String)

    suspend fun clearActiveSession()
}
