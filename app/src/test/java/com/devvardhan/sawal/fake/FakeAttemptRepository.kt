package com.devvardhan.sawal.fake

import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.domain.model.AttemptHeader
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptQuestion
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptReviewHeader
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.domain.model.LeaderboardEntry
import com.devvardhan.sawal.domain.model.LogViolationResult
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizResultsAnalytics
import com.devvardhan.sawal.domain.model.QuizResultsSummary
import com.devvardhan.sawal.domain.model.ReviewQuestion
import com.devvardhan.sawal.domain.model.ScoreDistributionBucket
import com.devvardhan.sawal.domain.model.ShowQuestionResult
import com.devvardhan.sawal.domain.model.SubmitAttemptResult
import com.devvardhan.sawal.domain.repository.AttemptRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant

class FakeAttemptRepository : AttemptRepository {
    val historyFlow = MutableStateFlow<List<AttemptHistoryItem>>(emptyList())

    var nextStartSession: AttemptSession? = null
    val reviewByAttemptId = mutableMapOf<String, AttemptReview>()
    val checkResults = mutableMapOf<Pair<String, String>, CheckAnswerResult>()
    val showQuestionResults = mutableMapOf<Int, ShowQuestionResult>()
    var leaderboardEntries: List<LeaderboardEntry> = emptyList()
    var serverTimeIso: String = "2026-12-06T12:00:00Z"
    var nowClockProvider: (() -> Long)? = null

    var startError: Throwable? = null
    var serverTimeError: Throwable? = null
    var showQuestionError: Throwable? = null
    var showQuestionErrors = ArrayDeque<Throwable>()
    var checkError: Throwable? = null
    var saveError: Throwable? = null
    var saveErrors = ArrayDeque<Throwable>()
    var logViolationError: Throwable? = null
    var submitError: Throwable? = null
    var submitErrors = ArrayDeque<Throwable>()
    var reviewError: Throwable? = null
    var refreshHistoryError: Throwable? = null
    var leaderboardError: Throwable? = null
    var analyticsError: Throwable? = null
    val analyticsByQuizId = mutableMapOf<String, QuizResultsAnalytics>()
    val analyticsCalls = mutableListOf<String>()

    val callOrder = mutableListOf<String>()
    val startCalls = mutableListOf<String>()
    val showQuestionCalls = mutableListOf<Pair<String, Int>>()
    val checkCalls = mutableListOf<Triple<String, String, String>>()
    val saveCalls = mutableListOf<Triple<String, String, List<String>>>()
    val logViolationCalls = mutableListOf<String>()
    val submitCalls = mutableListOf<Pair<String, Boolean>>()
    val leaderboardCalls = mutableListOf<String>()
    private var violationCounter = 0

    override suspend fun getServerTime(): String {
        callOrder += "getServerTime"
        serverTimeError?.let { throw it }
        nowClockProvider?.let { fn ->
            return Instant.ofEpochMilli(fn()).toString()
        }
        return serverTimeIso
    }

    override fun observeHistory(quizId: String?): Flow<List<AttemptHistoryItem>> =
        if (quizId == null) {
            historyFlow
        } else {
            historyFlow.map { list -> list.filter { it.quizId == quizId } }
        }

    override suspend fun refreshHistory(quizId: String?) {
        refreshHistoryError?.let { throw it }
    }

    override suspend fun start(quizId: String): AttemptSession {
        callOrder += "start"
        startCalls += quizId
        startError?.let { throw it }
        return nextStartSession ?: error("nextStartSession not configured in FakeAttemptRepository")
    }

    override suspend fun showQuestion(attemptId: String, position: Int): ShowQuestionResult {
        callOrder += "showQuestion:$position"
        showQuestionCalls += attemptId to position
        showQuestionErrors.removeFirstOrNull()?.let { throw it }
        showQuestionError?.let { throw it }
        showQuestionResults[position]?.let { return it }

        val s = nextStartSession
        val q = s?.questions?.getOrNull(position) ?: error("Question pos $position missing in fake session")
        val nowMs = nowClockProvider?.invoke()
            ?: ServerClock.parseIsoToEpochMillis(s.attempt.serverNow)
            ?: 1_765_022_400_000L
        val shownIso = q.shownAt ?: Instant.ofEpochMilli(nowMs).toString()
        val shownMs = ServerClock.parseIsoToEpochMillis(shownIso) ?: nowMs
        val attemptDlMs = ServerClock.parseIsoToEpochMillis(s.attempt.deadline)
        val qDlMs = q.timeLimitSec?.let { sec ->
            val raw = shownMs + sec * 1_000L
            if (attemptDlMs != null) minOf(raw, attemptDlMs) else raw
        }
        nextStartSession = s.copy(
            attempt = s.attempt.copy(currentPosition = position),
            questions = s.questions.mapIndexed { idx, aq ->
                if (idx == position && aq.shownAt == null) aq.copy(shownAt = shownIso) else aq
            },
        )
        return ShowQuestionResult(
            attemptId = attemptId,
            questionId = q.questionId,
            position = position,
            serverNow = Instant.ofEpochMilli(nowMs).toString(),
            shownAt = shownIso,
            timeLimitSec = q.timeLimitSec,
            questionDeadline = qDlMs?.let { Instant.ofEpochMilli(it).toString() },
            attemptDeadline = s.attempt.deadline,
        )
    }

    override suspend fun saveAnswer(
        attemptId: String,
        questionId: String,
        selectedOptionIds: List<String>,
    ) {
        callOrder += "saveAnswer"
        saveCalls += Triple(attemptId, questionId, selectedOptionIds)
        saveErrors.removeFirstOrNull()?.let { throw it }
        saveError?.let { throw it }

        // Persist into nextStartSession so a simulated process-death resume sees saved answers.
        val current = nextStartSession
        if (current != null && current.attempt.id == attemptId) {
            nextStartSession = current.copy(
                questions = current.questions.map { q ->
                    if (q.questionId == questionId) q.copy(selectedOptionIds = selectedOptionIds) else q
                },
            )
        }
    }

    override suspend fun logViolation(attemptId: String): LogViolationResult {
        callOrder += "logViolation"
        logViolationCalls += attemptId
        logViolationError?.let { throw it }
        val s = nextStartSession
        val maxV = s?.attempt?.maxViolations ?: 3
        val currentStatus = s?.attempt?.status ?: AttemptStatus.IN_PROGRESS
        if (currentStatus != AttemptStatus.IN_PROGRESS) {
            return LogViolationResult(
                attemptId = attemptId,
                violations = violationCounter,
                autoSubmitted = currentStatus == AttemptStatus.AUTO_SUBMITTED,
                status = currentStatus,
                lastViolationAt = "2026-12-06T12:00:05Z",
            )
        }
        violationCounter += 1
        val autoSubmit = violationCounter >= maxV
        val newStatus = if (autoSubmit) AttemptStatus.AUTO_SUBMITTED else AttemptStatus.IN_PROGRESS
        if (s != null) {
            nextStartSession = s.copy(
                attempt = s.attempt.copy(violations = violationCounter, status = newStatus),
            )
        }
        return LogViolationResult(
            attemptId = attemptId,
            violations = violationCounter,
            autoSubmitted = autoSubmit,
            status = newStatus,
            lastViolationAt = "2026-12-06T12:00:05Z",
        )
    }

    override suspend fun checkAnswer(
        attemptId: String,
        questionId: String,
        optionId: String,
    ): CheckAnswerResult {
        callOrder += "checkAnswer"
        checkCalls += Triple(attemptId, questionId, optionId)
        checkError?.let { throw it }
        return checkResults[questionId to optionId] ?: CheckAnswerResult(
            questionId = questionId,
            selectedOptionId = optionId,
            isCorrect = true,
            correctOptionIds = listOf(optionId),
            explanation = "Correct!",
        )
    }

    override suspend fun submit(attemptId: String, forfeit: Boolean): SubmitAttemptResult {
        callOrder += "submit"
        submitCalls += attemptId to forfeit
        submitErrors.removeFirstOrNull()?.let { throw it }
        submitError?.let { throw it }
        val quizId = nextStartSession?.attempt?.quizId ?: "qz-1"
        val total = nextStartSession?.questions?.size ?: 1
        val counts = !forfeit && (nextStartSession?.attempt?.countsForLeaderboard ?: false)
        return SubmitAttemptResult(
            attemptId = attemptId,
            quizId = quizId,
            score = 1,
            total = total,
            timeTakenSec = 25,
            submittedAt = "2026-12-06T00:01:00Z",
            status = if (forfeit) AttemptStatus.FORFEITED else AttemptStatus.SUBMITTED,
            isReplay = nextStartSession?.attempt?.isReplay ?: false,
            countsForLeaderboard = counts,
        )
    }

    override suspend fun getLeaderboard(quizId: String): List<LeaderboardEntry> {
        callOrder += "getLeaderboard"
        leaderboardCalls += quizId
        leaderboardError?.let { throw it }
        return leaderboardEntries
    }

    override suspend fun getQuizResultsAnalytics(quizId: String): QuizResultsAnalytics {
        callOrder += "getQuizResultsAnalytics"
        analyticsCalls += quizId
        analyticsError?.let { throw it }
        return analyticsByQuizId[quizId] ?: QuizResultsAnalytics(
            summary = QuizResultsSummary(
                quizId = quizId,
                quizTitle = "Sample Quiz",
                subjectName = "DBMS",
                kind = QuizKind.LIVE,
                startsAt = null,
                endsAt = null,
                totalMarks = 0,
                attemptedCount = 0,
                submittedCount = 0,
                inProgressCount = 0,
                autoSubmittedCount = 0,
                forfeitedCount = 0,
                flaggedCount = 0,
                averageScore = null,
                averagePercentage = null,
                highestScore = null,
                lowestScore = null,
                scoreBuckets = emptyList(),
            ),
            attempts = emptyList(),
            questionStats = emptyList(),
        )
    }

    override suspend fun review(attemptId: String): AttemptReview {
        reviewError?.let { throw it }
        return reviewByAttemptId[attemptId] ?: AttemptReview(
            attempt = AttemptReviewHeader(
                id = attemptId,
                quizId = "qz-1",
                quizTitle = "Sample Quiz",
                subjectName = "DBMS",
                status = AttemptStatus.SUBMITTED,
                score = 1,
                total = 2,
                timeTakenSec = 20,
                startedAt = "2026-12-06T00:00:00Z",
                submittedAt = "2026-12-06T00:00:20Z",
                isReplay = false,
            ),
            questions = listOf(
                ReviewQuestion(
                    questionId = "q-1",
                    position = 0,
                    body = "Q1",
                    imagePath = null,
                    removed = false,
                    options = listOf(AttemptOption("o-1", "A", null), AttemptOption("o-2", "B", null)),
                    selectedOptionIds = listOf("o-1"),
                    correctOptionIds = listOf("o-1"),
                    explanation = "Exp 1",
                    isCorrect = true,
                ),
                ReviewQuestion(
                    questionId = "q-2",
                    position = 1,
                    body = "Q2",
                    imagePath = null,
                    removed = false,
                    options = listOf(AttemptOption("o-3", "C", null), AttemptOption("o-4", "D", null)),
                    selectedOptionIds = emptyList(),
                    correctOptionIds = listOf("o-3"),
                    explanation = "Exp 2",
                    isCorrect = false,
                ),
            ),
        )
    }

    companion object {
        fun sampleTwoQuestionSession(attemptId: String = "att-1", quizId: String = "qz-1"): AttemptSession =
            AttemptSession(
                attempt = AttemptHeader(
                    id = attemptId,
                    quizId = quizId,
                    startedAt = "2026-12-06T00:00:00Z",
                    status = AttemptStatus.IN_PROGRESS,
                    isReplay = false,
                    countsForLeaderboard = false,
                    violations = 0,
                    total = 2,
                ),
                questions = listOf(
                    AttemptQuestion(
                        questionId = "q-1",
                        position = 0,
                        body = "Question 1",
                        imagePath = null,
                        type = QuestionType.SINGLE,
                        selectedOptionIds = emptyList(),
                        options = listOf(
                            AttemptOption("o-1a", "1A", null),
                            AttemptOption("o-1b", "1B", null),
                        ),
                    ),
                    AttemptQuestion(
                        questionId = "q-2",
                        position = 1,
                        body = "Question 2",
                        imagePath = null,
                        type = QuestionType.SINGLE,
                        selectedOptionIds = emptyList(),
                        options = listOf(
                            AttemptOption("o-2a", "2A", null),
                            AttemptOption("o-2b", "2B", null),
                        ),
                    ),
                ),
            )
    }
}
