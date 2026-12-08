package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizEditDetail
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.SaveQuizParams
import com.devvardhan.sawal.domain.repository.QuizRepository
import com.devvardhan.sawal.domain.util.QuizRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeQuizRepository : QuizRepository {
    val quizzesFlow = MutableStateFlow<List<QuizSummary>>(emptyList())
    val questionIdsByQuizId = mutableMapOf<String, List<String>>()
    val attemptedQuizIds = mutableSetOf<String>()

    var refreshError: Throwable? = null
    var refreshLiveError: Throwable? = null
    var getForEditError: Throwable? = null
    var createError: Throwable? = null
    var updateError: Throwable? = null
    var statusError: Throwable? = null
    var deleteError: Throwable? = null

    val createdCalls = mutableListOf<SaveQuizParams>()
    val updatedCalls = mutableListOf<Pair<String, SaveQuizParams>>()
    val statusTransitions = mutableListOf<Pair<String, QuizStatus>>()
    val deletedIds = mutableListOf<String>()

    var activeUserId: String = "fac-1"
    private var seq = 0

    override fun observeQuizzes(subjectId: String): Flow<List<QuizSummary>> =
        quizzesFlow.map { list -> list.filter { it.subjectId == subjectId } }

    override fun observePublishedLiveQuizzes(): Flow<List<QuizSummary>> =
        quizzesFlow.map { list ->
            list.filter { it.kind == QuizKind.LIVE && it.status == QuizStatus.PUBLISHED }
        }

    override fun observeAllQuizzes(): Flow<List<QuizSummary>> = quizzesFlow

    override fun observeQuiz(quizId: String): Flow<QuizSummary?> =
        quizzesFlow.map { list -> list.firstOrNull { it.id == quizId } }

    override suspend fun refreshQuizzes(subjectId: String) {
        refreshError?.let { throw it }
    }

    override suspend fun refreshPublishedLiveQuizzes() {
        refreshLiveError?.let { throw it }
    }

    override suspend fun refreshAllQuizzes() {
        refreshError?.let { throw it }
    }

    override suspend fun getQuizForEdit(quizId: String): QuizEditDetail {
        getForEditError?.let { throw it }
        val quiz = quizzesFlow.value.first { it.id == quizId }
        return QuizEditDetail(
            quiz = quiz,
            questionIds = questionIdsByQuizId[quizId].orEmpty(),
            hasAttempts = quizId in attemptedQuizIds,
        )
    }

    override suspend fun createQuiz(params: SaveQuizParams): QuizEditDetail {
        createError?.let { throw it }
        createdCalls += params
        val id = "qz-${++seq}"
        val isLive = params.kind == QuizKind.LIVE
        val summary = QuizSummary(
            id = id,
            title = QuizRules.normalizeTitle(params.title),
            subjectId = params.subjectId,
            unitId = params.unitId,
            kind = params.kind,
            shuffleQuestions = params.shuffleQuestions,
            shuffleOptions = params.shuffleOptions,
            maxAttempts = if (isLive) null else params.maxAttempts,
            status = QuizStatus.DRAFT,
            createdBy = activeUserId,
            questionCount = params.questionIds.size,
            updatedAt = "2026-12-06T00:00:00Z",
            startsAt = if (isLive) params.startsAt else null,
            endsAt = if (isLive) params.endsAt else null,
            totalTimeSec = if (isLive) params.totalTimeSec else null,
            defaultTimePerQuestionSec = if (isLive) params.defaultTimePerQuestionSec else null,
            maxViolations = if (isLive) (params.maxViolations ?: QuizRules.DEFAULT_MAX_VIOLATIONS) else null,
            graceMinutes = if (isLive) (params.graceMinutes ?: QuizRules.DEFAULT_GRACE_MINUTES) else 5,
            leaderboardVisibility = if (isLive) {
                params.leaderboardVisibility ?: LeaderboardVisibility.NAMES
            } else {
                LeaderboardVisibility.NAMES
            },
        )
        questionIdsByQuizId[id] = params.questionIds
        quizzesFlow.value = listOf(summary) + quizzesFlow.value
        return QuizEditDetail(summary, params.questionIds, hasAttempts = false)
    }

    override suspend fun updateQuiz(quizId: String, params: SaveQuizParams): QuizEditDetail {
        updateError?.let { throw it }
        updatedCalls += quizId to params
        val current = quizzesFlow.value.first { it.id == quizId }
        val isLive = current.kind == QuizKind.LIVE
        val updated = current.copy(
            title = QuizRules.normalizeTitle(params.title),
            unitId = params.unitId,
            shuffleQuestions = params.shuffleQuestions,
            shuffleOptions = params.shuffleOptions,
            maxAttempts = if (isLive) null else params.maxAttempts,
            questionCount = params.questionIds.size,
            startsAt = if (isLive) params.startsAt ?: current.startsAt else null,
            endsAt = if (isLive) params.endsAt ?: current.endsAt else null,
            totalTimeSec = if (isLive) params.totalTimeSec else null,
            defaultTimePerQuestionSec = if (isLive) params.defaultTimePerQuestionSec else null,
            maxViolations = if (isLive) (params.maxViolations ?: current.maxViolations) else null,
            graceMinutes = if (isLive) (params.graceMinutes ?: current.graceMinutes) else 5,
            leaderboardVisibility = if (isLive) {
                params.leaderboardVisibility ?: current.leaderboardVisibility
            } else {
                LeaderboardVisibility.NAMES
            },
        )
        questionIdsByQuizId[quizId] = params.questionIds
        quizzesFlow.value = quizzesFlow.value.map { if (it.id == quizId) updated else it }
        return QuizEditDetail(updated, params.questionIds, hasAttempts = quizId in attemptedQuizIds)
    }

    override suspend fun setQuizStatus(quizId: String, subjectId: String, status: QuizStatus) {
        statusError?.let { throw it }
        statusTransitions += quizId to status
        quizzesFlow.value = quizzesFlow.value.map {
            if (it.id == quizId) it.copy(status = status) else it
        }
    }

    override suspend fun deleteQuiz(quizId: String, subjectId: String) {
        deleteError?.let { throw it }
        deletedIds += quizId
        quizzesFlow.value = quizzesFlow.value.filterNot { it.id == quizId }
    }
}
