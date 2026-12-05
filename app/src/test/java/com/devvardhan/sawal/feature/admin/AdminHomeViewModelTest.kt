package com.devvardhan.sawal.feature.admin

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.fake.FakeProfileRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class AdminHomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun pendingFaculty(id: String, name: String) = UserProfile(
        id = id,
        role = UserRole.FACULTY,
        status = AccountStatus.PENDING,
        name = name,
        email = "$id@college.edu",
        department = "CSE",
    )

    @Test
    fun `loads pending queue and refreshes after approve and reject`() {
        val repo = FakeProfileRepository().apply {
            pendingFacultyList.addAll(
                listOf(
                    pendingFaculty("f1", "Prof One"),
                    pendingFaculty("f2", "Prof Two"),
                ),
            )
        }
        val vm = AdminHomeViewModel(repo)

        val initial = vm.queueState.value as UiState.Content
        assertEquals(2, initial.data.size)

        vm.reviewFaculty("f1", approve = true)
        val afterApprove = vm.queueState.value as UiState.Content
        assertEquals(listOf("f2"), afterApprove.data.map { it.id })

        vm.reviewFaculty("f2", approve = false)
        assertEquals(UiState.Empty, vm.queueState.value)
        assertNull(vm.actionState.value.actionError)
    }

    @Test
    fun `sets NoInternet when initial load fails offline and actionError when review fails`() {
        val repo = FakeProfileRepository().apply {
            listPendingError = UnknownHostException("offline")
        }
        val vm = AdminHomeViewModel(repo)
        assertEquals(UiState.NoInternet, vm.queueState.value)

        repo.listPendingError = null
        repo.pendingFacultyList.add(pendingFaculty("f1", "Prof One"))
        vm.loadPendingFaculty()
        assertTrue(vm.queueState.value is UiState.Content)

        repo.reviewFacultyError = UnknownHostException("offline")
        vm.reviewFaculty("f1", approve = true)
        assertEquals(UiText.Resource(R.string.error_no_internet), vm.actionState.value.actionError)
        assertTrue(vm.actionState.value.actionNoInternet)
    }
}
