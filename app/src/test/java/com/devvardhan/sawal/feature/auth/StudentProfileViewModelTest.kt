package com.devvardhan.sawal.feature.auth

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.fake.FakeProfileRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class StudentProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `validates required fields and year range before calling repository`() {
        val repo = FakeProfileRepository()
        val vm = StudentProfileViewModel(repo)

        vm.submit()
        assertEquals(UiText.Resource(R.string.error_name_required), vm.uiState.value.error)
        assertNull(repo.lastCompleteArgs)

        vm.onNameChange("Aarav")
        vm.onBranchChange("CSE")
        vm.onYearChange(5)
        vm.onSectionChange("A")
        vm.onCollegeRollChange("23CS001")
        vm.submit()
        assertEquals(UiText.Resource(R.string.error_invalid_year), vm.uiState.value.error)
        assertNull(repo.lastCompleteArgs)
    }

    @Test
    fun `trims inputs and updates cached profile on success`() {
        val repo = FakeProfileRepository()
        val vm = StudentProfileViewModel(repo)

        vm.onNameChange("  Aarav Kumar  ")
        vm.onBranchChange("  CSE  ")
        vm.onYearChange(2)
        vm.onSectionChange("  A  ")
        vm.onCollegeRollChange("  23CS001  ")
        vm.submit()

        assertEquals(listOf("Aarav Kumar", "CSE", 2, "A", "23CS001"), repo.lastCompleteArgs)
        assertEquals(AccountStatus.ACTIVE, repo.currentProfile.value?.status)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `maps duplicate roll exception to friendly duplicate roll error`() {
        val repo = FakeProfileRepository().apply {
            completeProfileError = ServerErrorException(
                statusCode = 409,
                message = "College roll number is already registered",
            )
        }
        val vm = StudentProfileViewModel(repo)

        vm.onNameChange("Aarav")
        vm.onBranchChange("CSE")
        vm.onYearChange(2)
        vm.onSectionChange("A")
        vm.onCollegeRollChange("23CS001")
        vm.submit()

        assertEquals(UiText.Resource(R.string.error_duplicate_roll), vm.uiState.value.error)
    }
}
