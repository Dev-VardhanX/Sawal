package com.devvardhan.sawal.data.remote.dto

import com.devvardhan.sawal.data.local.entity.QuizEntity
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizEditDetail
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class QuizQuestionLinkDto(
    @SerialName("question_id")
    val questionId: String,
    val position: Int = 0,
)

@Serializable
data class AttemptIdOnlyDto(
    val id: String,
)

@Serializable
data class AttemptQuizIdOnlyDto(
    @SerialName("quiz_id")
    val quizId: String,
)

@Serializable
data class QuizDto(
    val id: String,
    val title: String,
    @SerialName("subject_id")
    val subjectId: String,
    @SerialName("unit_id")
    val unitId: String? = null,
    val kind: String = "open",
    @SerialName("shuffle_questions")
    val shuffleQuestions: Boolean = false,
    @SerialName("shuffle_options")
    val shuffleOptions: Boolean = false,
    @SerialName("max_attempts")
    val maxAttempts: Int? = null,
    val status: String = "draft",
    @SerialName("created_by")
    val createdBy: String,
    @SerialName("updated_at")
    val updatedAt: String = "",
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
    val graceMinutes: Int = 5,
    @SerialName("leaderboard_visibility")
    val leaderboardVisibility: String = "names",
    @SerialName("quiz_quiz_questions")
    val links: List<QuizQuestionLinkDto> = emptyList(),
) {
    fun toEntity(hasAttempts: Boolean = false): QuizEntity = QuizEntity(
        id = id,
        title = title,
        subjectId = subjectId,
        unitId = unitId,
        kind = kind,
        shuffleQuestions = shuffleQuestions,
        shuffleOptions = shuffleOptions,
        maxAttempts = maxAttempts,
        status = status,
        createdBy = createdBy,
        questionCount = links.size,
        updatedAt = updatedAt,
        startsAt = startsAt,
        endsAt = endsAt,
        totalTimeSec = totalTimeSec,
        defaultTimePerQuestionSec = defaultTimePerQuestionSec,
        maxViolations = maxViolations,
        graceMinutes = graceMinutes,
        leaderboardVisibility = leaderboardVisibility,
        hasAttempts = hasAttempts,
    )

    fun toDomain(hasAttempts: Boolean = false): QuizSummary = toEntity(hasAttempts).toDomain()
}

@Serializable
data class QuizRpcDto(
    val id: String,
    val title: String,
    @SerialName("subject_id")
    val subjectId: String,
    @SerialName("unit_id")
    val unitId: String? = null,
    val kind: String = "open",
    @SerialName("shuffle_questions")
    val shuffleQuestions: Boolean = false,
    @SerialName("shuffle_options")
    val shuffleOptions: Boolean = false,
    @SerialName("max_attempts")
    val maxAttempts: Int? = null,
    val status: String = "draft",
    @SerialName("created_by")
    val createdBy: String,
    @SerialName("updated_at")
    val updatedAt: String = "",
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
    val graceMinutes: Int = 5,
    @SerialName("leaderboard_visibility")
    val leaderboardVisibility: String = "names",
    @SerialName("question_ids")
    val questionIds: List<String> = emptyList(),
    @SerialName("question_count")
    val questionCount: Int = 0,
    @SerialName("has_attempts")
    val hasAttempts: Boolean = false,
) {
    fun toDomain(): QuizEditDetail = QuizEditDetail(
        quiz = QuizSummary(
            id = id,
            title = title,
            subjectId = subjectId,
            unitId = unitId,
            kind = QuizKind.fromWire(kind),
            shuffleQuestions = shuffleQuestions,
            shuffleOptions = shuffleOptions,
            maxAttempts = maxAttempts,
            status = QuizStatus.fromWire(status),
            createdBy = createdBy,
            questionCount = questionCount,
            updatedAt = updatedAt,
            startsAt = startsAt,
            endsAt = endsAt,
            totalTimeSec = totalTimeSec,
            defaultTimePerQuestionSec = defaultTimePerQuestionSec,
            maxViolations = maxViolations,
            graceMinutes = graceMinutes,
            leaderboardVisibility = LeaderboardVisibility.fromWire(leaderboardVisibility),
            hasAttempts = hasAttempts,
        ),
        questionIds = questionIds,
        hasAttempts = hasAttempts,
    )
}
