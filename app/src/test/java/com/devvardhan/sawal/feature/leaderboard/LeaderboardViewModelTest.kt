package com.devvardhan.sawal.feature.leaderboard

import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.AuthSession
import com.devvardhan.sawal.domain.model.LeaderboardEntry
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeAuthRepository
import com.devvardhan.sawal.fake.FakeProfileRepository
import com.devvardhan.sawal.fake.FakeQuizRepository
import com.devvardhan.sawal.fake.FakeSubjectRepository
import com.devvardhan.sawal.fake.FakeTimeSource
import com.devvardhan.sawal.feature.quiz.LiveQuizResultViewModel
import com.devvardhan.sawal.feature.quiz.LiveSubmitReason
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class LeaderboardViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val baseMs = 1_765_022_400_000L

    private fun liveQuiz(
        endsOffsetMs: Long = 300_000L,
        visibility: LeaderboardVisibility = LeaderboardVisibility.NAMES,
    ) = QuizSummary(
        id = "qz-live-1",
        title = "OS Live Quiz",
        subjectId = "sub-1",
        unitId = null,
        kind = QuizKind.LIVE,
        shuffleQuestions = false,
        shuffleOptions = false,
        maxAttempts = null,
        status = QuizStatus.PUBLISHED,
        createdBy = "fac-1",
        questionCount = 4,
        updatedAt = "",
        startsAt = CountdownFormatter.formatUtcIso(baseMs - 300_000L),
        endsAt = CountdownFormatter.formatUtcIso(baseMs + endsOffsetMs),
        totalTimeSec = 360,
        graceMinutes = 5,
        leaderboardVisibility = visibility,
    )

    @Test
    fun `polls only while live or ended less than 5 minutes ago and detects unranked caller`() {
        val fakeTime = FakeTimeSource(baseMs)
        val quiz = liveQuiz(endsOffsetMs = 120_000L) // ends at baseMs + 2 min
        val quizRepo = FakeQuizRepository().apply { quizzesFlow.value = listOf(quiz) }
        val authRepo = FakeAuthRepository().apply {
            sessionState.value = AuthSession.SignedIn("stu-late")
        }
        val attemptRepo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            leaderboardEntries = listOf(
                LeaderboardEntry(1, "stu-1", "Alice", 4, 4, 40, ""),
            )
            historyFlow.value = listOf(
                AttemptHistoryItem("att-late", "qz-live-1", "OS Live Quiz", "OS", QuizKind.LIVE, AttemptStatus.SUBMITTED, 3, 4, "", "", false, false),
            )
        }

        val vm = LeaderboardViewModel(attemptRepo, quizRepo, authRepo, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        var model = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(model.showNotRankedBanner)
        assertTrue(vm.shouldContinuePolling())

        // Inside 5 min post-end (ends_at + 4 min = baseMs + 6 min) -> keeps polling
        fakeTime.advanceBySeconds(360)
        vm.pollTick()
        assertTrue(vm.shouldContinuePolling())
        assertEquals(2, attemptRepo.leaderboardCalls.size)

        // Past 5 min post-end (ends_at + 5 min + 1s = baseMs + 7 min 1s) -> polling stops!
        fakeTime.advanceBySeconds(61)
        vm.pollTick()
        assertFalse(vm.shouldContinuePolling())
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(model.isPollingStopped)
        // pollTick did NOT issue an extra fetch past cutoff
        assertEquals(2, attemptRepo.leaderboardCalls.size)
    }

    @Test
    fun `hidden visibility stops polling and shows hidden state, and offline initial load shows NoInternet`() {
        val fakeTime = FakeTimeSource(baseMs)
        val hiddenQuiz = liveQuiz(visibility = LeaderboardVisibility.HIDDEN)
        val quizRepo = FakeQuizRepository().apply { quizzesFlow.value = listOf(hiddenQuiz) }
        val authRepo = FakeAuthRepository()
        val attemptRepo = FakeAttemptRepository().apply {
            serverTimeIso = CountdownFormatter.formatUtcIso(baseMs)
        }

        val vmHidden = LeaderboardViewModel(attemptRepo, quizRepo, authRepo, ServerClock(fakeTime))
        vmHidden.configure("qz-live-1")
        assertFalse(vmHidden.shouldContinuePolling())
        val hiddenModel = (vmHidden.screenState.value.contentState as UiState.Content).data
        assertEquals(LeaderboardVisibility.HIDDEN, hiddenModel.visibility)

        val offlineAttempts = FakeAttemptRepository().apply {
            leaderboardError = UnknownHostException("offline")
        }
        val vmOffline = LeaderboardViewModel(
            offlineAttempts,
            FakeQuizRepository().apply { quizzesFlow.value = listOf(liveQuiz()) },
            authRepo,
            ServerClock(fakeTime),
        )
        vmOffline.configure("qz-live-1")
        assertEquals(UiState.NoInternet, vmOffline.screenState.value.contentState)
    }

    @Test
    fun `live result screen withholds score until ends_at + 30s unlock and unlocks afterward`() {
        val fakeTime = FakeTimeSource(baseMs)
        val quiz = liveQuiz(endsOffsetMs = 60_000L) // unlock at baseMs + 90s
        val quizRepo = FakeQuizRepository().apply { quizzesFlow.value = listOf(quiz) }
        val attemptRepo = FakeAttemptRepository().apply {
            serverTimeIso = CountdownFormatter.formatUtcIso(baseMs)
        }

        val vm = LiveQuizResultViewModel(
            quizRepository = quizRepo,
            attemptRepository = attemptRepo,
            subjectRepository = FakeSubjectRepository(),
            profileRepository = FakeProfileRepository(),
            serverClock = ServerClock(fakeTime),
        )
        vm.configure(
            quizId = "qz-live-1",
            attemptId = "att-1",
            reason = LiveSubmitReason.SUBMITTED,
            score = 4,
            total = 4,
            countsForLeaderboard = true,
            isReplay = false,
        )

        var state = vm.uiState.value
        assertFalse(state.answersUnlocked)
        assertNull(state.shareCardInput)
        assertEquals(90_000L, state.unlockRemainingMs)

        // At ends_at + 31s -> unlocked!
        fakeTime.advanceBySeconds(91)
        vm.onClockTick()
        state = vm.uiState.value
        assertTrue(state.answersUnlocked)
        assertNull(state.unlockRemainingMs)
        assertEquals(4, state.score)
        assertTrue(state.shareCardInput != null)
    }
}
