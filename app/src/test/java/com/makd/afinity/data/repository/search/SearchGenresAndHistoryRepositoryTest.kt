package com.makd.afinity.data.repository.search

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.GenreCount
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.repository.home.HomeCacheRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.util.UUID
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchGenresAndHistoryRepositoryTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private class FakePreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        override val data: Flow<Preferences> = state

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            val copy: MutablePreferences = mutablePreferencesOf()
            state.value.asMap().forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST")
                copy[key as Preferences.Key<Any>] = value
            }
            val updated = transform(copy)
            state.value = updated
            return updated
        }
    }

    private fun testSession(server: String = "srv1", user: String = "usr1") =
        Session(
            serverId = server,
            userId = UUID.nameUUIDFromBytes(user.toByteArray()),
            serverUrl = "https://example.com",
        )

    @Test
    fun `search genres repository merges spellings aggregates counts and persists`() = runTest {
        val storage = mutableMapOf<String, String>()
        val homeCache: HomeCacheRepository = mockk {
            coEvery { getRaw(any()) } answers { storage[firstArg()] }
            coEvery { putRaw(any(), any()) } answers { storage[firstArg()] = secondArg() }
        }
        val sessionFlow = MutableStateFlow<Session?>(testSession())
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val moviesLib =
            testCollection(id = testUuid(1), name = "Movies", type = CollectionType.Movies)
        val showsLib =
            testCollection(id = testUuid(2), name = "Shows", type = CollectionType.TvShows)
        val mediaRepository: MediaRepository = mockk {
            coEvery { getGenreCountsResult(moviesLib.id, any(), listOf("MOVIE")) } returns
                Result.success(
                    listOf(
                        GenreCount("Sci-Fi", 5),
                        GenreCount("Sci Fi", 7),
                        GenreCount("Drama", 3),
                    ),
                )
            coEvery { getGenreCountsResult(showsLib.id, any(), listOf("SERIES")) } returns
                Result.success(
                    listOf(
                        GenreCount("Sci Fi", 4),
                        GenreCount("Comedy", 9),
                    ),
                )
        }

        val repo = SearchGenresRepository(sessionManager, mediaRepository, homeCache)
        repo.refreshLibraries(listOf(moviesLib, showsLib), 1.hours)

        assertEquals(
            listOf(
                GenreCount("Sci Fi", 11),
                GenreCount("Comedy", 9),
                GenreCount("Drama", 3),
            ),
            repo.genres(
                listOf(moviesLib, showsLib),
                setOf(SearchGenreKind.MOVIES, SearchGenreKind.SHOWS),
            ),
        )

        val restored = SearchGenresRepository(sessionManager, mockk(), homeCache)
        restored.restore()
        assertEquals(
            listOf(GenreCount("Comedy", 9), GenreCount("Sci Fi", 4)),
            restored.genres(listOf(showsLib), setOf(SearchGenreKind.SHOWS)),
        )
    }

    @Test
    fun `search history trims deduplicates caps at eight removes and clears`() = runTest {
        val dataStore = FakePreferencesDataStore()
        val sessionFlow = MutableStateFlow<Session?>(testSession())
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val scope = TestScope(mainDispatcherRule.testDispatcher)
        val repo = SearchHistoryRepository(dataStore, sessionManager, scope.backgroundScope)

        repo.add(" a ")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repo.recentSearches.value)

        listOf(
                "One",
                "Two",
                "Three",
                "Four",
                "Five",
                "Six",
                "Seven",
                "Eight",
                "Nine",
                "  two  ",
            )
            .forEach { query ->
                repo.add(query)
                advanceUntilIdle()
            }

        assertEquals(
            listOf("two", "Nine", "Eight", "Seven", "Six", "Five", "Four", "Three"),
            repo.recentSearches.value,
        )

        repo.remove("EIGHT")
        advanceUntilIdle()
        assertEquals(
            listOf("two", "Nine", "Seven", "Six", "Five", "Four", "Three"),
            repo.recentSearches.value,
        )

        repo.clear()
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repo.recentSearches.value)
    }
}
