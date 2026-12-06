package com.devvardhan.sawal.feature.quiz

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.data.local.entity.AttemptHistoryEntity
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeProfileRepository
import com.devvardhan.sawal.fake.FakeQuizRepository
import com.devvardhan.sawal.fake.FakeTimeSource
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class AttemptHistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `history list exposes cached attempts and handles no internet when empty`() {
        val attemptRepo = FakeAttemptRepository()
        val vm = AttemptHistoryViewModel(attemptRepo, FakeProfileRepository())
        assertEquals(UiState.Empty, vm.screenState.value.contentState)

        val row = AttemptHistoryItem(
            id = "att-1",
            quizId = "qz-1",
            quizTitle = "OS Quiz",
            subjectName = "OS",
            quizKind = QuizKind.OPEN,
            status = AttemptStatus.SUBMITTED,
            score = 4,
            total = 5,
            startedAt = "2026-12-06T00:00:00Z",
            submittedAt = "2026-12-06T00:03:00Z",
            isReplay = false,
            canReview = true,
        )
        attemptRepo.historyFlow.value = listOf(row)
        assertEquals(listOf(row), (vm.screenState.value.contentState as UiState.Content).data)

        attemptRepo.historyFlow.value = emptyList()
        attemptRepo.refreshHistoryError = UnknownHostException("offline")
        vm.refresh()
        assertEquals(UiState.NoInternet, vm.screenState.value.contentState)
    }

    @Test
    fun `student quiz detail shows Resume for in-progress attempt and no attempts left when exhausted`() {
        val quizRepo = FakeQuizRepository().apply {
            quizzesFlow.value = listOf(
                QuizSummary("qz-1", "OS Open", "s1", null, QuizKind.OPEN, false, false, 1, QuizStatus.PUBLISHED, "f1", 5, ""),
            )
        }
        val attemptRepo = FakeAttemptRepository().apply {
            historyFlow.value = listOf(
                AttemptHistoryItem("att-1", "qz-1", "OS Open", "OS", QuizKind.OPEN, AttemptStatus.IN_PROGRESS, null, 5, "2026-12-06T00:00:00Z", null, false, false),
            )
        }

        val vm = StudentQuizDetailViewModel(quizRepo, attemptRepo, ServerClock(FakeTimeSource()))
        vm.configure("qz-1")

        var detail = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(detail.hasInProgress)
        assertFalse(detail.noAttemptsLeft)
        assertEquals(1, detail.attemptsUsed)

        // Once attempt finishes with maxAttempts = 1, noAttemptsLeft becomes true
        attemptRepo.historyFlow.value = listOf(
            AttemptHistoryItem("att-1", "qz-1", "OS Open", "OS", QuizKind.OPEN, AttemptStatus.SUBMITTED, 5, 5, "2026-12-06T00:00:00Z", "2026-12-06T00:02:00Z", false, true),
        )
        detail = (vm.screenState.value.contentState as UiState.Content).data
        assertFalse(detail.hasInProgress)
        assertTrue(detail.noAttemptsLeft)
    }

    @Test
    fun `room attempt history entity stores summary fields only and never caches question content`() {
        val fieldNames = AttemptHistoryEntity::class.java.declaredFields
            .map { it.name.lowercase() }
            .toSet()

        assertFalse(fieldNames.any { it.contains("body") })
        assertFalse(fieldNames.any { it.contains("question") })
        assertFalse(fieldNames.any { it.contains("option") })
        assertFalse(fieldNames.any { it.contains("correct") })
        assertFalse(fieldNames.any { it.contains("explanation") })

        val sampleNotice = UiText.Resource(R.string.history_review_locked_notice)
        assertEquals(R.string.history_review_locked_notice, (sampleNotice as UiText.Resource).resId)
    }
}
