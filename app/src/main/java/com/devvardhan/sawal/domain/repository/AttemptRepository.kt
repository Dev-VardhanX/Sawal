package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptReview
import com.devvardhan.sawal.domain.model.AttemptSession
import com.devvardhan.sawal.domain.model.CheckAnswerResult
import com.devvardhan.sawal.domain.model.LeaderboardEntry
import com.devvardhan.sawal.domain.model.LogViolationResult
import com.devvardhan.sawal.domain.model.QuizResultsAnalytics
import com.devvardhan.sawal.domain.model.ShowQuestionResult
import com.devvardhan.sawal.domain.model.SubmitAttemptResult
import kotlinx.coroutines.flow.Flow

interface AttemptRepository {
    fun observeHistory(quizId: String? = null): Flow<List<AttemptHistoryItem>>

    suspend fun refreshHistory(quizId: String? = null)

    suspend fun getServerTime(): String

    suspend fun start(quizId: String): AttemptSession

    suspend fun showQuestion(attemptId: String, position: Int): ShowQuestionResult

    suspend fun saveAnswer(
        attemptId: String,
        questionId: String,
        selectedOptionIds: List<String>,
    )

    suspend fun logViolation(attemptId: String): LogViolationResult

    suspend fun checkAnswer(
        attemptId: String,
        questionId: String,
        optionId: String,
    ): CheckAnswerResult

    suspend fun submit(
        attemptId: String,
        forfeit: Boolean = false,
    ): SubmitAttemptResult

    suspend fun review(attemptId: String): AttemptReview

    suspend fun getLeaderboard(quizId: String): List<LeaderboardEntry>

    suspend fun getQuizResultsAnalytics(quizId: String): QuizResultsAnalytics
}
