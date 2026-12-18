package com.makd.afinity.data.image

import android.content.Context
import com.makd.afinity.data.database.dao.ServerDao
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import timber.log.Timber

@Singleton
class ImageUrlResolver
@Inject
constructor(
    @ApplicationContext context: Context,
    @ApplicationScope scope: CoroutineScope,
    private val sessionManager: SessionManager,
    private val serverDao: ServerDao,
) {
    private val jellyfinAddresses = ConcurrentHashMap<String, String>()
    private val lastKnown = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        scope.launch { seedLastKnownJellyfinAddresses() }
    }

    fun resolveNow(value: String?): String? {
        if (value == null) return null
        val target = ImageRef.parse(value) ?: return value
        val base =
            when (target) {
                is ImageRef.Target.Jellyfin -> knownJellyfinAddress(target.serverId)
                is ImageRef.Target.Audiobookshelf,
                is ImageRef.Target.SeerrProxy,
                is ImageRef.Target.SeerrServer -> null
            } ?: return null
        return ImageRef.join(base, target.pathAndQuery)
    }

    suspend fun resolve(value: String?): String? {
        if (value == null) return null
        val target = ImageRef.parse(value) ?: return value
        val base =
            when (target) {
                is ImageRef.Target.Jellyfin ->
                    knownJellyfinAddress(target.serverId) ?: storedJellyfinAddress(target.serverId)
                is ImageRef.Target.Audiobookshelf,
                is ImageRef.Target.SeerrProxy,
                is ImageRef.Target.SeerrServer -> null
            } ?: return null
        return ImageRef.join(base, target.pathAndQuery)
    }

    private fun knownJellyfinAddress(serverId: String): String? =
        activeJellyfinAddress(serverId)
            ?: jellyfinAddresses[serverId]
            ?: lastKnown.getString(JELLYFIN_KEY + serverId, null)

    private fun activeJellyfinAddress(serverId: String): String? =
        sessionManager.currentSession.value
            ?.takeIf { it.serverId == serverId }
            ?.serverUrl
            ?.takeIf { it.isNotBlank() }
            ?.also { remember(jellyfinAddresses, JELLYFIN_KEY, serverId, it) }

    private fun remember(
        addresses: ConcurrentHashMap<String, String>,
        prefix: String,
        id: String,
        address: String,
    ) {
        if (addresses.put(id, address) == address) return
        synchronized(lastKnown) {
            if (lastKnown.getString(prefix + id, null) != address) {
                lastKnown.edit().putString(prefix + id, address).apply()
            }
        }
    }

    private suspend fun seedLastKnownJellyfinAddresses() {
        try {
            val servers = serverDao.getAllServers().filter { it.address.isNotBlank() }
            synchronized(lastKnown) {
                val missing = servers.filterNot { lastKnown.contains(JELLYFIN_KEY + it.id) }
                if (missing.isEmpty()) return
                val editor = lastKnown.edit()
                missing.forEach { editor.putString(JELLYFIN_KEY + it.id, it.address) }
                editor.apply()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Could not seed image addresses")
        }
    }

    private suspend fun storedJellyfinAddress(serverId: String): String? =
        try {
            serverDao.getServer(serverId)?.address?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "No stored address for server $serverId")
            null
        }

    private companion object {
        const val PREFS_NAME = "image_ref_addresses"
        const val JELLYFIN_KEY = "jellyfin:"
    }
}
