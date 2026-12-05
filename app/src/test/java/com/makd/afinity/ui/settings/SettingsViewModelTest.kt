package com.makd.afinity.ui.settings

import android.content.Context
import app.cash.turbine.test
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.HomeRow
import com.makd.afinity.data.models.auth.QuickConnectAuthorization
import com.makd.afinity.data.models.common.CardSize
import com.makd.afinity.data.models.common.DetailLayout
import com.makd.afinity.data.models.common.DrawerLibrariesMode
import com.makd.afinity.data.models.common.EpisodeLayout
import com.makd.afinity.data.models.common.HeroStyle
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.media.AfinitySegmentType
import com.makd.afinity.data.models.player.SkipMode
import com.makd.afinity.data.models.server.ConnectionType
import com.makd.afinity.data.models.server.Server
import com.makd.afinity.data.models.user.User
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.auth.AuthRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.home.HomeLayoutPreferencesRepository
import com.makd.afinity.data.repository.server.ServerRepository
import com.makd.afinity.player.audiobookshelf.AudiobookPlayerSettings
import com.makd.afinity.player.audiobookshelf.AudiobookshelfPlayer
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import com.makd.afinity.util.NetworkConnectivityMonitor
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private class Harness {
        val userId = testUuid(1)
        val server =
            Server(
                id = "srv-1",
                name = "Home Jellyfin",
                address = "https://jf.example.com",
                version = "10.10.3",
            )
        val user = User(id = userId, name = "Alex", serverId = "srv-1", isAdmin = true)

        val currentUserFlow = MutableStateFlow<User?>(user)
        val currentServerFlow = MutableStateFlow<Server?>(server)
        val currentSessionFlow =
            MutableStateFlow<Session?>(
                Session("srv-1", userId, server.address, server = server, isAdmin = true),
            )
        val jellyfinDownloadsFlow = MutableStateFlow<List<DownloadInfo>>(emptyList())
        val hiddenRowsFlow = MutableStateFlow<Set<HomeRow>>(emptySet())
        val offlineModeFlow = MutableStateFlow(false)
        val networkAvailableFlow = MutableStateFlow(true)

        val context: Context =
            mockk(relaxed = true) {
                every { getString(any()) } returns "Error"
                every { getString(any(), any()) } returns "Formatted error"
            }
        val authRepository: AuthRepository =
            mockk(relaxed = true) { every { currentUser } returns currentUserFlow }
        val preferencesRepository: PreferencesRepository =
            mockk(relaxed = true) {
                every { getShowRatingsFlow() } returns MutableStateFlow(true)
                every { getOriginalImagesFlow() } returns MutableStateFlow(false)
                every { getThemeMusicEnabledFlow() } returns MutableStateFlow(false)
                every { getThemeMusicVolumeFlow() } returns MutableStateFlow(50)
                every { getThemeMusicOnMobileDataFlow() } returns MutableStateFlow(false)
                every { getCombineLibrarySectionsFlow() } returns MutableStateFlow(false)
                every { getHomeSortByDateAddedFlow() } returns MutableStateFlow(true)
                every { getMergeContinueWatchingNextUpFlow() } returns MutableStateFlow(false)
                every { getNextUpMaxDaysFlow() } returns MutableStateFlow(30)
                every { getNavigationDrawerEnabledFlow() } returns MutableStateFlow(false)
                every { getSideSheetEnabledFlow() } returns MutableStateFlow(true)
                every { getDrawerLibrariesModeFlow() } returns
                    MutableStateFlow(DrawerLibrariesMode.OFF)
                every { getEpisodeLayoutFlow() } returns MutableStateFlow(EpisodeLayout.HORIZONTAL)
                every { getDetailLayoutFlow() } returns MutableStateFlow(DetailLayout.MODERN)
                every { getCardSizeFlow() } returns MutableStateFlow(CardSize.SMALL)
                every { getHeroStyleFlow() } returns MutableStateFlow(HeroStyle.FULL_BLEED)
                every { getThemeModeFlow() } returns MutableStateFlow("DARK")
                every { getDynamicColorsFlow() } returns MutableStateFlow(true)
                every { getAutoPlayFlow() } returns MutableStateFlow(true)
                every { getSkipIntroModeFlow() } returns MutableStateFlow(SkipMode.BUTTON)
                every { getSkipOutroModeFlow() } returns MutableStateFlow(SkipMode.BUTTON)
                every { getSegmentSkipModeFlow(any()) } returns MutableStateFlow(SkipMode.DISABLED)
                every { getPipGestureEnabledFlow() } returns MutableStateFlow(false)
                every { getPipBackgroundPlayFlow() } returns MutableStateFlow(true)
                every { getOfflineModeFlow() } returns offlineModeFlow
            }
        val appDataRepository: AppDataRepository =
            mockk(relaxed = true) {
                every { userProfileImageUrl } returns
                    MutableStateFlow("https://jf.example.com/avatar")
            }
        val homeLayoutPreferencesRepository: HomeLayoutPreferencesRepository =
            mockk(relaxed = true) { every { hiddenRows } returns hiddenRowsFlow }
        val serverRepository: ServerRepository =
            object : ServerRepository by mockk(relaxed = true) {
                override val currentServer: StateFlow<Server?> = currentServerFlow

                override fun getBaseUrl(): String = server.address

                override fun getCurrentServer(): Server? = currentServerFlow.value
            }
        val sessionManager: SessionManager =
            mockk(relaxed = true) { every { currentSession } returns currentSessionFlow }
        val offlineModeManager: OfflineModeManager = mockk {
            every { connectionType } returns MutableStateFlow(ConnectionType.LOCAL)
            every { connectivity } returns MutableStateFlow(Connectivity.Online)
        }
        val networkConnectivityMonitor: NetworkConnectivityMonitor = mockk {
            every { isNetworkAvailable } returns networkAvailableFlow
        }
        val audiobookshelfPlayer: AudiobookshelfPlayer = mockk(relaxed = true)
        val downloadRepository: DownloadRepository =
            mockk(relaxed = true) {
                every { getCompletedDownloadsFlow() } returns jellyfinDownloadsFlow
            }
        val audiobookPlayerSettings: AudiobookPlayerSettings = mockk(relaxed = true)

        val viewModel =
            SettingsViewModel(
                context = context,
                authRepository = authRepository,
                preferencesRepository = preferencesRepository,
                appDataRepository = appDataRepository,
                homeLayoutPreferencesRepository = homeLayoutPreferencesRepository,
                serverRepository = serverRepository,
                sessionManager = sessionManager,
                offlineModeManager = offlineModeManager,
                networkConnectivityMonitor = networkConnectivityMonitor,
                audiobookshelfPlayer = audiobookshelfPlayer,
                audiobookPlayerSettings = audiobookPlayerSettings,
                downloadRepository = downloadRepository,
            )
    }

    @Test
    fun `effectiveOfflineMode, hidden row flags, and hasOfflineMedia reflect upstream flows`() =
        runTest {
            val harness = Harness()

            harness.viewModel.effectiveOfflineMode.test {
                assertFalse(awaitItem())
                harness.offlineModeFlow.value = true
                assertTrue(awaitItem())
                harness.offlineModeFlow.value = false
                assertFalse(awaitItem())
                harness.networkAvailableFlow.value = false
                assertTrue(awaitItem())
            }

            harness.viewModel.latestRowsVisible.test {
                assertTrue(awaitItem())
                harness.hiddenRowsFlow.value = setOf(HomeRow.LATEST_MOVIES, HomeRow.LATEST_TV)
                assertFalse(expectMostRecentItem())
            }

            harness.viewModel.hasOfflineMedia.test {
                assertFalse(awaitItem())
                harness.jellyfinDownloadsFlow.value = listOf(mockk(relaxed = true))
                assertTrue(expectMostRecentItem())
            }
        }

    @Test
    fun `logout clears app data, auth, and stops audiobook player`() = runTest {
        val harness = Harness()

        harness.viewModel.logout()
        advanceUntilIdle()

        coVerify { harness.appDataRepository.clearAllData() }
        coVerify { harness.authRepository.logout() }
        coVerify { harness.audiobookshelfPlayer.releaseAndAwaitFinalSave() }
    }

    @Test
    fun `authorizeQuickConnect and preference setters update state and persist`() = runTest {
        val harness = Harness()
        coEvery { harness.authRepository.authorizeQuickConnect("123456") } returns
            QuickConnectAuthorization.APPROVED

        harness.viewModel.authorizeQuickConnect("123456")
        harness.viewModel.setSkipIntroMode(SkipMode.AUTO_SKIP)
        harness.viewModel.setSegmentSkipMode(AfinitySegmentType.COMMERCIAL, SkipMode.BUTTON)
        harness.viewModel.setDetailLayout(DetailLayout.CLASSIC)
        harness.viewModel.setCardSize(CardSize.LARGE)
        advanceUntilIdle()

        assertTrue(harness.viewModel.uiState.value.quickConnectAuthSuccess)
        coVerify { harness.preferencesRepository.setSkipIntroMode(SkipMode.AUTO_SKIP) }
        coVerify {
            harness.preferencesRepository.setSegmentSkipMode(
                AfinitySegmentType.COMMERCIAL,
                SkipMode.BUTTON,
            )
        }
        coVerify { harness.preferencesRepository.setDetailLayout(DetailLayout.CLASSIC) }
        coVerify { harness.preferencesRepository.setCardSize(CardSize.LARGE) }
    }

    @Test
    fun `initial navigation state defaults match drawer, each library, side sheet, card size, and detail layout`() =
        runTest {
            val harness = Harness()
            every { harness.preferencesRepository.getNavigationDrawerEnabledFlow() } returns
                emptyFlow()
            every { harness.preferencesRepository.getDrawerLibrariesModeFlow() } returns emptyFlow()
            every { harness.preferencesRepository.getSideSheetEnabledFlow() } returns emptyFlow()
            every { harness.preferencesRepository.getCardSizeFlow() } returns emptyFlow()
            every { harness.preferencesRepository.getDetailLayoutFlow() } returns emptyFlow()

            val vm =
                SettingsViewModel(
                    context = harness.context,
                    authRepository = harness.authRepository,
                    preferencesRepository = harness.preferencesRepository,
                    appDataRepository = harness.appDataRepository,
                    homeLayoutPreferencesRepository = harness.homeLayoutPreferencesRepository,
                    serverRepository = harness.serverRepository,
                    sessionManager = harness.sessionManager,
                    offlineModeManager = harness.offlineModeManager,
                    networkConnectivityMonitor = harness.networkConnectivityMonitor,
                    audiobookshelfPlayer = harness.audiobookshelfPlayer,
                    audiobookPlayerSettings = harness.audiobookPlayerSettings,
                    downloadRepository = harness.downloadRepository,
                )

            assertTrue(vm.navigationDrawerEnabled.value)
            assertEquals(DrawerLibrariesMode.EACH, vm.drawerLibrariesMode.value)
            assertTrue(vm.sideSheetEnabled.value)
            assertEquals(CardSize.SMALL, vm.cardSize.value)
            assertEquals(DetailLayout.MODERN, vm.detailLayout.value)
        }
}
