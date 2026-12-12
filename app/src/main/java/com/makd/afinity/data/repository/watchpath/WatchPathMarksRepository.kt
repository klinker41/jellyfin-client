package com.makd.afinity.data.repository.watchpath

import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.watchpath.WatchPathNode
import com.makd.afinity.data.repository.PreferencesRepository
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.operations.DisplayPreferenceApi
import org.jellyfin.sdk.model.api.DisplayPreferencesDto
import org.jellyfin.sdk.model.api.ScrollDirection
import org.jellyfin.sdk.model.api.SortOrder
import timber.log.Timber

class WatchPathMarksUnavailableException : Exception("Watch path marks can't be saved right now")

@Singleton
class WatchPathMarksRepository
@Inject
constructor(
    private val sessionManager: SessionManager,
    private val preferencesRepository: PreferencesRepository,
) {
    private val lock = Mutex()
    private val cache = ConcurrentHashMap<String, Set<String>>()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    fun clear() {
        cache.clear()
    }

    suspend fun marks(refresh: Boolean = false): Set<String> {
        val session = sessionManager.currentSession.value ?: return emptySet()
        val key = cacheKey(session.serverId, session.userId)
        val cached = cache[key]
        if (cached != null && !refresh) return cached
        if (preferencesRepository.getOfflineMode()) return cached.orEmpty()
        val api = sessionManager.getCurrentApiClient() ?: return cached.orEmpty()
        return try {
            read(api, session.userId).also { fresh ->
                cache[key] = fresh
                if (cached != null && fresh != cached) _changes.tryEmit(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to read watch path marks")
            cached.orEmpty()
        }
    }

    suspend fun setMarked(node: WatchPathNode, marked: Boolean): Result<Set<String>> {
        val session =
            sessionManager.currentSession.value
                ?: return Result.failure(WatchPathMarksUnavailableException())
        if (preferencesRepository.getOfflineMode()) {
            return Result.failure(WatchPathMarksUnavailableException())
        }
        val api =
            sessionManager.getCurrentApiClient()
                ?: return Result.failure(WatchPathMarksUnavailableException())
        val markKey = WatchPathRules.markKey(node)
        return lock.withLock {
            try {
                val current = read(api, session.userId)
                val next = if (marked) current + markKey else current - markKey
                if (next != current) write(api, session.userId, next)
                cache[cacheKey(session.serverId, session.userId)] = next
                _changes.tryEmit(Unit)
                Result.success(next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to save watch path mark $markKey")
                Result.failure(e)
            }
        }
    }

    private suspend fun read(api: ApiClient, userId: UUID): Set<String> =
        withContext(Dispatchers.IO) {
            DisplayPreferenceApi(api)
                .getDisplayPreferences(
                    displayPreferencesId = PREFERENCES_ID,
                    userId = userId,
                    client = CLIENT,
                )
                .content
                .customPrefs
                .filter { (key, value) -> value != null && WatchPathRules.isMarkKey(key) }
                .keys
        }

    private suspend fun write(api: ApiClient, userId: UUID, marks: Set<String>) {
        withContext(Dispatchers.IO) {
            DisplayPreferenceApi(api)
                .updateDisplayPreferences(
                    displayPreferencesId = PREFERENCES_ID,
                    userId = userId,
                    client = CLIENT,
                    data =
                        DisplayPreferencesDto(
                            id = PREFERENCES_ID,
                            rememberIndexing = false,
                            primaryImageHeight = 0,
                            primaryImageWidth = 0,
                            customPrefs = marks.associateWith { MARKED },
                            scrollDirection = ScrollDirection.HORIZONTAL,
                            showBackdrop = false,
                            rememberSorting = false,
                            sortOrder = SortOrder.ASCENDING,
                            showSidebar = false,
                            client = CLIENT,
                        ),
                )
        }
    }

    private fun cacheKey(serverId: String, userId: UUID) = "${serverId}_$userId"

    private companion object {
        const val PREFERENCES_ID = "afinity-watchpath-marks"
        const val CLIENT = "afinity"
        const val MARKED = "1"
    }
}
