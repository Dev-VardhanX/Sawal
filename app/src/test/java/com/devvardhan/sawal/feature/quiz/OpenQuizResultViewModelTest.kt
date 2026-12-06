package com.devvardhan.sawal.feature.quiz

import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.AccountStatus
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptReviewHeader
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.ReviewQuestion
import com.devvardhan.sawal.domain.model.UserProfile
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeProfileRepository
import com.devvardhan.sawal.fake.FakeQuizRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OpenQuizResultViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `computes result breakdown counts from server review and retake eligibility`() {
        val quizRepo = FakeQuizRepository().apply {
            quizzesFlow.value = listOf(
                QuizSummary("qz-1", "DBMS", "s1", null, QuizKind.OPEN, false, false, 2, QuizStatus.PUBLISHED, "f1", 3, ""),
            )
        }
        val attemptRepo = FakeAttemptRepository().apply {
            reviewByAttemptId["att-1"] = AttemptReview(
                attempt = AttemptReviewHeader(
                    id = "att-1",
                    quizId = "qz-1",
                    quizTitle = "DBMS",
                    subjectName = "CS",
                    status = AttemptStatus.SUBMITTED,
                    score = 1,
                    total = 3,
                    timeTakenSec = 30,
                    startedAt = "2026-12-06T00:00:00Z",
                    submittedAt = "2026-12-06T00:00:30Z",
                    isReplay = false,
                ),
                questions = listOf(
                    ReviewQuestion("q1", 0, "Q1", null, false, listOf(AttemptOption("o1", "A", null)), listOf("o1"), listOf("o1"), null, true),
                    ReviewQuestion("q2", 1, "Q2", null, false, listOf(AttemptOption("o2", "B", null)), listOf("o2"), listOf("o3"), null, false),
                    ReviewQuestion("q3", 2, "Q3", null, false, listOf(AttemptOption("o4", "D", null)), emptyList(), listOf("o4"), null, false),
                ),
            )
            historyFlow.value = listOf(
                AttemptHistoryItem("att-1", "qz-1", "DBMS", "CS", QuizKind.OPEN, AttemptStatus.SUBMITTED, 1, 3, "2026-12-06T00:00:00Z", "2026-12-06T00:00:30Z", false, true),
            )
        }

        val profileRepo = FakeProfileRepository().apply {
            currentProfile.value = UserProfile("stu-1", UserRole.STUDENT, AccountStatus.ACTIVE, name = "Aarav Sharma")
        }
        val vm = OpenQuizResultViewModel(attemptRepo, quizRepo, profileRepo)
        vm.configure("qz-1", "att-1")

        var result = (vm.uiState.value as UiState.Content).data
        assertEquals(1, result.score)
        assertEquals(3, result.total)
        assertEquals(33, result.percentage)
        assertEquals(1, result.correctCount)
        assertEquals(1, result.wrongCount)
        assertEquals(1, result.unansweredCount)
        assertTrue(result.canRetake)
        assertEquals("Aarav Sharma", result.shareCardInput?.studentName)
        assertEquals("CS", result.shareCardInput?.subjectName)

        // When 2nd attempt completes and maxAttempts = 2, canRetake becomes false
        attemptRepo.historyFlow.value = attemptRepo.historyFlow.value +
            AttemptHistoryItem("att-2", "qz-1", "DBMS", "CS", QuizKind.OPEN, AttemptStatus.SUBMITTED, 2, 3, "2026-12-06T00:01:00Z", "2026-12-06T00:01:30Z", false, true)

        result = (vm.uiState.value as UiState.Content).data
        assertFalse(result.canRetake)
    }
}
