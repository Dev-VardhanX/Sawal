package com.devvardhan.sawal.data.remote.dto

import com.devvardhan.sawal.data.local.entity.AttemptHistoryEntity
import com.devvardhan.sawal.domain.model.AttemptHeader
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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AttemptOptionDto(
    val id: String,
    val body: String? = null,
    @SerialName("image_url")
    val imageUrl: String? = null,
) {
    fun toDomain(): AttemptOption = AttemptOption(
        id = id,
        body = body,
        imagePath = imageUrl,
    )
}

@Serializable
data class AttemptHeaderDto(
    val id: String,
    @SerialName("quiz_id")
    val quizId: String,
    @SerialName("started_at")
    val startedAt: String,
    val status: String,
    @SerialName("is_replay")
    val isReplay: Boolean = false,
    @SerialName("counts_for_leaderboard")
    val countsForLeaderboard: Boolean = false,
    val violations: Int = 0,
    val total: Int = 0,
) {
    fun toDomain(): AttemptHeader = AttemptHeader(
        id = id,
        quizId = quizId,
        startedAt = startedAt,
        status = AttemptStatus.fromWire(status),
        isReplay = isReplay,
        countsForLeaderboard = countsForLeaderboard,
        violations = violations,
        total = total,
    )
}

@Serializable
data class AttemptQuestionDto(
    @SerialName("question_id")
    val questionId: String,
    val position: Int,
    val body: String? = null,
    @SerialName("image_url")
    val imageUrl: String? = null,
    val type: String = "single",
    @SerialName("selected_option_ids")
    val selectedOptionIds: List<String> = emptyList(),
    val options: List<AttemptOptionDto> = emptyList(),
) {
    fun toDomain(): AttemptQuestion = AttemptQuestion(
        questionId = questionId,
        position = position,
        body = body,
        imagePath = imageUrl,
        type = QuestionType.fromWire(type),
        selectedOptionIds = selectedOptionIds,
        options = options.map { it.toDomain() },
    )
}

@Serializable
data class AttemptSessionDto(
    val attempt: AttemptHeaderDto,
    val questions: List<AttemptQuestionDto> = emptyList(),
) {
    fun toDomain(): AttemptSession = AttemptSession(
        attempt = attempt.toDomain(),
        questions = questions.sortedBy { it.position }.map { it.toDomain() },
    )
}

@Serializable
data class CheckAnswerDto(
    @SerialName("question_id")
    val questionId: String,
    @SerialName("selected_option_id")
    val selectedOptionId: String,
    @SerialName("is_correct")
    val isCorrect: Boolean,
    @SerialName("correct_option_ids")
    val correctOptionIds: List<String> = emptyList(),
    val explanation: String? = null,
) {
    fun toDomain(): CheckAnswerResult = CheckAnswerResult(
        questionId = questionId,
        selectedOptionId = selectedOptionId,
        isCorrect = isCorrect,
        correctOptionIds = correctOptionIds,
        explanation = explanation,
    )
}

@Serializable
data class SubmitAttemptDto(
    @SerialName("attempt_id")
    val attemptId: String,
    @SerialName("quiz_id")
    val quizId: String,
    val score: Int = 0,
    val total: Int = 0,
    @SerialName("time_taken_sec")
    val timeTakenSec: Int = 0,
    @SerialName("submitted_at")
    val submittedAt: String = "",
    val status: String,
    @SerialName("is_replay")
    val isReplay: Boolean = false,
) {
    fun toDomain(): SubmitAttemptResult = SubmitAttemptResult(
        attemptId = attemptId,
        quizId = quizId,
        score = score,
        total = total,
        timeTakenSec = timeTakenSec,
        submittedAt = submittedAt,
        status = AttemptStatus.fromWire(status),
        isReplay = isReplay,
    )
}

@Serializable
data class AttemptReviewHeaderDto(
    val id: String,
    @SerialName("quiz_id")
    val quizId: String,
    @SerialName("quiz_title")
    val quizTitle: String,
    @SerialName("subject_name")
    val subjectName: String = "",
    val status: String,
    val score: Int = 0,
    val total: Int = 0,
    @SerialName("time_taken_sec")
    val timeTakenSec: Int? = null,
    @SerialName("started_at")
    val startedAt: String = "",
    @SerialName("submitted_at")
    val submittedAt: String? = null,
    @SerialName("is_replay")
    val isReplay: Boolean = false,
) {
    fun toDomain(): AttemptReviewHeader = AttemptReviewHeader(
        id = id,
        quizId = quizId,
        quizTitle = quizTitle,
        subjectName = subjectName,
        status = AttemptStatus.fromWire(status),
        score = score,
        total = total,
        timeTakenSec = timeTakenSec,
        startedAt = startedAt,
        submittedAt = submittedAt,
        isReplay = isReplay,
    )
}

@Serializable
data class ReviewQuestionDto(
    @SerialName("question_id")
    val questionId: String,
    val position: Int,
    val body: String? = null,
    @SerialName("image_url")
    val imageUrl: String? = null,
    val removed: Boolean = false,
    val options: List<AttemptOptionDto> = emptyList(),
    @SerialName("selected_option_ids")
    val selectedOptionIds: List<String> = emptyList(),
    @SerialName("correct_option_ids")
    val correctOptionIds: List<String> = emptyList(),
    val explanation: String? = null,
    @SerialName("is_correct")
    val isCorrect: Boolean = false,
) {
    fun toDomain(): ReviewQuestion = ReviewQuestion(
        questionId = questionId,
        position = position,
        body = body,
        imagePath = imageUrl,
        removed = removed,
        options = options.map { it.toDomain() },
        selectedOptionIds = selectedOptionIds,
        correctOptionIds = correctOptionIds,
        explanation = explanation,
        isCorrect = isCorrect,
    )
}

@Serializable
data class AttemptReviewDto(
    val attempt: AttemptReviewHeaderDto,
    val questions: List<ReviewQuestionDto> = emptyList(),
) {
    fun toDomain(): AttemptReview = AttemptReview(
        attempt = attempt.toDomain(),
        questions = questions.sortedBy { it.position }.map { it.toDomain() },
    )
}

@Serializable
data class AttemptHistoryDto(
    val id: String,
    @SerialName("quiz_id")
    val quizId: String,
    @SerialName("quiz_title")
    val quizTitle: String,
    @SerialName("subject_name")
    val subjectName: String,
    @SerialName("quiz_kind")
    val quizKind: String = "open",
    val status: String,
    val score: Int? = null,
    val total: Int = 0,
    @SerialName("started_at")
    val startedAt: String,
    @SerialName("submitted_at")
    val submittedAt: String? = null,
    @SerialName("is_replay")
    val isReplay: Boolean = false,
    @SerialName("can_review")
    val canReview: Boolean = false,
) {
    fun toEntity(): AttemptHistoryEntity = AttemptHistoryEntity(
        id = id,
        quizId = quizId,
        quizTitle = quizTitle,
        subjectName = subjectName,
        quizKind = quizKind,
        status = status,
        score = score,
        total = total,
        startedAt = startedAt,
        submittedAt = submittedAt,
        isReplay = isReplay,
        canReview = canReview,
    )
}
