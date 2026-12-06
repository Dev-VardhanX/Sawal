package com.devvardhan.sawal.domain.util

import androidx.lifecycle.SavedStateHandle
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.time.CountdownFormatter
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.data.local.entity.QuizEntity
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeQuestionRepository
import com.devvardhan.sawal.fake.FakeQuizRepository
import com.devvardhan.sawal.fake.FakeTimeSource
import com.devvardhan.sawal.fake.FakeUnitRepository
import com.devvardhan.sawal.feature.quiz.QuizBuilderEvent
import com.devvardhan.sawal.feature.quiz.QuizBuilderViewModel
import com.devvardhan.sawal.feature.quiz.StudentQuizDetailViewModel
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
class QuizRulesLiveTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val baseMs = 1_765_022_400_000L // 2026-12-06T12:00:00Z

    private fun sampleLiveQuiz(
        startsOffsetMs: Long = 120_000L,
        endsOffsetMs: Long = 720_000L,
        status: QuizStatus = QuizStatus.PUBLISHED,
        graceMin: Int = 5,
    ): QuizSummary = QuizSummary(
        id = "qz-live-1",
        title = "OS Live Quiz",
        subjectId = "sub-1",
        unitId = null,
        kind = QuizKind.LIVE,
        shuffleQuestions = true,
        shuffleOptions = true,
        maxAttempts = null,
        status = status,
        createdBy = "fac-1",
        questionCount = 4,
        updatedAt = "",
        startsAt = CountdownFormatter.formatUtcIso(baseMs + startsOffsetMs),
        endsAt = CountdownFormatter.formatUtcIso(baseMs + endsOffsetMs),
        totalTimeSec = 360,
        defaultTimePerQuestionSec = 20,
        maxViolations = 3,
        graceMinutes = graceMin,
        leaderboardVisibility = LeaderboardVisibility.NAMES,
    )

    private fun q(id: String, timeLimitSec: Int? = null): Question = Question(
        id = id,
        subjectId = "sub-1",
        unitId = "u-1",
        body = "Stem $id",
        imagePath = null,
        type = QuestionType.SINGLE,
        timeLimitSec = timeLimitSec,
        lockOptionOrder = false,
        createdBy = "fac-1",
        removed = false,
        updatedAt = "",
        options = listOf(
            QuestionOption("$id-a", id, "A", null, 0),
            QuestionOption("$id-b", id, "B", null, 1),
        ),
    )

    @Test
    fun `classifies Draft, Upcoming, Live now, Ended, and Archived and checks grace & unlock`() {
        assertEquals(QuizDisplayState.DRAFT, QuizRules.classify(sampleLiveQuiz(status = QuizStatus.DRAFT), baseMs))
        assertEquals(QuizDisplayState.ARCHIVED, QuizRules.classify(sampleLiveQuiz(status = QuizStatus.ARCHIVED), baseMs))

        val quiz = sampleLiveQuiz(startsOffsetMs = 60_000L, endsOffsetMs = 660_000L, graceMin = 5)
        // Before start -> Upcoming
        assertEquals(QuizDisplayState.UPCOMING, QuizRules.classify(quiz, baseMs))
        assertFalse(QuizRules.isWithinRankingGrace(quiz, baseMs))

        // Inside grace (start + 2 min)
        assertEquals(QuizDisplayState.LIVE_NOW, QuizRules.classify(quiz, baseMs + 180_000L))
        assertTrue(QuizRules.isWithinRankingGrace(quiz, baseMs + 180_000L))
        assertEquals(3, QuizRules.remainingGraceMinutesCeil(quiz, baseMs + 180_000L))

        // Inside live window but after grace (start + 7 min)
        assertEquals(QuizDisplayState.LIVE_NOW, QuizRules.classify(quiz, baseMs + 480_000L))
        assertFalse(QuizRules.isWithinRankingGrace(quiz, baseMs + 480_000L))

        // Ended, before +30s unlock
        assertEquals(QuizDisplayState.ENDED, QuizRules.classify(quiz, baseMs + 675_000L))
        assertFalse(QuizRules.isAnswersUnlocked(quiz, baseMs + 675_000L))

        // Ended, after +30s unlock
        assertEquals(QuizDisplayState.ENDED, QuizRules.classify(quiz, baseMs + 695_000L))
        assertTrue(QuizRules.isAnswersUnlocked(quiz, baseMs + 695_000L))
    }

    @Test
    fun `validateLive enforces future start, end after start, timing rule, window cap, violations, and grace`() {
        val timedQ = q("q1", timeLimitSec = 25)
        val untimedQ = q("q2", timeLimitSec = null)

        // Past start + end before start + no timing rule + bad violations + bad grace
        val errs = QuizRules.validateLive(
            title = "Live Test",
            questionIds = listOf("q1", "q2"),
            selectedQuestions = listOf(timedQ, untimedQ),
            startsAtMillis = baseMs - 60_000L,
            endsAtMillis = baseMs - 120_000L,
            totalTimeMinutesRaw = "",
            defaultQuestionTimeSecRaw = "",
            maxViolationsRaw = "11",
            graceMinutesRaw = "35",
            requireFutureStart = true,
            nowMillis = baseMs,
        )
        assertTrue(QuizRules.StartMustBeFuture in errs)
        assertTrue(QuizRules.EndBeforeStart in errs)
        assertTrue(QuizRules.MissingTimingRule in errs)
        assertTrue(QuizRules.InvalidMaxViolations in errs)
        assertTrue(QuizRules.InvalidGraceMinutes in errs)

        // Total time > window length rejected
        val tooLong = QuizRules.validateLive(
            title = "Live Test",
            questionIds = listOf("q1"),
            selectedQuestions = listOf(timedQ),
            startsAtMillis = baseMs + 60_000L,
            endsAtMillis = baseMs + 120_000L, // 1 min window
            totalTimeMinutesRaw = "5", // 5 min > 1 min
            defaultQuestionTimeSecRaw = "",
            maxViolationsRaw = "3",
            graceMinutesRaw = "5",
            requireFutureStart = true,
            nowMillis = baseMs,
        )
        assertTrue(QuizRules.TotalTimeExceedsWindow in tooLong)

        // Per-question-only timing when every question has timeLimitSec succeeds with no totalTime
        val validPerQ = QuizRules.validateLive(
            title = "Live Test",
            questionIds = listOf("q1"),
            selectedQuestions = listOf(timedQ),
            startsAtMillis = baseMs + 60_000L,
            endsAtMillis = baseMs + 660_000L,
            totalTimeMinutesRaw = "",
            defaultQuestionTimeSecRaw = "",
            maxViolationsRaw = "3",
            graceMinutesRaw = "5",
            requireFutureStart = true,
            nowMillis = baseMs,
        )
        assertTrue(validPerQ.isEmpty())
    }

    @Test
    fun `live quiz builder locks schedule and questions after start while keeping title and visibility editable`() = runTest {
        val fakeTime = FakeTimeSource(baseMs)
        val serverClock = ServerClock(fakeTime)
        val liveQuiz = sampleLiveQuiz(startsOffsetMs = -60_000L, endsOffsetMs = 600_000L) // already started!
        val quizRepo = FakeQuizRepository().apply {
            quizzesFlow.value = listOf(liveQuiz)
            questionIdsByQuizId["qz-live-1"] = listOf("q-1", "q-2")
        }
        val questionRepo = FakeQuestionRepository().apply {
            questions += listOf(
                QuestionWithKey(q("q-1", 20), listOf("q-1-a"), null),
                QuestionWithKey(q("q-2", 20), listOf("q-2-a"), null),
                QuestionWithKey(q("q-3", 20), listOf("q-3-a"), null),
            )
        }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(SubjectUnit("u-1", "sub-1", "Unit 1", 0))
        }
        val attemptRepo = FakeAttemptRepository().apply {
            serverTimeIso = CountdownFormatter.formatUtcIso(baseMs)
        }

        val vm = QuizBuilderViewModel(quizRepo, questionRepo, unitRepo, attemptRepo, serverClock)
        vm.configure("sub-1", "qz-live-1", "fac-1")

        assertTrue(vm.uiState.value.isLiveScheduleAndQuestionsLocked)
        assertTrue(vm.uiState.value.isQuestionSetLocked)

        // Attempted edits to locked fields are ignored
        vm.onToggleQuestion("q-3")
        vm.onTotalTimeMinutesChange("25")
        assertEquals(listOf("q-1", "q-2"), vm.uiState.value.selectedQuestionIds)
        assertEquals("6", vm.uiState.value.totalTimeMinutesInput)

        // Title and visibility still save
        val ev = async { vm.events.first() }
        vm.onTitleChange("OS Live Renamed")
        vm.onLeaderboardVisibilitySelected(LeaderboardVisibility.INITIALS)
        vm.onSave(publish = false)

        assertEquals(1, quizRepo.updatedCalls.size)
        val savedParams = quizRepo.updatedCalls.single().second
        assertEquals("OS Live Renamed", savedParams.title)
        assertEquals(LeaderboardVisibility.INITIALS, savedParams.leaderboardVisibility)
        assertEquals(QuizBuilderEvent.NavigateBackWithRefresh, ev.await())
    }

    @Test
    fun `student quiz detail reflects Upcoming, Live grace, Live unranked, and Ended unlock transitions`() {
        val fakeTime = FakeTimeSource(baseMs)
        val serverClock = ServerClock(fakeTime)
        val quiz = sampleLiveQuiz(startsOffsetMs = 120_000L, endsOffsetMs = 720_000L, graceMin = 5)
        val quizRepo = FakeQuizRepository().apply { quizzesFlow.value = listOf(quiz) }
        val attemptRepo = FakeAttemptRepository().apply {
            serverTimeIso = CountdownFormatter.formatUtcIso(baseMs)
        }

        val vm = StudentQuizDetailViewModel(quizRepo, attemptRepo, serverClock)
        vm.configure(quiz.id)

        // t = start - 2 min -> Upcoming
        var model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(QuizDisplayState.UPCOMING, model.displayState)
        assertEquals(120_000L, model.countdownToStartMs)

        // Advance inside grace (t = start + 1 min)
        fakeTime.advanceBySeconds(180)
        vm.onClockTick()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(QuizDisplayState.LIVE_NOW, model.displayState)
        assertTrue(model.withinRankingGrace)
        assertEquals(4, model.remainingGraceMinutes)

        // Advance past grace (t = start + 6 min)
        fakeTime.advanceBySeconds(300)
        vm.onClockTick()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(QuizDisplayState.LIVE_NOW, model.displayState)
        assertFalse(model.withinRankingGrace)

        // Advance past ends_at into 30s lock (t = ends_at + 10s)
        fakeTime.advanceBySeconds(250)
        vm.onClockTick()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(QuizDisplayState.ENDED, model.displayState)
        assertFalse(model.answersUnlocked)
        assertEquals(20_000L, model.countdownToUnlockMs)

        // Advance past ends_at + 30s
        fakeTime.advanceBySeconds(25)
        vm.onClockTick()
        model = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(QuizDisplayState.ENDED, model.displayState)
        assertTrue(model.answersUnlocked)
    }

    @Test
    fun `room QuizEntity stores summary & schedule metadata only and never caches question content`() {
        val fieldNames = QuizEntity::class.java.declaredFields
            .map { it.name.lowercase() }
            .toSet()

        assertFalse(fieldNames.any { it.contains("body") || it.contains("stem") })
        assertFalse(fieldNames.any { it.contains("optiontext") || it.contains("optionsjson") || it == "options" })
        assertFalse(fieldNames.any { it.contains("correct") || it.contains("answer") })
        assertFalse(fieldNames.any { it.contains("explanation") })
        assertTrue("startsAt" in QuizEntity::class.java.declaredFields.map { it.name })
        assertTrue("endsAt" in QuizEntity::class.java.declaredFields.map { it.name })
    }
}
