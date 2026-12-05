package com.makd.afinity.ui.settings

import android.content.Context
import app.cash.turbine.test
import com.makd.afinity.data.history.PlayHistoryRecorder
import com.makd.afinity.data.history.sync.PlayHistorySync
import com.makd.afinity.data.manager.Connectivity
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.auth.QuickConnectAuthorization
import com.makd.afinity.data.models.download.DownloadInfo
import com.makd.afinity.data.models.server.ConnectionType
import com.makd.afinity.data.models.server.Server
import com.makd.afinity.data.models.user.User
import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.data.repository.PreferencesRepository
import com.makd.afinity.data.repository.auth.AuthRepository
import com.makd.afinity.data.repository.download.DownloadRepository
import com.makd.afinity.data.repository.server.ServerRepository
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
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
                every { getOfflineModeFlow() } returns offlineModeFlow
            }
        val appDataRepository: AppDataRepository =
            mockk(relaxed = true) {
                every { userProfileImageUrl } returns
                    MutableStateFlow("https://jf.example.com/avatar")
            }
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
        val playHistoryRecorder: PlayHistoryRecorder = mockk(relaxed = true)
        val playHistorySync: PlayHistorySync = mockk(relaxed = true)

        val viewModel =
            SettingsViewModel(
                context = context,
                authRepository = authRepository,
                preferencesRepository = preferencesRepository,
                appDataRepository = appDataRepository,
                serverRepository = serverRepository,
                sessionManager = sessionManager,
                offlineModeManager = offlineModeManager,
                networkConnectivityMonitor = networkConnectivityMonitor,
                audiobookshelfPlayer = audiobookshelfPlayer,
                downloadRepository = downloadRepository,
                playHistoryRecorder = playHistoryRecorder,
                playHistorySync = playHistorySync,
            )
    }

    @Test
    fun `effectiveOfflineMode and hasOfflineMedia reflect upstream flows`() = runTest {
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
        harness.viewModel.setPreferredAudioLanguage("jpn")
        harness.viewModel.setAllowHdrPassthrough(false)
        harness.viewModel.setCastMaxBitrate(20_000_000)
        harness.viewModel.setBufferSizeMb(128)
        advanceUntilIdle()

        assertTrue(harness.viewModel.uiState.value.quickConnectAuthSuccess)
        coVerify { harness.preferencesRepository.setPreferredAudioLanguage("jpn") }
        coVerify { harness.preferencesRepository.setAllowHdrPassthrough(false) }
        coVerify { harness.preferencesRepository.setCastMaxBitrate(20_000_000) }
        coVerify { harness.preferencesRepository.setBufferSizeMb(128) }
    }
}
