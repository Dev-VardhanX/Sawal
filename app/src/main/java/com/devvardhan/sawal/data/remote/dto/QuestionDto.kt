package com.devvardhan.sawal.data.remote.dto

import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class QuestionOptionDto(
    val id: String,
    @SerialName("question_id")
    val questionId: String? = null,
    val body: String? = null,
    @SerialName("image_url")
    val imageUrl: String? = null,
    val position: Int,
) {
    fun toDomain(fallbackQuestionId: String): QuestionOption = QuestionOption(
        id = id,
        questionId = questionId ?: fallbackQuestionId,
        body = body,
        imagePath = imageUrl,
        position = position,
    )
}

@Serializable
data class QuestionDto(
    val id: String,
    @SerialName("subject_id")
    val subjectId: String,
    @SerialName("unit_id")
    val unitId: String? = null,
    val body: String? = null,
    @SerialName("image_url")
    val imageUrl: String? = null,
    val type: String = "single",
    @SerialName("time_limit_sec")
    val timeLimitSec: Int? = null,
    @SerialName("lock_option_order")
    val lockOptionOrder: Boolean = false,
    @SerialName("created_by")
    val createdBy: String,
    val removed: Boolean = false,
    @SerialName("updated_at")
    val updatedAt: String = "",
    @SerialName("quiz_options")
    val options: List<QuestionOptionDto> = emptyList(),
) {
    fun toDomain(): Question = Question(
        id = id,
        subjectId = subjectId,
        unitId = unitId,
        body = body,
        imagePath = imageUrl,
        type = QuestionType.fromWire(type),
        timeLimitSec = timeLimitSec,
        lockOptionOrder = lockOptionOrder,
        createdBy = createdBy,
        removed = removed,
        updatedAt = updatedAt,
        options = options
            .sortedBy { it.position }
            .map { it.toDomain(fallbackQuestionId = id) },
    )
}

@Serializable
data class QuestionAnswerKeyDto(
    @SerialName("question_id")
    val questionId: String,
    @SerialName("correct_option_ids")
    val correctOptionIds: List<String>,
    val explanation: String? = null,
)

@Serializable
data class QuestionWithKeyRpcDto(
    val id: String,
    @SerialName("subject_id")
    val subjectId: String,
    @SerialName("unit_id")
    val unitId: String? = null,
    val body: String? = null,
    @SerialName("image_url")
    val imageUrl: String? = null,
    val type: String = "single",
    @SerialName("time_limit_sec")
    val timeLimitSec: Int? = null,
    @SerialName("lock_option_order")
    val lockOptionOrder: Boolean = false,
    @SerialName("created_by")
    val createdBy: String,
    val removed: Boolean = false,
    @SerialName("updated_at")
    val updatedAt: String = "",
    val options: List<QuestionOptionDto> = emptyList(),
    @SerialName("correct_option_ids")
    val correctOptionIds: List<String> = emptyList(),
    val explanation: String? = null,
) {
    fun toDomain(): QuestionWithKey = QuestionWithKey(
        question = Question(
            id = id,
            subjectId = subjectId,
            unitId = unitId,
            body = body,
            imagePath = imageUrl,
            type = QuestionType.fromWire(type),
            timeLimitSec = timeLimitSec,
            lockOptionOrder = lockOptionOrder,
            createdBy = createdBy,
            removed = removed,
            updatedAt = updatedAt,
            options = options
                .sortedBy { it.position }
                .map { it.toDomain(fallbackQuestionId = id) },
        ),
        correctOptionIds = correctOptionIds,
        explanation = explanation,
    )
}
