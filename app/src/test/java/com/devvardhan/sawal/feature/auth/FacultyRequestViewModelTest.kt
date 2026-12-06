package com.devvardhan.sawal.feature.auth

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.fake.FakeAuthRepository
import com.devvardhan.sawal.fake.FakeProfileRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class FacultyRequestViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `validates blank name and trims optional department`() {
        val repo = FakeProfileRepository()
        val vm = FacultyRequestViewModel(repo, FakeAuthRepository())

        vm.submit()
        assertEquals(UiText.Resource(R.string.error_name_required), vm.uiState.value.error)
        assertNull(repo.lastFacultyArgs)

        vm.onNameChange("  Dr. Meera  ")
        vm.onDepartmentChange("   ")
        vm.submit()

        assertEquals("Dr. Meera" to null, repo.lastFacultyArgs)
        assertEquals(UserRole.FACULTY, repo.currentProfile.value?.role)
        assertEquals(AccountStatus.PENDING, repo.currentProfile.value?.status)
    }

    @Test
    fun `maps connectivity error during faculty request`() {
        val repo = FakeProfileRepository().apply {
            requestFacultyError = UnknownHostException("offline")
        }
        val vm = FacultyRequestViewModel(repo, FakeAuthRepository())

        vm.onNameChange("Dr. Meera")
        vm.submit()

        assertEquals(UiText.Resource(R.string.error_no_internet), vm.uiState.value.error)
        assertTrue(vm.uiState.value.isNoInternet)
    }

    @Test
    fun `prefills editable name from Google display name`() {
        val profileRepo = FakeProfileRepository()
        val authRepo = FakeAuthRepository().apply {
            suggestedDisplayName.value = "  Dr. Arvind Kulkarni  "
        }
        val vm = FacultyRequestViewModel(profileRepo, authRepo)

        assertEquals("Dr. Arvind Kulkarni", vm.uiState.value.name)

        vm.onNameChange("Prof. Arvind Kulkarni")
        vm.onDepartmentChange("ECE")
        vm.submit()

        assertEquals("Prof. Arvind Kulkarni" to "ECE", profileRepo.lastFacultyArgs)
    }
}
