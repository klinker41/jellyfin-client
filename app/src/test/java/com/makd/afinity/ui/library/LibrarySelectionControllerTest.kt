package com.makd.afinity.ui.library

import android.content.Context
import com.makd.afinity.R
import com.makd.afinity.data.manager.DeviceFeatures
import com.makd.afinity.data.manager.OfflineModeManager
import com.makd.afinity.data.manager.Session
import com.makd.afinity.data.manager.SessionManager
import com.makd.afinity.data.models.admin.AdminPermissionDeniedException
import com.makd.afinity.data.models.admin.AdminRequestStillRunningException
import com.makd.afinity.data.repository.admin.AdminRepository
import com.makd.afinity.data.repository.media.MediaRepository
import com.makd.afinity.data.repository.userdata.UserDataRepository
import com.makd.afinity.testutil.MainDispatcherRule
import com.makd.afinity.testutil.TestMediaFixtures.testMovie
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibrarySelectionControllerTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private inner class Harness(
        session: Session? =
            Session(
                serverId = "srv-1",
                userId = testUuid(100),
                serverUrl = "https://jf.example.com",
                isAdmin = true,
                canDeleteMedia = true,
                canManageCollections = true,
            ),
        isOffline: Boolean = false,
        isTv: Boolean = false,
    ) {
        val sessionFlow = MutableStateFlow(session)
        val offlineFlow = MutableStateFlow(isOffline)
        val adminRepository: AdminRepository =
            mockk(relaxed = true) { coEvery { canDeleteItem(any()) } returns true }
        val mediaRepository: MediaRepository = mockk(relaxed = true)
        val userDataRepository: UserDataRepository = mockk(relaxed = true)
        val sessionManager: SessionManager = mockk { every { currentSession } returns sessionFlow }
        val offlineModeManager: OfflineModeManager = mockk {
            every { this@mockk.isOffline } returns offlineFlow
        }
        val context: Context = mockk(relaxed = true)
        val deviceFeatures: DeviceFeatures = mockk { every { tvPlayback } returns isTv }
        val appScope = CoroutineScope(SupervisorJob() + mainDispatcherRule.testDispatcher)
        val vmScope = CoroutineScope(SupervisorJob() + mainDispatcherRule.testDispatcher)

        val controller =
            LibrarySelectionController(
                adminRepository = adminRepository,
                mediaRepository = mediaRepository,
                userDataRepository = userDataRepository,
                sessionManager = sessionManager,
                offlineModeManager = offlineModeManager,
                deviceFeatures = deviceFeatures,
                applicationScope = appScope,
                scope = vmScope,
            )

        fun dispose() {
            vmScope.cancel()
            appScope.cancel()
        }
    }

    @Test
    fun `start toggle selectAll forget and end manage selection state`() = runTest {
        val harness = Harness()
        val collector = launch { harness.controller.state.collect() }
        try {
            val movie1 = testMovie(id = testUuid(1), name = "One")
            val movie2 = testMovie(id = testUuid(2), name = "Two")
            val movie3 = testMovie(id = testUuid(3), name = "Three")

            harness.controller.start(movie1)
            advanceUntilIdle()
            assertEquals(setOf(movie1.id), harness.controller.state.value.selected?.keys)
            assertTrue(harness.controller.state.value.canDelete)
            assertTrue(harness.controller.state.value.showsDelete)
            coVerify(exactly = 1) { harness.adminRepository.canDeleteItem(movie1.id.toString()) }

            harness.controller.toggle(movie2)
            advanceUntilIdle()
            assertEquals(setOf(movie1.id, movie2.id), harness.controller.state.value.selected?.keys)

            harness.controller.selectAll(listOf(movie2, movie3))
            advanceUntilIdle()
            assertEquals(
                setOf(movie1.id, movie2.id, movie3.id),
                harness.controller.state.value.selected?.keys,
            )

            harness.controller.forget(setOf(movie1.id))
            advanceUntilIdle()
            assertEquals(setOf(movie2.id, movie3.id), harness.controller.state.value.selected?.keys)

            harness.controller.forget(setOf(movie2.id, movie3.id))
            advanceUntilIdle()
            assertNull(harness.controller.state.value.selected)

            harness.controller.start(movie1)
            harness.controller.end()
            advanceUntilIdle()
            assertNull(harness.controller.state.value.selected)
        } finally {
            collector.cancel()
            harness.dispose()
        }
    }

    @Test
    fun `canSelect is false when on tv offline or signed out`() = runTest {
        val tvHarness = Harness(isTv = true)
        val offlineHarness = Harness(isOffline = true)
        val signedOutHarness = Harness(session = null)
        val jobs =
            listOf(
                launch { tvHarness.controller.state.collect() },
                launch { offlineHarness.controller.state.collect() },
                launch { signedOutHarness.controller.state.collect() },
            )
        try {
            advanceUntilIdle()
            assertFalse(tvHarness.controller.state.value.canSelect)
            assertFalse(offlineHarness.controller.state.value.canSelect)
            assertFalse(signedOutHarness.controller.state.value.canSelect)
        } finally {
            jobs.forEach { it.cancel() }
            tvHarness.dispose()
            offlineHarness.dispose()
            signedOutHarness.dispose()
        }
    }

    @Test
    fun `setWatched clears selection and reports partial failure`() = runTest {
        val harness = Harness()
        val collector = launch { harness.controller.state.collect() }
        try {
            val movie1 = testMovie(id = testUuid(1))
            val movie2 = testMovie(id = testUuid(2))
            coEvery { harness.userDataRepository.markWatched(movie1.id) } returns true
            coEvery { harness.userDataRepository.markWatched(movie2.id) } returns false

            harness.controller.start(movie1)
            harness.controller.toggle(movie2)
            harness.controller.setWatched(true)
            advanceUntilIdle()

            assertNull(harness.controller.state.value.selected)
            assertEquals(
                R.string.library_mark_failed,
                harness.controller.state.value.message?.textRes,
            )
            harness.controller.consumeMessage()
            advanceUntilIdle()
            assertNull(harness.controller.state.value.message)
        } finally {
            collector.cancel()
            harness.dispose()
        }
    }

    @Test
    fun `group guards minimum selection and handles success and failure`() = runTest {
        val harness = Harness()
        val collector = launch { harness.controller.state.collect() }
        try {
            val movie1 = testMovie(id = testUuid(1))
            val movie2 = testMovie(id = testUuid(2))
            harness.controller.start(movie1)
            harness.controller.group()
            advanceUntilIdle()
            coVerify(exactly = 0) { harness.adminRepository.mergeVersions(any()) }

            harness.controller.toggle(movie2)
            coEvery { harness.adminRepository.mergeVersions(any()) } returns
                Result.failure(IllegalStateException("boom"))
            harness.controller.group()
            advanceUntilIdle()
            assertEquals(R.string.versions_group_failed, harness.controller.state.value.errorRes)
            assertFalse(harness.controller.state.value.isBusy)

            coEvery { harness.adminRepository.mergeVersions(any()) } returns Result.success(Unit)
            harness.controller.group()
            advanceUntilIdle()
            assertNull(harness.controller.state.value.selected)
            assertEquals(
                R.string.versions_group_done,
                harness.controller.state.value.message?.textRes,
            )
        } finally {
            collector.cancel()
            harness.dispose()
        }
    }

    @Test
    fun `delete handles deleted still running not allowed and failed short-circuit`() = runTest {
        val harness = Harness()
        val collector = launch { harness.controller.state.collect() }
        try {
            val m1 = testMovie(id = testUuid(1))
            val m2 = testMovie(id = testUuid(2))
            val m3 = testMovie(id = testUuid(3))

            // Still running + deleted finishes with running message
            coEvery { harness.adminRepository.deleteItem(m1.id.toString(), null, true) } returns
                Result.success(Unit)
            coEvery { harness.adminRepository.deleteItem(m2.id.toString(), null, true) } returns
                Result.failure(AdminRequestStillRunningException(IllegalStateException("running")))
            harness.controller.start(m1)
            harness.controller.toggle(m2)
            harness.controller.delete()
            advanceUntilIdle()
            assertNull(harness.controller.state.value.selected)
            assertEquals(
                R.string.abs_batch_delete_running,
                harness.controller.state.value.message?.textRes,
            )

            // Failed short-circuits before deleting m3
            coEvery { harness.adminRepository.deleteItem(m1.id.toString(), null, true) } returns
                Result.failure(AdminPermissionDeniedException(IllegalStateException("denied")))
            coEvery { harness.adminRepository.deleteItem(m2.id.toString(), null, true) } returns
                Result.failure(IllegalStateException("fail"))
            harness.controller.start(m1)
            harness.controller.toggle(m2)
            harness.controller.toggle(m3)
            harness.controller.delete()
            advanceUntilIdle()
            assertEquals(
                setOf(m1.id, m2.id, m3.id),
                harness.controller.state.value.selected?.keys,
            )
            assertEquals(
                R.string.abs_batch_delete_failed,
                harness.controller.state.value.errorRes,
            )
            coVerify(exactly = 0) {
                harness.adminRepository.deleteItem(m3.id.toString(), any(), any())
            }
        } finally {
            collector.cancel()
            harness.dispose()
        }
    }

    @Test
    fun `start and end reset stale delete permission and cancel prior check`() = runTest {
        val harness = Harness()
        val collector = launch { harness.controller.state.collect() }
        try {
            val m1 = testMovie(id = testUuid(1))
            val m2 = testMovie(id = testUuid(2))
            val firstCheck = CompletableDeferred<Boolean>()
            val secondCheck = CompletableDeferred<Boolean>()
            coEvery { harness.adminRepository.canDeleteItem(m1.id.toString()) } coAnswers
                {
                    firstCheck.await()
                }
            coEvery { harness.adminRepository.canDeleteItem(m2.id.toString()) } coAnswers
                {
                    secondCheck.await()
                }

            harness.controller.start(m1)
            harness.controller.end()
            harness.controller.start(m2)
            secondCheck.complete(false)
            firstCheck.complete(true)
            advanceUntilIdle()

            assertFalse(harness.controller.state.value.canDelete)
            assertFalse(harness.controller.state.value.showsDelete)
        } finally {
            collector.cancel()
            harness.dispose()
        }
    }
}
