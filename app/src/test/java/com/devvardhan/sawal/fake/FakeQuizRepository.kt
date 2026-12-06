package com.devvardhan.sawal.fake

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

    override fun observeQuiz(quizId: String): Flow<QuizSummary?> =
        quizzesFlow.map { list -> list.firstOrNull { it.id == quizId } }

    override suspend fun refreshQuizzes(subjectId: String) {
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
        val summary = QuizSummary(
            id = id,
            title = QuizRules.normalizeTitle(params.title),
            subjectId = params.subjectId,
            unitId = params.unitId,
            kind = QuizKind.OPEN,
            shuffleQuestions = params.shuffleQuestions,
            shuffleOptions = params.shuffleOptions,
            maxAttempts = params.maxAttempts,
            status = QuizStatus.DRAFT,
            createdBy = activeUserId,
            questionCount = params.questionIds.size,
            updatedAt = "2026-12-06T00:00:00Z",
        )
        questionIdsByQuizId[id] = params.questionIds
        quizzesFlow.value = listOf(summary) + quizzesFlow.value
        return QuizEditDetail(summary, params.questionIds, hasAttempts = false)
    }

    override suspend fun updateQuiz(quizId: String, params: SaveQuizParams): QuizEditDetail {
        updateError?.let { throw it }
        updatedCalls += quizId to params
        val current = quizzesFlow.value.first { it.id == quizId }
        val updated = current.copy(
            title = QuizRules.normalizeTitle(params.title),
            unitId = params.unitId,
            shuffleQuestions = params.shuffleQuestions,
            shuffleOptions = params.shuffleOptions,
            maxAttempts = params.maxAttempts,
            questionCount = params.questionIds.size,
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
        questionIdsByQuizId.remove(quizId)
        quizzesFlow.value = quizzesFlow.value.filterNot { it.id == quizId }
    }
}
