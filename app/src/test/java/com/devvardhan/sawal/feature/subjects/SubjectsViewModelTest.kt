package com.devvardhan.sawal.feature.subjects

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeQuizRepository
import com.devvardhan.sawal.fake.FakeSubjectRepository
import com.devvardhan.sawal.fake.FakeTimeSource
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class SubjectsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun studentProfile(year: Int = 2, branch: String = "CSE") = UserProfile(
        id = "stu-1",
        role = UserRole.STUDENT,
        status = AccountStatus.ACTIVE,
        name = "Aarav",
        branch = branch,
        year = year,
    )

    private fun facultyProfile() = UserProfile(
        id = "fac-1",
        role = UserRole.FACULTY,
        status = AccountStatus.ACTIVE,
        name = "Prof Sharma",
    )

    private fun adminProfile() = UserProfile(
        id = "adm-1",
        role = UserRole.ADMIN,
        status = AccountStatus.ACTIVE,
        name = "HOD Admin",
    )

    @Test
    fun `emits Empty when no subjects exist and NoInternet when cache empty and refresh offline`() {
        val repo = FakeSubjectRepository()
        val vm = SubjectsViewModel(repo, FakeQuizRepository(), FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        vm.configure(studentProfile())

        assertEquals(UiState.Empty, vm.screenState.value.listState)

        val offlineRepo = FakeSubjectRepository().apply {
            refreshError = UnknownHostException("offline")
        }
        val offlineVm = SubjectsViewModel(offlineRepo, FakeQuizRepository(), FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        offlineVm.configure(facultyProfile())

        assertEquals(UiState.NoInternet, offlineVm.screenState.value.listState)
    }

    @Test
    fun `student defaults semester from year and branch when matching`() {
        val repo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(
                Subject("1", "Computer Science", 2, 3, "DSA", "fac-1", false),
                Subject("2", "ECE", 2, 3, "Signals", "fac-1", false),
                Subject("3", "Computer Science", 1, 1, "C Basics", "fac-1", false),
            )
        }
        val vm = SubjectsViewModel(repo, FakeQuizRepository(), FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        vm.configure(studentProfile(year = 2, branch = "  computer   science "))

        val content = vm.screenState.value.listState as UiState.Content
        assertEquals(3, content.data.selectedSemester)
        assertEquals("Computer Science", content.data.selectedBranch)
        assertEquals(listOf("1"), content.data.subjects.map { it.id })
    }

    @Test
    fun `create subject validates name, shows duplicate warning, and maps duplicate error`() {
        val repo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(
                Subject("1", "CSE", 2, 3, "Algorithms", "fac-1", false),
            )
        }
        val vm = SubjectsViewModel(repo, FakeQuizRepository(), FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        vm.configure(facultyProfile())

        vm.openCreateDialog()
        vm.onCreateSemesterChange(3)
        vm.onSelectExistingBranch("CSE")
        vm.onCreateNameChange("A")
        vm.submitCreateSubject()

        assertEquals(
            UiText.Resource(R.string.error_subject_name_length),
            vm.screenState.value.createForm.error,
        )

        vm.onCreateNameChange("algorithms")
        assertTrue(vm.screenState.value.createForm.duplicateWarning)

        repo.createError = ServerErrorException(
            409,
            "duplicate key value violates unique constraint \"subjects_branch_sem_name_active_uidx\"",
        )
        vm.submitCreateSubject()
        assertEquals(
            UiText.Resource(R.string.error_duplicate_subject),
            vm.screenState.value.createForm.error,
        )

        repo.createError = null
        vm.onCreateNameChange("Operating Systems")
        assertFalse(vm.screenState.value.createForm.duplicateWarning)
        vm.submitCreateSubject()

        assertFalse(vm.screenState.value.createForm.isOpen)
        val content = vm.screenState.value.listState as UiState.Content
        assertEquals(2, content.data.subjects.size)
        assertNull(vm.screenState.value.refreshError)
    }

    @Test
    fun `admin toggle shows and hides archived subjects`() {
        val repo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(
                Subject("1", "CSE", 2, 3, "DSA", "fac-1", archived = false),
                Subject("2", "CSE", 2, 3, "Legacy", "fac-1", archived = true),
            )
        }
        val vm = SubjectsViewModel(repo, FakeQuizRepository(), FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        vm.configure(adminProfile())

        assertEquals(1, (vm.screenState.value.listState as UiState.Content).data.subjects.size)

        vm.toggleShowArchived(true)
        assertEquals(2, (vm.screenState.value.listState as UiState.Content).data.subjects.size)
    }
}
