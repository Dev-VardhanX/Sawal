package com.devvardhan.sawal.feature.questions

import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.fake.FakeQuestionRepository
import com.devvardhan.sawal.fake.FakeSubjectRepository
import com.devvardhan.sawal.fake.FakeUnitRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class UnitQuestionsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleQuestion(id: String, authorId: String, body: String): QuestionWithKey =
        QuestionWithKey(
            question = Question(
                id = id,
                subjectId = "sub-1",
                unitId = "u-1",
                body = body,
                imagePath = null,
                type = QuestionType.SINGLE,
                timeLimitSec = null,
                lockOptionOrder = false,
                createdBy = authorId,
                removed = false,
                updatedAt = "",
                options = listOf(
                    QuestionOption("$id-a", id, "A", null, 0),
                    QuestionOption("$id-b", id, "B", null, 1),
                ),
            ),
            correctOptionIds = listOf("$id-a"),
            explanation = null,
        )

    @Test
    fun `faculty sees all unit questions with Mine badge and can only edit or remove own`() {
        val questionRepo = FakeQuestionRepository().apply {
            questions += listOf(
                sampleQuestion("q-own", "fac-1", "My Question"),
                sampleQuestion("q-other", "fac-2", "Colleague Question"),
            )
        }
        val subjectRepo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(Subject("sub-1", "CSE", 2, 3, "OS", "fac-1", false))
        }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(SubjectUnit("u-1", "sub-1", "Scheduling", 0))
        }

        val vm = UnitQuestionsViewModel(questionRepo, subjectRepo, unitRepo)
        vm.configure("sub-1", "u-1", UserRole.FACULTY, "fac-1")

        val items = (vm.uiState.value.questionsState as UiState.Content).data
        assertEquals(2, items.size)

        val ownItem = items.first { it.question.id == "q-own" }
        val otherItem = items.first { it.question.id == "q-other" }

        assertTrue(ownItem.isMine)
        assertTrue(ownItem.canEditOrRemove)
        assertFalse(otherItem.isMine)
        assertFalse(otherItem.canEditOrRemove)

        // Trying to open remove dialog for another author's question is ignored
        vm.openRemoveDialog(otherItem)
        assertEquals(null, vm.uiState.value.removeTarget)

        // Removing own question works and leaves Empty only when last removed
        vm.openRemoveDialog(ownItem)
        vm.confirmRemove()
        assertEquals(listOf("q-own"), questionRepo.removedIds)
        val remaining = (vm.uiState.value.questionsState as UiState.Content).data
        assertEquals(listOf("q-other"), remaining.map { it.question.id })
    }

    @Test
    fun `admin can edit or remove any faculty question while student gets no modification permission`() {
        val questionRepo = FakeQuestionRepository().apply {
            questions += sampleQuestion("q-fac", "fac-1", "Faculty Q")
        }
        val vm = UnitQuestionsViewModel(questionRepo, FakeSubjectRepository(), FakeUnitRepository())
        vm.configure("sub-1", "u-1", UserRole.ADMIN, "admin-1")

        val items = (vm.uiState.value.questionsState as UiState.Content).data
        assertFalse(items.single().isMine)
        assertTrue(items.single().canEditOrRemove)

        assertFalse(UnitQuestionsViewModel.canModifyQuestion(UserRole.STUDENT, "stu-1", "fac-1"))
        assertFalse(UnitQuestionsViewModel.canModifyQuestion(UserRole.FACULTY, "fac-2", "fac-1"))
        assertTrue(UnitQuestionsViewModel.canModifyQuestion(UserRole.FACULTY, "fac-1", "fac-1"))
        assertTrue(UnitQuestionsViewModel.canModifyQuestion(UserRole.ADMIN, "admin-1", "fac-1"))
    }

    @Test
    fun `shows empty and no internet states cleanly when loading`() {
        val questionRepo = FakeQuestionRepository()
        val vm = UnitQuestionsViewModel(questionRepo, FakeSubjectRepository(), FakeUnitRepository())
        vm.configure("sub-1", "u-1", UserRole.FACULTY, "fac-1")
        assertEquals(UiState.Empty, vm.uiState.value.questionsState)

        questionRepo.getQuestionsError = UnknownHostException("offline")
        vm.refresh()
        assertEquals(UiState.NoInternet, vm.uiState.value.questionsState)
    }
}
