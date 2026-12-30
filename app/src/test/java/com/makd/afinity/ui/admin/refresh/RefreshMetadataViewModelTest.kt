package com.makd.afinity.ui.admin.refresh

import com.makd.afinity.data.repository.admin.AdminRepository
import com.makd.afinity.testutil.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshMetadataViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `refresh attempts every item even when an earlier item fails`() = runTest {
        val adminRepository: AdminRepository = mockk()
        coEvery { adminRepository.refreshItem("a", any(), any(), any(), any(), any()) } returns
            Result.failure(IllegalStateException("boom"))
        coEvery { adminRepository.refreshItem("b", any(), any(), any(), any(), any()) } returns
            Result.success(Unit)
        val viewModel = RefreshMetadataViewModel(adminRepository)

        var result: Boolean? = null
        viewModel.refresh(
            itemIds = listOf("a", "b"),
            mode = RefreshMode.Scan,
            replaceImages = false,
            regenerateTrickplay = false,
        ) {
            result = it
        }
        advanceUntilIdle()

        assertFalse(result!!)
        coVerify(exactly = 1) {
            adminRepository.refreshItem("a", any(), any(), any(), any(), any())
        }
        coVerify(exactly = 1) {
            adminRepository.refreshItem("b", any(), any(), any(), any(), any())
        }

        coEvery { adminRepository.refreshItem("a", any(), any(), any(), any(), any()) } returns
            Result.success(Unit)
        viewModel.refresh(
            itemIds = listOf("a", "b"),
            mode = RefreshMode.Scan,
            replaceImages = false,
            regenerateTrickplay = false,
        ) {
            result = it
        }
        advanceUntilIdle()

        assertTrue(result!!)
    }
}
