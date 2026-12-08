package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.QuizEditDetail
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.SaveQuizParams
import kotlinx.coroutines.flow.Flow

interface QuizRepository {
    fun observeQuizzes(subjectId: String): Flow<List<QuizSummary>>

    fun observePublishedLiveQuizzes(): Flow<List<QuizSummary>>

    fun observeAllQuizzes(): Flow<List<QuizSummary>>

    fun observeQuiz(quizId: String): Flow<QuizSummary?>

    suspend fun refreshQuizzes(subjectId: String)

    suspend fun refreshPublishedLiveQuizzes()

    suspend fun refreshAllQuizzes()

    suspend fun getQuizForEdit(quizId: String): QuizEditDetail

    suspend fun createQuiz(params: SaveQuizParams): QuizEditDetail

    suspend fun updateQuiz(quizId: String, params: SaveQuizParams): QuizEditDetail

    suspend fun setQuizStatus(quizId: String, subjectId: String, status: QuizStatus)

    suspend fun deleteQuiz(quizId: String, subjectId: String)
}
