package com.devvardhan.sawal.domain.repository

import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.SaveQuestionParams

interface QuestionRepository {
    suspend fun getQuestionsForSubject(subjectId: String): List<Question>

    suspend fun getQuestionsForUnit(subjectId: String, unitId: String): List<Question>

    suspend fun getQuestionForEdit(questionId: String): QuestionWithKey

    suspend fun createQuestion(params: SaveQuestionParams): QuestionWithKey

    suspend fun updateQuestion(questionId: String, params: SaveQuestionParams): QuestionWithKey

    suspend fun removeQuestion(questionId: String)
}
