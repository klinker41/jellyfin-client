package com.makd.afinity.data.manager

import com.makd.afinity.data.repository.AppDataRepository
import com.makd.afinity.testutil.TestMediaFixtures.testUuid
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountSwitchManagerTest {

    private val account =
        SwitchingAccount(
            serverId = "srv-1",
            userId = testUuid(1),
            name = "Alice",
            serverName = "Home",
            pictureUrl = null,
        )

    @Test
    fun signInAdvancesToLoadedWhenLoadedAccountKeyMatchesWithoutOnboarding() =
        runTest(UnconfinedTestDispatcher()) {
            val loadedAccountKey = MutableStateFlow<String?>(null)
            val appDataRepository: AppDataRepository = mockk {
                every { this@mockk.loadedAccountKey } returns loadedAccountKey
            }
            val sessionManager: SessionManager = mockk(relaxed = true)
            val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
            try {
                val manager = AccountSwitchManager(sessionManager, appDataRepository, scope)

                val result =
                    manager.signIn(account) { beforeCommit ->
                        val active = manager.current.value!!
                        active.onScreenLeft()
                        beforeCommit()
                        Result.success(Unit)
                    }
                assertTrue(result.isSuccess)
                val active = manager.current.value!!
                assertTrue(active.isSignIn)
                assertEquals(AccountSwitchPhase.CHANGING, active.phase.value)

                loadedAccountKey.value = account.key
                advanceUntilIdle()
                assertEquals(AccountSwitchPhase.LOADED, active.phase.value)

                manager.finish(active)
                assertNull(manager.current.value)
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun switchToMovesToFailedOnFailure() =
        runTest(UnconfinedTestDispatcher()) {
            val appDataRepository: AppDataRepository = mockk {
                every { loadedAccountKey } returns MutableStateFlow(null)
            }
            val sessionManager: SessionManager = mockk {
                coEvery { switchUser(account.serverId, account.userId, any()) } throws
                    IllegalStateException("boom")
            }
            val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
            try {
                val manager = AccountSwitchManager(sessionManager, appDataRepository, scope)

                manager.switchTo(account)
                advanceUntilIdle()
                assertEquals(AccountSwitchPhase.FAILED, manager.current.value?.phase?.value)
            } finally {
                scope.cancel()
            }
        }
}
