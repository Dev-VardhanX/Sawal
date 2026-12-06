package com.devvardhan.sawal.feature.results

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuestionOptionStat
import com.devvardhan.sawal.domain.model.QuestionStatItem
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizResultRow
import com.devvardhan.sawal.domain.model.QuizResultsAnalytics
import com.devvardhan.sawal.domain.model.QuizResultsSummary
import com.devvardhan.sawal.domain.model.ScoreDistributionBucket
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class QuizResultsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleAnalytics(): QuizResultsAnalytics {
        val summary = QuizResultsSummary(
            quizId = "qz-1",
            quizTitle = "OS Mid Live",
            subjectName = "Operating Systems",
            kind = QuizKind.LIVE,
            startsAt = "2026-12-06T12:00:00Z",
            endsAt = "2026-12-06T12:20:00Z",
            totalMarks = 4,
            attemptedCount = 5,
            submittedCount = 3,
            inProgressCount = 1,
            autoSubmittedCount = 1,
            forfeitedCount = 0,
            flaggedCount = 2,
            averageScore = 3.0,
            averagePercentage = 75.0,
            highestScore = 4,
            lowestScore = 2,
            scoreBuckets = listOf(
                ScoreDistributionBucket("0-19%", 0, 19, 0),
                ScoreDistributionBucket("20-39%", 20, 39, 0),
                ScoreDistributionBucket("40-59%", 40, 59, 1),
                ScoreDistributionBucket("60-79%", 60, 79, 0),
                ScoreDistributionBucket("80-100%", 80, 100, 1),
            ),
        )
        val rows = listOf(
            QuizResultRow("a1", "u1", "Bob Verma", "23CSE002", "CSE", 2, "A", QuizKind.LIVE, false, AttemptStatus.SUBMITTED, 4, 4, 100, 90, 0, true, "", "", 1L),
            QuizResultRow("a2", "u2", "Alice Kumar", "23CSE001", "CSE", 2, "A", QuizKind.LIVE, false, AttemptStatus.SUBMITTED, 2, 4, 50, 75, 1, true, "", "", 2L),
            QuizResultRow("a3", "u3", "Kabir Das", "23CSE010", "CSE", 2, "B", QuizKind.LIVE, false, AttemptStatus.AUTO_SUBMITTED, 1, 4, 25, 45, 3, false, "", "", null),
            QuizResultRow("a4", "u4", "Zara Khan", "23CSE005", "CSE", 2, "B", QuizKind.LIVE, false, AttemptStatus.IN_PROGRESS, null, 4, null, null, 0, false, "", null, null),
            QuizResultRow("a5", "u1", "Bob Verma", "23CSE002", "CSE", 2, "A", QuizKind.LIVE, true, AttemptStatus.SUBMITTED, 4, 4, 100, 30, 0, false, "", "", null),
        )
        val qStats = listOf(
            QuestionStatItem(
                questionId = "q1",
                position = 0,
                body = "Easy Q",
                removed = false,
                totalSubmitted = 3,
                answeredCount = 3,
                correctCount = 3,
                skippedCount = 0,
                percentCorrect = 100,
                options = listOf(QuestionOptionStat("o1", "A", 3), QuestionOptionStat("o2", "B", 0)),
            ),
            QuestionStatItem(
                questionId = "q2",
                position = 1,
                body = "Hard Q",
                removed = false,
                totalSubmitted = 4,
                answeredCount = 4,
                correctCount = 1,
                skippedCount = 0,
                percentCorrect = 25,
                options = listOf(QuestionOptionStat("o3", "C", 1), QuestionOptionStat("o4", "D", 3)),
            ),
        )
        return QuizResultsAnalytics(summary, rows, qStats)
    }

    @Test
    fun `splits tabs, searches by name or roll, sorts all criteria, and filters flagged attempts`() {
        val repo = FakeAttemptRepository().apply {
            analyticsByQuizId["qz-1"] = sampleAnalytics()
        }
        val vm = QuizResultsViewModel(repo)
        vm.configure("qz-1")

        // Default Live attempts tab excludes replay (a5) and keeps a1..a4 ordered by Rank
        var model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(QuizResultsTab.LIVE_ATTEMPTS, vm.screenState.value.selectedTab)
        assertEquals(listOf("a1", "a2", "a3", "a4"), model.filteredAttempts.map { it.attemptId })
        assertEquals(5, model.summary.scoreBuckets.size)

        // Flagged only -> keeps violations > 0 (a2, a3)
        vm.toggleFlaggedOnly()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("a2", "a3"), model.filteredAttempts.map { it.attemptId })

        // Search by roll "010" -> Kabir Das (a3)
        vm.onSearchQueryChange("010")
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("a3"), model.filteredAttempts.map { it.attemptId })

        // Reset filter & search; sort by Name
        vm.onSearchQueryChange("")
        vm.toggleFlaggedOnly()
        vm.selectSort(QuizResultsSort.NAME)
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("a2", "a1", "a3", "a4"), model.filteredAttempts.map { it.attemptId })

        // Sort by Roll
        vm.selectSort(QuizResultsSort.ROLL)
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("a2", "a1", "a4", "a3"), model.filteredAttempts.map { it.attemptId })

        // Sort by Time
        vm.selectSort(QuizResultsSort.TIME)
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("a3", "a2", "a1", "a4"), model.filteredAttempts.map { it.attemptId })

        // Practice and replays tab -> only replay (a5)
        vm.selectTab(QuizResultsTab.PRACTICE_AND_REPLAYS)
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("a5"), model.filteredAttempts.map { it.attemptId })

        // Questions tab exposes question stats including <30% hard question
        vm.selectTab(QuizResultsTab.QUESTIONS)
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(2, model.questionStats.size)
        assertTrue(model.questionStats[1].percentCorrect < 30)
    }

    @Test
    fun `maps forbidden and offline errors cleanly on results load`() {
        val forbiddenRepo = FakeAttemptRepository().apply {
            analyticsError = ServerErrorException(403, "Faculty can only view results for their own quizzes")
        }
        val vmForbidden = QuizResultsViewModel(forbiddenRepo)
        vmForbidden.configure("qz-other")
        assertEquals(
            UiState.Error(UiText.Resource(R.string.error_forbidden)),
            vmForbidden.screenState.value.contentState,
        )

        val offlineRepo = FakeAttemptRepository().apply {
            analyticsError = UnknownHostException("offline")
        }
        val vmOffline = QuizResultsViewModel(offlineRepo)
        vmOffline.configure("qz-other")
        assertEquals(UiState.NoInternet, vmOffline.screenState.value.contentState)
    }
}
