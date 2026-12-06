package com.devvardhan.sawal.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CompleteProfileRequest(
    val name: String,
    val branch: String,
    val year: Int,
    val section: String,
    @SerialName("college_roll")
    val collegeRoll: String,
)

@Serializable
data class RequestFacultyRequest(
    val name: String,
    val department: String? = null,
)

@Serializable
data class ReviewFacultyRequest(
    @SerialName("user_id")
    val userId: String,
    val approve: Boolean,
)

@Serializable
data class CreateSubjectRequest(
    val branch: String,
    val year: Int,
    val semester: Int,
    val name: String,
    @SerialName("created_by")
    val createdBy: String,
)

@Serializable
data class CreateUnitRequest(
    @SerialName("subject_id")
    val subjectId: String,
    val name: String,
    val position: Int,
)

@Serializable
data class MergeSubjectsRequest(
    @SerialName("source_id")
    val sourceId: String,
    @SerialName("target_id")
    val targetId: String,
)

@Serializable
data class QuestionOptionInputDto(
    val id: String? = null,
    val body: String?,
    @SerialName("image_url")
    val imageUrl: String?,
)

@Serializable
data class CreateQuestionRequest(
    @SerialName("subject_id")
    val subjectId: String,
    @SerialName("unit_id")
    val unitId: String?,
    val body: String?,
    val options: List<QuestionOptionInputDto>,
    @SerialName("correct_indices")
    val correctIndices: List<Int>,
    val explanation: String?,
    @SerialName("image_url")
    val imageUrl: String?,
    val type: String,
    @SerialName("time_limit_sec")
    val timeLimitSec: Int?,
    @SerialName("lock_option_order")
    val lockOptionOrder: Boolean,
)

@Serializable
data class UpdateQuestionRequest(
    @SerialName("question_id")
    val questionId: String,
    @SerialName("unit_id")
    val unitId: String?,
    val body: String?,
    val options: List<QuestionOptionInputDto>,
    @SerialName("correct_indices")
    val correctIndices: List<Int>,
    val explanation: String?,
    @SerialName("image_url")
    val imageUrl: String?,
    val type: String,
    @SerialName("time_limit_sec")
    val timeLimitSec: Int?,
    @SerialName("lock_option_order")
    val lockOptionOrder: Boolean,
)

@Serializable
data class RemoveQuestionRequest(
    @SerialName("question_id")
    val questionId: String,
)

@Serializable
data class CreateQuizRequest(
    val title: String,
    @SerialName("subject_id")
    val subjectId: String,
    @SerialName("unit_id")
    val unitId: String?,
    @SerialName("shuffle_questions")
    val shuffleQuestions: Boolean,
    @SerialName("shuffle_options")
    val shuffleOptions: Boolean,
    @SerialName("max_attempts")
    val maxAttempts: Int?,
    @SerialName("question_ids")
    val questionIds: List<String>,
    val kind: String = "open",
    @SerialName("starts_at")
    val startsAt: String? = null,
    @SerialName("ends_at")
    val endsAt: String? = null,
    @SerialName("total_time_sec")
    val totalTimeSec: Int? = null,
    @SerialName("default_time_per_question_sec")
    val defaultTimePerQuestionSec: Int? = null,
    @SerialName("max_violations")
    val maxViolations: Int? = null,
    @SerialName("grace_minutes")
    val graceMinutes: Int? = null,
    @SerialName("leaderboard_visibility")
    val leaderboardVisibility: String? = null,
)

@Serializable
data class UpdateQuizRequest(
    @SerialName("quiz_id")
    val quizId: String,
    val title: String,
    @SerialName("subject_id")
    val subjectId: String,
    @SerialName("unit_id")
    val unitId: String?,
    @SerialName("shuffle_questions")
    val shuffleQuestions: Boolean,
    @SerialName("shuffle_options")
    val shuffleOptions: Boolean,
    @SerialName("max_attempts")
    val maxAttempts: Int?,
    @SerialName("question_ids")
    val questionIds: List<String>,
    val kind: String? = null,
    @SerialName("starts_at")
    val startsAt: String? = null,
    @SerialName("ends_at")
    val endsAt: String? = null,
    @SerialName("total_time_sec")
    val totalTimeSec: Int? = null,
    @SerialName("default_time_per_question_sec")
    val defaultTimePerQuestionSec: Int? = null,
    @SerialName("max_violations")
    val maxViolations: Int? = null,
    @SerialName("grace_minutes")
    val graceMinutes: Int? = null,
    @SerialName("leaderboard_visibility")
    val leaderboardVisibility: String? = null,
)

@Serializable
data class SetQuizStatusRequest(
    @SerialName("quiz_id")
    val quizId: String,
    val status: String,
)

@Serializable
data class DeleteQuizRequest(
    @SerialName("quiz_id")
    val quizId: String,
)

@Serializable
data class StartAttemptRequest(
    @SerialName("quiz_id")
    val quizId: String,
)

@Serializable
data class SaveAnswerRequest(
    @SerialName("attempt_id")
    val attemptId: String,
    @SerialName("question_id")
    val questionId: String,
    @SerialName("selected_option_ids")
    val selectedOptionIds: List<String>,
)

@Serializable
data class CheckAnswerRequest(
    @SerialName("attempt_id")
    val attemptId: String,
    @SerialName("question_id")
    val questionId: String,
    @SerialName("option_id")
    val optionId: String,
)

@Serializable
data class SubmitAttemptRequest(
    @SerialName("attempt_id")
    val attemptId: String,
    val forfeit: Boolean,
)

@Serializable
data class GetAttemptReviewRequest(
    @SerialName("attempt_id")
    val attemptId: String,
)

@Serializable
data class ListMyAttemptsRequest(
    @SerialName("quiz_id")
    val quizId: String?,
)

@Serializable
data class ShowQuestionRequest(
    @SerialName("attempt_id")
    val attemptId: String,
    val position: Int,
)

@Serializable
data class LogViolationRequest(
    @SerialName("attempt_id")
    val attemptId: String,
)

@Serializable
data class GetLeaderboardRequest(
    @SerialName("quiz_id")
    val quizId: String,
)

@Serializable
data class GetQuizResultsRequest(
    @SerialName("quiz_id")
    val quizId: String,
)
