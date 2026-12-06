package com.devvardhan.sawal.feature.quiz

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.util.QuizRules
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeQuestionRepository
import com.devvardhan.sawal.fake.FakeQuizRepository
import com.devvardhan.sawal.fake.FakeTimeSource
import com.devvardhan.sawal.fake.FakeUnitRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuizBuilderViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun q(id: String, unitId: String?, body: String): QuestionWithKey =
        QuestionWithKey(
            question = Question(
                id = id,
                subjectId = "sub-1",
                unitId = unitId,
                body = body,
                imagePath = null,
                type = QuestionType.SINGLE,
                timeLimitSec = null,
                lockOptionOrder = false,
                createdBy = "fac-1",
                removed = false,
                updatedAt = "",
                options = listOf(
                    QuestionOption("$id-1", id, "Opt A", null, 0),
                    QuestionOption("$id-2", id, "Opt B", null, 1),
                ),
            ),
            correctOptionIds = listOf("$id-1"),
            explanation = null,
        )

    @Test
    fun `validates builder title, max attempts, and selected question count`() {
        val quizRepo = FakeQuizRepository()
        val questionRepo = FakeQuestionRepository().apply {
            questions += q("q-1", "u-1", "Sample")
        }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(SubjectUnit("u-1", "sub-1", "Unit 1", 0))
        }

        val vm = QuizBuilderViewModel(quizRepo, questionRepo, unitRepo, FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        vm.configure("sub-1", null, "fac-1")

        vm.onTitleChange("ab")
        vm.onMaxAttemptsChange("0")
        vm.onSave(publish = false)

        assertTrue(vm.uiState.value.validationErrors.contains(QuizRules.InvalidTitleLength))
        assertTrue(vm.uiState.value.validationErrors.contains(QuizRules.InvalidMaxAttempts))
        assertTrue(vm.uiState.value.validationErrors.contains(QuizRules.InvalidQuestionCount))
        assertEquals(UiText.Resource(R.string.error_quiz_title_length), vm.uiState.value.errorMessage)
        assertTrue(quizRepo.createdCalls.isEmpty())
    }

    @Test
    fun `picker groups by unit, filters by search, selects, reorders, and saves as published`() = runTest {
        val quizRepo = FakeQuizRepository()
        val questionRepo = FakeQuestionRepository().apply {
            questions += listOf(
                q("q-1", "u-1", "Merge sort worst case"),
                q("q-2", "u-2", "Binary tree height"),
                q("q-3", null, "General question"),
            )
        }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(
                SubjectUnit("u-1", "sub-1", "Sorting", 0),
                SubjectUnit("u-2", "sub-1", "Trees", 1),
            )
        }

        val vm = QuizBuilderViewModel(quizRepo, questionRepo, unitRepo, FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        vm.configure("sub-1", null, "fac-1")

        assertEquals(3, vm.uiState.value.groupedBankSections.size)
        vm.onPickerSearchChange("tree")
        assertEquals(1, vm.uiState.value.groupedBankSections.size)
        assertEquals("Trees", vm.uiState.value.groupedBankSections.single().unitName)
        vm.onPickerSearchChange("")

        vm.onToggleQuestion("q-1")
        vm.onToggleQuestion("q-2")
        assertEquals(listOf("q-1", "q-2"), vm.uiState.value.selectedQuestionIds)

        vm.onMoveSelectedUp("q-2")
        assertEquals(listOf("q-2", "q-1"), vm.uiState.value.selectedQuestionIds)

        vm.onMoveSelectedDown("q-2")
        assertEquals(listOf("q-1", "q-2"), vm.uiState.value.selectedQuestionIds)

        val navEvent = async { vm.events.first() }
        vm.onTitleChange("Midterm Open Practice")
        vm.onShuffleQuestionsChange(true)
        vm.onMaxAttemptsChange("3")
        vm.onSave(publish = true)

        assertEquals(1, quizRepo.createdCalls.size)
        assertEquals(listOf("q-1", "q-2"), quizRepo.createdCalls.single().questionIds)
        assertEquals(1, quizRepo.statusTransitions.size)
        assertEquals(QuizStatus.PUBLISHED, quizRepo.statusTransitions.single().second)
        assertEquals(QuizBuilderEvent.NavigateBackWithRefresh, navEvent.await())
    }

    @Test
    fun `locks question selection and reordering when attempts exist while title stays editable`() = runTest {
        val quizRepo = FakeQuizRepository().apply {
            quizzesFlow.value = listOf(
                QuizSummary(
                    id = "qz-1",
                    title = "Locked Quiz",
                    subjectId = "sub-1",
                    unitId = null,
                    kind = QuizKind.OPEN,
                    shuffleQuestions = false,
                    shuffleOptions = false,
                    maxAttempts = null,
                    status = QuizStatus.PUBLISHED,
                    createdBy = "fac-1",
                    questionCount = 2,
                    updatedAt = "",
                ),
            )
            questionIdsByQuizId["qz-1"] = listOf("q-1", "q-2")
            attemptedQuizIds += "qz-1"
        }
        val questionRepo = FakeQuestionRepository().apply {
            questions += listOf(
                q("q-1", "u-1", "Q1"),
                q("q-2", "u-1", "Q2"),
                q("q-3", "u-1", "Q3"),
            )
        }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(SubjectUnit("u-1", "sub-1", "Unit 1", 0))
        }

        val vm = QuizBuilderViewModel(quizRepo, questionRepo, unitRepo, FakeAttemptRepository(), ServerClock(FakeTimeSource()))
        vm.configure("sub-1", "qz-1", "fac-1")

        assertTrue(vm.uiState.value.isQuestionSetLocked)
        assertFalse(vm.uiState.value.showPublishedLockNotice)

        // Attempted quiz ignores question toggles / reordering / removal
        vm.onToggleQuestion("q-3")
        vm.onMoveSelectedUp("q-2")
        vm.onRemoveSelected("q-1")
        assertEquals(listOf("q-1", "q-2"), vm.uiState.value.selectedQuestionIds)

        // Title and shuffle toggles still save cleanly
        val navEvent = async { vm.events.first() }
        vm.onTitleChange("Locked Quiz Renamed")
        vm.onShuffleOptionsChange(true)
        vm.onSave(publish = false)

        assertEquals(1, quizRepo.updatedCalls.size)
        assertEquals("Locked Quiz Renamed", quizRepo.updatedCalls.single().second.title)
        assertTrue(quizRepo.updatedCalls.single().second.shuffleOptions)
        assertEquals(listOf("q-1", "q-2"), quizRepo.updatedCalls.single().second.questionIds)
        assertEquals(QuizBuilderEvent.NavigateBackWithRefresh, navEvent.await())
    }
}
