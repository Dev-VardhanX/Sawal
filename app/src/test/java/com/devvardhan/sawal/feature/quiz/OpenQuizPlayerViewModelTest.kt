package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.SavedStateHandle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OpenQuizPlayerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `player state machine runs select, check then save, lock, next, and finish`() = runTest {
        val repo = FakeAttemptRepository().apply {
            nextStartSession = FakeAttemptRepository.sampleTwoQuestionSession()
            checkResults["q-1" to "o-1a"] = CheckAnswerResult(
                questionId = "q-1",
                selectedOptionId = "o-1a",
                isCorrect = true,
                correctOptionIds = listOf("o-1a"),
                explanation = "First is right",
            )
        }
        val vm = OpenQuizPlayerViewModel(SavedStateHandle(), repo)
        vm.configure("qz-1")

        var model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(0, model.currentIndex)
        assertFalse(model.isCurrentLocked)
        assertNull(model.selectedOptionId)

        // Select and check Q1
        vm.onSelectOption("o-1a")
        vm.onCheckAnswer()

        // checkAnswer MUST run before saveAnswer
        assertEquals(listOf("start", "checkAnswer", "saveAnswer"), repo.callOrder)
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(model.isCurrentLocked)
        assertEquals("First is right", model.checkFeedback?.explanation)

        // Locked question ignores attempts to change option
        vm.onSelectOption("o-1b")
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals("o-1a", model.selectedOptionId)

        // Move to last question and finish
        vm.onNextOrSkip()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(1, model.currentIndex)
        assertTrue(model.isLastQuestion)

        val navEvent = async { vm.events.first() }
        vm.onFinish()

        assertEquals(OpenQuizPlayerEvent.NavigateToResult("qz-1", "att-1"), navEvent.await())
        assertEquals(listOf("att-1" to false), repo.submitCalls)
    }

    @Test
    fun `resumes attempt and restores question index after process death via SavedStateHandle`() {
        val repo = FakeAttemptRepository().apply {
            val base = FakeAttemptRepository.sampleTwoQuestionSession()
            nextStartSession = base.copy(
                questions = base.questions.mapIndexed { idx, q ->
                    if (idx == 0) q.copy(selectedOptionIds = listOf("o-1a")) else q
                },
            )
        }
        val savedHandle = SavedStateHandle(
            mapOf(
                OpenQuizPlayerViewModel.KEY_QUIZ_ID to "qz-1",
                OpenQuizPlayerViewModel.KEY_ATTEMPT_ID to "att-1",
                OpenQuizPlayerViewModel.KEY_CURRENT_INDEX to 1,
            ),
        )

        val restoredVm = OpenQuizPlayerViewModel(savedHandle, repo)

        assertEquals(listOf("qz-1"), repo.startCalls)
        val model = (restoredVm.screenState.value.contentState as UiState.Content).data
        assertEquals("att-1", model.attemptId)
        assertEquals(1, model.currentIndex)
        assertFalse(model.isCurrentLocked)
    }

    @Test
    fun `maps max attempts reached error when starting quiz`() {
        val repo = FakeAttemptRepository().apply {
            startError = ServerErrorException(400, "Maximum attempts reached for this quiz")
        }
        val vm = OpenQuizPlayerViewModel(SavedStateHandle(), repo)
        vm.configure("qz-1")

        assertEquals(
            UiState.Error(UiText.Resource(R.string.error_no_attempts_left)),
            vm.screenState.value.contentState,
        )
    }

    @Test
    fun `leaving without finishing asks confirmation and keeps attempt in progress without submitting`() = runTest {
        val repo = FakeAttemptRepository().apply {
            nextStartSession = FakeAttemptRepository.sampleTwoQuestionSession()
        }
        val vm = OpenQuizPlayerViewModel(SavedStateHandle(), repo)
        vm.configure("qz-1")

        vm.onRequestLeave()
        assertTrue(vm.screenState.value.showLeaveDialog)

        val navEvent = async { vm.events.first() }
        vm.onConfirmLeave()

        assertFalse(vm.screenState.value.showLeaveDialog)
        assertEquals(OpenQuizPlayerEvent.NavigateBack, navEvent.await())
        assertTrue(repo.submitCalls.isEmpty())
    }

    @Test
    fun `selecting an option hides Skip in favor of Check and blocks accidental skip`() {
        val repo = FakeAttemptRepository().apply {
            nextStartSession = FakeAttemptRepository.sampleTwoQuestionSession()
        }
        val vm = OpenQuizPlayerViewModel(SavedStateHandle(), repo)
        vm.configure("qz-1")

        var model = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(model.showSkipButton)
        assertFalse(model.showCheckPrimaryButton)

        // Selecting an option replaces Skip with Check
        vm.onSelectOption("o-1a")
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertFalse(model.showSkipButton)
        assertTrue(model.showCheckPrimaryButton)

        // Calling onNextOrSkip while an option is selected but unchecked must NOT drop the answer or advance
        vm.onNextOrSkip()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(0, model.currentIndex)
        assertEquals("o-1a", model.selectedOptionId)

        // After checking, Next becomes available again
        vm.onCheckAnswer()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(model.isCurrentLocked)
        assertFalse(model.showSkipButton)
        assertFalse(model.showCheckPrimaryButton)
    }
}
