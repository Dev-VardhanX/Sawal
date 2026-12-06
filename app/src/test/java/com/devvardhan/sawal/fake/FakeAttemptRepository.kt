package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.model.AttemptHeader
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptOption
import com.devvardhan.sawal.domain.model.AttemptQuestion
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptReviewHeader
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.ReviewQuestion
import com.devvardhan.sawal.domain.model.SubmitAttemptResult
import com.devvardhan.sawal.domain.repository.AttemptRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeAttemptRepository : AttemptRepository {
    val historyFlow = MutableStateFlow<List<AttemptHistoryItem>>(emptyList())

    var nextStartSession: AttemptSession? = null
    val reviewByAttemptId = mutableMapOf<String, AttemptReview>()
    val checkResults = mutableMapOf<Pair<String, String>, CheckAnswerResult>()

    var startError: Throwable? = null
    var checkError: Throwable? = null
    var saveError: Throwable? = null
    var submitError: Throwable? = null
    var reviewError: Throwable? = null
    var refreshHistoryError: Throwable? = null

    val callOrder = mutableListOf<String>()
    val startCalls = mutableListOf<String>()
    val checkCalls = mutableListOf<Triple<String, String, String>>()
    val saveCalls = mutableListOf<Triple<String, String, List<String>>>()
    val submitCalls = mutableListOf<Pair<String, Boolean>>()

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

    override suspend fun saveAnswer(
        attemptId: String,
        questionId: String,
        selectedOptionIds: List<String>,
    ) {
        callOrder += "saveAnswer"
        saveCalls += Triple(attemptId, questionId, selectedOptionIds)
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
        submitError?.let { throw it }
        val quizId = nextStartSession?.attempt?.quizId ?: "qz-1"
        val total = nextStartSession?.questions?.size ?: 1
        return SubmitAttemptResult(
            attemptId = attemptId,
            quizId = quizId,
            score = 1,
            total = total,
            timeTakenSec = 25,
            submittedAt = "2026-12-06T00:01:00Z",
            status = if (forfeit) AttemptStatus.FORFEITED else AttemptStatus.SUBMITTED,
            isReplay = false,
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
