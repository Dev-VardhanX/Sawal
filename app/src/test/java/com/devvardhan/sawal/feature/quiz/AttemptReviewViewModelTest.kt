package com.devvardhan.sawal.feature.quiz

import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptReviewHeader
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.ReviewQuestion
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AttemptReviewViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `orders wrong and skipped questions before correct questions and supports Show all toggle`() {
        val repo = FakeAttemptRepository().apply {
            reviewByAttemptId["att-1"] = AttemptReview(
                attempt = AttemptReviewHeader(
                    id = "att-1",
                    quizId = "qz-1",
                    quizTitle = "Quiz 1",
                    subjectName = "DBMS",
                    status = AttemptStatus.SUBMITTED,
                    score = 1,
                    total = 3,
                    timeTakenSec = 30,
                    startedAt = "",
                    submittedAt = "",
                    isReplay = false,
                ),
                questions = listOf(
                    ReviewQuestion("q-correct", 0, "Correct Q", null, false, listOf(AttemptOption("o1", "A", null)), listOf("o1"), listOf("o1"), null, true),
                    ReviewQuestion("q-skipped", 1, "Skipped Q", null, false, listOf(AttemptOption("o2", "B", null)), emptyList(), listOf("o2"), null, false),
                    ReviewQuestion("q-wrong", 2, "Wrong Q", null, false, listOf(AttemptOption("o3", "C", null)), listOf("o99"), listOf("o3"), "Why", false),
                ),
            )
        }

        val vm = AttemptReviewViewModel(repo)
        vm.configure("att-1")

        var model = (vm.uiState.value as UiState.Content).data
        assertFalse(model.showAll)
        assertEquals(listOf("q-wrong", "q-skipped"), model.visibleQuestions.map { it.questionId })

        vm.setShowAll(true)
        model = (vm.uiState.value as UiState.Content).data
        assertTrue(model.showAll)
        assertEquals(
            listOf("q-wrong", "q-skipped", "q-correct"),
            model.visibleQuestions.map { it.questionId },
        )
    }
}
