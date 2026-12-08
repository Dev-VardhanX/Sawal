package com.devvardhan.sawal.feature.quiz

import androidx.lifecycle.SavedStateHandle
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.model.AttemptHeader
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptQuestion
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeTimeSource
import com.devvardhan.sawal.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class LiveQuizPlayerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val baseMs = 1_765_022_400_000L // 2026-12-06T12:00:00Z

    private fun liveSession(
        nowMs: Long = baseMs,
        deadlineOffsetMs: Long = 120_000L,
        q1LimitSec: Int = 20,
        q2LimitSec: Int = 20,
        currentPos: Int = 0,
        maxViolations: Int = 3,
        q1Saved: List<String> = emptyList(),
    ): AttemptSession = AttemptSession(
        attempt = AttemptHeader(
            id = "att-live-1",
            quizId = "qz-live-1",
            startedAt = CountdownFormatter.formatUtcIso(nowMs),
            status = AttemptStatus.IN_PROGRESS,
            isReplay = false,
            countsForLeaderboard = true,
            violations = 0,
            total = 2,
            serverNow = CountdownFormatter.formatUtcIso(nowMs),
            deadline = CountdownFormatter.formatUtcIso(nowMs + deadlineOffsetMs),
            currentPosition = currentPos,
            maxViolations = maxViolations,
            totalTimeSec = (deadlineOffsetMs / 1000).toInt(),
            endsAt = CountdownFormatter.formatUtcIso(nowMs + 600_000L),
        ),
        questions = listOf(
            AttemptQuestion(
                questionId = "q-1",
                position = 0,
                body = "Live Q1",
                imagePath = null,
                type = QuestionType.SINGLE,
                selectedOptionIds = q1Saved,
                options = listOf(AttemptOption("o-1a", "1A", null), AttemptOption("o-1b", "1B", null)),
                timeLimitSec = q1LimitSec,
                shownAt = CountdownFormatter.formatUtcIso(nowMs),
            ),
            AttemptQuestion(
                questionId = "q-2",
                position = 1,
                body = "Live Q2",
                imagePath = null,
                type = QuestionType.SINGLE,
                selectedOptionIds = emptyList(),
                options = listOf(AttemptOption("o-2a", "2A", null), AttemptOption("o-2b", "2B", null)),
                timeLimitSec = q2LimitSec,
                shownAt = if (currentPos >= 1) CountdownFormatter.formatUtcIso(nowMs) else null,
            ),
        ),
    )

    @Test
    fun `state machine runs start, show_question, immediate save, next, skip, and submit`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession()
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        var model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(0, model.currentIndex)
        assertEquals(20_000L, model.questionRemainingMs)
        assertEquals(120_000L, model.totalRemainingMs)

        // Selecting option saves immediately
        vm.onSelectOption("o-1a")
        assertEquals(listOf(Triple("att-live-1", "q-1", listOf("o-1a"))), repo.saveCalls)

        // Advance forward to Q2 via show_question(1)
        vm.onNextOrSkip()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(1, model.currentIndex)
        assertTrue(model.isLastQuestion)

        // Submit without selecting Q2 (skip allowed)
        val nav = async { vm.events.first() }
        vm.onSubmit()
        val ev = nav.await() as LiveQuizPlayerEvent.NavigateToResult
        assertEquals(LiveSubmitReason.SUBMITTED, ev.reason)
        assertEquals(listOf("start", "showQuestion:0", "saveAnswer", "showQuestion:1", "submit"), repo.callOrder)
        assertEquals(listOf("att-live-1" to false), repo.submitCalls)
    }

    @Test
    fun `question timer expiry auto-advances and attempt deadline auto-submits`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession(deadlineOffsetMs = 45_000L, q1LimitSec = 10, q2LimitSec = 20)
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        // Advance past Q1's 10s timer -> auto-advances to Q2
        fakeTime.advanceBySeconds(11)
        vm.onClockTick()
        val model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(1, model.currentIndex)
        assertEquals(listOf("att-live-1" to 0, "att-live-1" to 1), repo.showQuestionCalls)

        // Advance past total attempt deadline (45s) -> auto-submits with TIME_UP
        val nav = async { vm.events.first() }
        fakeTime.advanceBySeconds(35)
        vm.onClockTick()
        val ev = nav.await() as LiveQuizPlayerEvent.NavigateToResult
        assertEquals(LiveSubmitReason.TIME_UP, ev.reason)
        assertEquals(listOf("att-live-1" to false), repo.submitCalls)
    }

    @Test
    fun `deadline already passed on resume immediately submits without waiting`() = runTest {
        val fakeTime = FakeTimeSource(baseMs + 130_000L) // Past 120s deadline!
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession(nowMs = baseMs, deadlineOffsetMs = 120_000L).copy(
                attempt = liveSession(nowMs = baseMs, deadlineOffsetMs = 120_000L).attempt.copy(
                    serverNow = CountdownFormatter.formatUtcIso(baseMs + 130_000L),
                ),
            )
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        val nav = async { vm.events.first() }
        vm.configure("qz-live-1")

        val ev = nav.await() as LiveQuizPlayerEvent.NavigateToResult
        assertEquals(LiveSubmitReason.TIME_UP, ev.reason)
        assertEquals(listOf("att-live-1" to false), repo.submitCalls)
        assertTrue(repo.showQuestionCalls.isEmpty())
    }

    @Test
    fun `resuming mid-attempt restores current position and skips completed questions`() {
        val fakeTime = FakeTimeSource(baseMs + 15_000L)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession(
                nowMs = baseMs,
                deadlineOffsetMs = 120_000L,
                currentPos = 1,
                q1Saved = listOf("o-1a"),
            ).let { s ->
                s.copy(
                    attempt = s.attempt.copy(serverNow = CountdownFormatter.formatUtcIso(baseMs + 15_000L)),
                    questions = s.questions.mapIndexed { idx, q ->
                        if (idx == 1) q.copy(shownAt = CountdownFormatter.formatUtcIso(baseMs + 10_000L)) else q
                    },
                )
            }
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        val model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(1, model.currentIndex)
        assertEquals(105_000L, model.totalRemainingMs)
        assertEquals(15_000L, model.questionRemainingMs)
        assertEquals(listOf("att-live-1" to 1), repo.showQuestionCalls)
    }

    @Test
    fun `focus loss debounces within 2s, ignores leave dialog, and auto-submits at max violations`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession(maxViolations = 2)
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        // Leave dialog open must NOT count as a violation
        vm.onRequestLeave()
        assertTrue(vm.screenState.value.showLeaveDialog)
        vm.onFocusLost()
        assertEquals(0, repo.logViolationCalls.size)
        vm.onDismissLeaveDialog()

        // Violation #1
        vm.onFocusLost()
        assertEquals(1, repo.logViolationCalls.size)
        assertEquals(1, vm.screenState.value.warningBannerViolations)

        // Rapid second focus loss after 500ms (< 2000ms debounce) ignored
        fakeTime.advanceByMillis(500)
        vm.onFocusLost()
        assertEquals(1, repo.logViolationCalls.size)

        // After 2500ms (>= 2000ms), violation #2 triggers auto-submit
        val nav = async { vm.events.first() }
        fakeTime.advanceByMillis(2500)
        vm.onFocusLost()
        val ev = nav.await() as LiveQuizPlayerEvent.NavigateToResult
        assertEquals(LiveSubmitReason.AUTO_VIOLATIONS, ev.reason)
        assertEquals(2, repo.logViolationCalls.size)
    }

    @Test
    fun `confirming Leave submits with forfeit = true`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession()
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        vm.onRequestLeave()
        val nav = async { vm.events.first() }
        vm.onConfirmLeaveAndForfeit()

        val ev = nav.await() as LiveQuizPlayerEvent.NavigateToResult
        assertEquals(LiveSubmitReason.FORFEITED, ev.reason)
        assertEquals(listOf("att-live-1" to true), repo.submitCalls)
    }

    @Test
    fun `saveAnswer retries transient network failure with Reconnecting banner and accepts server late rejection`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession()
            saveErrors.addLast(UnknownHostException("offline"))
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        vm.onSelectOption("o-1a")
        // First call failed with connectivity error -> reconnecting true, queued retry after 1s
        assertTrue(vm.screenState.value.isReconnecting)

        advanceTimeBy(1_500L)
        assertFalse(vm.screenState.value.isReconnecting)
        assertEquals(2, repo.saveCalls.size)

        // Next save receives 400 per-question time limit exceeded -> stops retrying and auto-advances
        repo.saveErrors.addLast(ServerErrorException(400, "Per-question time limit exceeded"))
        vm.onSelectOption("o-1b")
        val model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(1, model.currentIndex)
    }

    @Test
    fun `submit retries during 30s connectivity window and succeeds when connection returns`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession()
            submitErrors.addLast(UnknownHostException("offline"))
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        val nav = async { vm.events.first() }
        vm.onSubmit()
        assertTrue(vm.screenState.value.isReconnecting)

        fakeTime.advanceByMillis(2_000L)
        advanceTimeBy(2_500L)
        val ev = nav.await() as LiveQuizPlayerEvent.NavigateToResult
        assertEquals(LiveSubmitReason.SUBMITTED, ev.reason)
        assertEquals(2, repo.submitCalls.size)
        assertFalse(vm.screenState.value.isReconnecting)
    }

    @Test
    fun `LiveWindowSecurityPolicy includes both FLAG_SECURE and FLAG_KEEP_SCREEN_ON`() {
        val expected = android.view.WindowManager.LayoutParams.FLAG_SECURE or
            android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        assertEquals(expected, LiveWindowSecurityPolicy.REQUIRED_LIVE_WINDOW_FLAGS)
    }

    @Test
    fun `configuration change does not log violation, restart timers, or re-call showQuestion`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val repo = FakeAttemptRepository().apply {
            nowClockProvider = { fakeTime.nowMillis }
            nextStartSession = liveSession()
        }
        val vm = LiveQuizPlayerViewModel(SavedStateHandle(), repo, fakeTime, ServerClock(fakeTime))
        vm.configure("qz-live-1")

        assertEquals(1, repo.startCalls.size)
        assertEquals(1, repo.showQuestionCalls.size)

        fakeTime.advanceByMillis(10_000L)
        vm.onClockTick()
        val beforeRecreation = (vm.screenState.value.contentState as UiState.Content).data

        // Simulate Activity teardown/recreation (dark mode, font scale, rotation).
        vm.onFocusLost(isChangingConfigurations = true)
        vm.configure("qz-live-1")
        vm.onClockTick()

        val afterRecreation = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(0, repo.logViolationCalls.size)
        assertEquals(null, vm.screenState.value.warningBannerViolations)
        assertEquals(1, repo.startCalls.size)
        assertEquals(1, repo.showQuestionCalls.size)
        assertEquals(beforeRecreation.totalRemainingMs, afterRecreation.totalRemainingMs)
        assertEquals(beforeRecreation.questionRemainingMs, afterRecreation.questionRemainingMs)
    }
}
