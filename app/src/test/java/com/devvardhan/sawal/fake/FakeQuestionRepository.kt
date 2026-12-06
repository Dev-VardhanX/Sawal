package com.devvardhan.sawal.fake

import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.SaveQuestionParams
import com.devvardhan.sawal.domain.repository.QuestionRepository

class FakeQuestionRepository : QuestionRepository {
    val questions = mutableListOf<QuestionWithKey>()

    var getQuestionsError: Throwable? = null
    var getForEditError: Throwable? = null
    var createError: Throwable? = null
    var updateError: Throwable? = null
    var removeError: Throwable? = null

    val createdCalls = mutableListOf<SaveQuestionParams>()
    val updatedCalls = mutableListOf<Pair<String, SaveQuestionParams>>()
    val removedIds = mutableListOf<String>()

    var activeUserId: String = "fac-1"
    private var seq = 0

    override suspend fun getQuestionsForSubject(subjectId: String): List<Question> {
        getQuestionsError?.let { throw it }
        return questions
            .map { it.question }
            .filter { it.subjectId == subjectId && !it.removed }
    }

    override suspend fun getQuestionsForUnit(subjectId: String, unitId: String): List<Question> {
        getQuestionsError?.let { throw it }
        return questions
            .map { it.question }
            .filter { it.subjectId == subjectId && it.unitId == unitId && !it.removed }
    }

    override suspend fun getQuestionForEdit(questionId: String): QuestionWithKey {
        getForEditError?.let { throw it }
        return questions.first { it.question.id == questionId }
    }

    override suspend fun createQuestion(params: SaveQuestionParams): QuestionWithKey {
        createError?.let { throw it }
        createdCalls += params
        val qId = "q-${++seq}"
        val options = params.options.mapIndexed { index, opt ->
            QuestionOption(
                id = "$qId-opt-$index",
                questionId = qId,
                body = opt.body,
                imagePath = opt.imagePath,
                position = index,
            )
        }
        val created = QuestionWithKey(
            question = Question(
                id = qId,
                subjectId = params.subjectId,
                unitId = params.unitId,
                body = params.body,
                imagePath = params.imagePath,
                type = QuestionType.SINGLE,
                timeLimitSec = params.timeLimitSec,
                lockOptionOrder = params.lockOptionOrder,
                createdBy = activeUserId,
                removed = false,
                updatedAt = "2026-12-06T00:00:00Z",
                options = options,
            ),
            correctOptionIds = listOf(options[params.correctIndex].id),
            explanation = params.explanation,
        )
        questions.add(0, created)
        return created
    }

    override suspend fun updateQuestion(questionId: String, params: SaveQuestionParams): QuestionWithKey {
        updateError?.let { throw it }
        updatedCalls += questionId to params
        val idx = questions.indexOfFirst { it.question.id == questionId }
        val existing = questions[idx]
        val options = params.options.mapIndexed { index, opt ->
            QuestionOption(
                id = opt.existingId ?: "$questionId-opt-$index",
                questionId = questionId,
                body = opt.body,
                imagePath = opt.imagePath,
                position = index,
            )
        }
        val updated = existing.copy(
            question = existing.question.copy(
                unitId = params.unitId,
                body = params.body,
                imagePath = params.imagePath,
                timeLimitSec = params.timeLimitSec,
                lockOptionOrder = params.lockOptionOrder,
                options = options,
            ),
            correctOptionIds = listOf(options[params.correctIndex].id),
            explanation = params.explanation,
        )
        questions[idx] = updated
        return updated
    }

    override suspend fun removeQuestion(questionId: String) {
        removeError?.let { throw it }
        removedIds += questionId
        val idx = questions.indexOfFirst { it.question.id == questionId }
        if (idx >= 0) {
            val current = questions[idx]
            questions[idx] = current.copy(question = current.question.copy(removed = true))
        }
    }
}
