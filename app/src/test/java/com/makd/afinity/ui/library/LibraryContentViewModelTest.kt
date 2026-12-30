package com.makd.afinity.ui.library

import android.content.Context
import com.makd.afinity.data.manager.AdminChange
import com.makd.afinity.data.manager.AdminChangeBroadcaster
import com.makd.afinity.data.manager.DeviceFeatures
import com.makd.afinity.data.manager.DownloadPermissions
import com.makd.afinity.data.manager.ItemDeletedEvent
import com.makd.afinity.data.manager.LibraryContentChangeEvent
import com.makd.afinity.data.manager.MediaChangeManager
import com.makd.afinity.data.models.common.CollectionType
import com.makd.afinity.data.models.common.SortBy
import com.makd.afinity.data.models.media.LibraryFilterOptions
import com.makd.afinity.data.models.media.LibraryFilters
import com.makd.afinity.data.models.user.AfinityUserDataDto
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.userdata.UserDataRepository
import com.makd.afinity.data.store.ItemStore
import com.makd.afinity.navigation.LibraryContentKey
import com.makd.afinity.navigation.LibraryContentSource
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testCollection
import com.makd.afinity.testutil.TestMediaFixtures.testEpisode
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.ui.item.delegates.ItemUserDataDelegate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryContentViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private class Harness(
        navKey: LibraryContentSource,
        libraries: List<com.makd.afinity.data.models.media.AfinityCollection> = emptyList(),
    ) {
        val isInitialLoadedFlow = MutableStateFlow(false)
        val userProfileUrlFlow = MutableStateFlow<String?>(null)
        val userNameFlow = MutableStateFlow<String?>("Alex")
        val lastResyncAtFlow = MutableStateFlow(0L)
        val userDataOverlayFlow = MutableStateFlow<Map<UUID, AfinityUserDataDto>>(emptyMap())
        val adminChangesFlow = MutableSharedFlow<AdminChange>(extraBufferCapacity = 4)
        val itemDeletedFlow = MutableSharedFlow<ItemDeletedEvent>(extraBufferCapacity = 4)
        val itemsRemovedFlow = MutableSharedFlow<List<String>>(extraBufferCapacity = 4)
        val itemsAddedFlow = MutableSharedFlow<List<String>>(extraBufferCapacity = 4)
        val libraryChangesFlow =
            MutableSharedFlow<LibraryContentChangeEvent>(extraBufferCapacity = 4)
        val libraryMetadataChangesFlow =
            MutableSharedFlow<LibraryContentChangeEvent>(extraBufferCapacity = 4)
        val mediaChangesFlow =
            MutableSharedFlow<com.makd.afinity.data.manager.MediaChangeEvent>(
                extraBufferCapacity = 4,
            )

        val storedPrefs = mutableMapOf<String, String?>()
        val itemStore = ItemStore()

        val context: Context =
            mockk(relaxed = true) { every { getString(any()) } returns "Content unavailable" }
        val mediaRepository: MediaRepository =
            mockk(relaxed = true) {
                every { this@mockk.libraries } returns MutableStateFlow(libraries)
                coEvery { getLibraries() } returns libraries
                coEvery {
                    getItemsPaging(
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                    )
                } returns emptyFlow()
                coEvery { getFilterOptions(any(), any(), any()) } returns
                    LibraryFilterOptions(genres = listOf("Sci-Fi"), years = listOf(2024))
            }
        val appDataRepository: AppDataRepository =
            mockk(relaxed = true) {
                every { isInitialDataLoaded } returns isInitialLoadedFlow
                every { userProfileImageUrl } returns userProfileUrlFlow
                every { userName } returns userNameFlow
                every { lastResyncAt } returns lastResyncAtFlow
                every { userDataOverlay } returns userDataOverlayFlow
            }
        val adminChangeBroadcaster: AdminChangeBroadcaster = mockk {
            every { changes } returns adminChangesFlow
            every { itemDeleted } returns itemDeletedFlow
        }
        val mediaChangeManager: MediaChangeManager = mockk {
            every { itemsRemoved } returns itemsRemovedFlow
            every { itemsAdded } returns itemsAddedFlow
            every { libraryContentChanges } returns libraryChangesFlow
            every { libraryMetadataChanges } returns libraryMetadataChangesFlow
            every { mediaChanges } returns mediaChangesFlow
        }
        val preferencesRepository: PreferencesRepository =
            mockk(relaxed = true) {
                coEvery { getStringPreference(any()) } answers { storedPrefs[firstArg()] }
                coEvery { setStringPreference(any(), any()) } answers
                    {
                        storedPrefs[firstArg()] = secondArg()
                    }
            }
        val downloadRepository: DownloadRepository =
            mockk(relaxed = true) { coEvery { getDownloadByItemId(any()) } returns null }
        val userDataRepository: UserDataRepository = mockk(relaxed = true)
        val itemUserDataDelegate: ItemUserDataDelegate = mockk(relaxed = true)
        val downloadPermissions: DownloadPermissions = mockk {
            every { isAllowedByServer } returns MutableStateFlow(true)
            every { isAllowedOnNetwork } returns MutableStateFlow(true)
        }

        val selectionController: LibrarySelectionController = mockk(relaxed = true)
        val selectionFactory =
            object : LibrarySelectionController.Factory {
                override fun create(
                    scope: kotlinx.coroutines.CoroutineScope,
                ): LibrarySelectionController = selectionController
            }

        val viewModel =
            LibraryContentViewModel(
                context = context,
                mediaRepository = mediaRepository,
                appDataRepository = appDataRepository,
                adminChangeBroadcaster = adminChangeBroadcaster,
                mediaChangeManager = mediaChangeManager,
                preferencesRepository = preferencesRepository,
                downloadRepository = downloadRepository,
                userDataRepository = userDataRepository,
                itemUserDataDelegate = itemUserDataDelegate,
                downloadPermissions = downloadPermissions,
                deviceFeatures = DeviceFeatures(context),
                itemStore = itemStore,
                selectionFactory = selectionFactory,
                navKey = navKey,
            )
    }

    @Test
    fun `loads library content and persists sort and filter updates`() = runTest {
        val libId = testUuid(10)
        val harness =
            Harness(
                navKey =
                    LibraryContentKey(
                        libraryId = libId.toString(),
                        libraryName = "Sci-Fi/Films",
                    ),
                libraries =
                    listOf(
                        testCollection(id = libId, name = "Movies", type = CollectionType.Movies),
                    ),
            )

        assertEquals("Sci-Fi/Films", harness.viewModel.uiState.value.libraryName)

        harness.isInitialLoadedFlow.value = true
        advanceUntilIdle()

        assertEquals(CollectionType.Movies, harness.viewModel.uiState.value.libraryType)
        assertFalse(harness.viewModel.uiState.value.isLoading)

        val newFilters = LibraryFilters(played = true, genres = setOf("Sci-Fi"))
        harness.viewModel.updateFilters(newFilters)
        harness.viewModel.updateSort(SortBy.RELEASE_DATE, descending = true)
        advanceUntilIdle()

        assertEquals(newFilters, harness.viewModel.uiState.value.currentFilters)
        assertEquals(SortBy.RELEASE_DATE, harness.viewModel.uiState.value.currentSortBy)
        assertTrue(harness.viewModel.uiState.value.currentSortDescending)
        assertTrue(harness.storedPrefs.containsKey("library_filters_$libId"))
        assertTrue(harness.storedPrefs.containsKey("library_sort_$libId"))
    }

    @Test
    fun `alphabet scroll toggles and filter options load once`() = runTest {
        val libId = testUuid(12)
        val harness =
            Harness(
                navKey = LibraryContentKey(libraryId = libId.toString(), libraryName = "Movies"),
                libraries =
                    listOf(
                        testCollection(id = libId, name = "Movies", type = CollectionType.Movies),
                    ),
            )
        harness.isInitialLoadedFlow.value = true
        advanceUntilIdle()

        harness.viewModel.ensureFilterOptionsLoaded()
        advanceUntilIdle()
        assertEquals(listOf("Sci-Fi"), harness.viewModel.uiState.value.filterOptions.genres)

        harness.viewModel.ensureFilterOptionsLoaded()
        advanceUntilIdle()
        coVerify(exactly = 1) { harness.mediaRepository.getFilterOptions(any(), any(), any()) }

        harness.viewModel.scrollToLetter("#")
        advanceUntilIdle()
        assertEquals("#", harness.viewModel.uiState.value.selectedLetter)

        harness.viewModel.scrollToLetter("#")
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.selectedLetter)

        harness.viewModel.selectEpisode(testEpisode())
        advanceUntilIdle()
        assertEquals(testEpisode().id, harness.viewModel.selectedEpisode.value?.id)
        harness.viewModel.clearSelectedEpisode()
        assertNull(harness.viewModel.selectedEpisode.value)
    }
}
