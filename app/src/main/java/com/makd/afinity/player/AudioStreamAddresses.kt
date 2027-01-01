package com.makd.afinity.player

import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@UnstableApi
@Singleton
class AudioStreamAddresses
@Inject
constructor(
    private val sessionManager: SessionManager,
    private val serverRepository: ServerRepository,
    @ApplicationScope scope: CoroutineScope,
) : ResolvingDataSource.Resolver {

    private val jellyfin = KnownAddresses()

    init {
        scope.launch {
            sessionManager.currentSession.filterNotNull().collect {
                jellyfin.remember("${it.serverId}/${it.userId}", it.serverUrl)
            }
        }
    }

    val jellyfinServerUrls: Set<String>
        get() = jellyfin.known + setOfNotNull(sessionManager.currentSession.value?.serverUrl)

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val url = dataSpec.uri.toString()
        val match = match(url) ?: return dataSpec
        val current = jellyfin.current ?: return dataSpec
        if (current == match) return dataSpec
        return dataSpec.withUri((current + url.substring(match.length)).toUri())
    }

    suspend fun isServerAnswering(url: String): Boolean {
        match(url) ?: return false
        val current = jellyfin.current ?: return false
        return serverRepository.pingServer(current, PING_TIMEOUT_MS)
    }

    private fun match(url: String): String? =
        jellyfin.known.filter { url.startsWith("$it/") }.maxByOrNull { it.length }

    private class KnownAddresses {
        private var owner: String? = null

        @Volatile
        var known: Set<String> = emptySet()
            private set

        @Volatile
        var current: String? = null
            private set

        fun remember(owner: String, address: String) {
            val trimmed = address.trimEnd('/')
            if (trimmed.isEmpty()) return
            known = if (owner == this.owner) known + trimmed else setOf(trimmed)
            current = trimmed
            this.owner = owner
        }
    }

    private companion object {
        const val PING_TIMEOUT_MS = 2_000L
    }
}
