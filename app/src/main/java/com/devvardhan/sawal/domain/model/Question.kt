package com.devvardhan.sawal.domain.model

enum class QuestionType(val wireValue: String) {
    SINGLE("single"),
    MULTI("multi"),
    TRUE_FALSE("truefalse"),
    ;

    companion object {
        fun fromWire(value: String): QuestionType =
            entries.firstOrNull { it.wireValue == value.lowercase() } ?: SINGLE
    }
}

data class QuestionOption(
    val id: String,
    val questionId: String,
    val body: String?,
    val imagePath: String?,
    val position: Int,
)

data class Question(
    val id: String,
    val subjectId: String,
    val unitId: String?,
    val body: String?,
    val imagePath: String?,
    val type: QuestionType,
    val timeLimitSec: Int?,
    val lockOptionOrder: Boolean,
    val createdBy: String,
    val removed: Boolean,
    val updatedAt: String,
    val options: List<QuestionOption>,
)

data class QuestionWithKey(
    val question: Question,
    val correctOptionIds: List<String>,
    val explanation: String?,
)

data class QuestionOptionDraftInput(
    val existingId: String? = null,
    val body: String?,
    val imagePath: String?,
)

data class SaveQuestionParams(
    val subjectId: String,
    val unitId: String?,
    val body: String?,
    val imagePath: String?,
    val options: List<QuestionOptionDraftInput>,
    val correctIndex: Int,
    val explanation: String?,
    val timeLimitSec: Int?,
    val lockOptionOrder: Boolean,
)
