package com.devvardhan.sawal.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary

/**
 * Speed cache for quiz summaries per subject (including live metadata).
 * Never caches question text, options, or answer keys.
 */
@Entity(
    tableName = "quizzes",
    indices = [
        Index(value = ["subject_id"]),
        Index(value = ["kind", "status", "starts_at"]),
    ],
)
data class QuizEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    @ColumnInfo(name = "subject_id")
    val subjectId: String,
    @ColumnInfo(name = "unit_id")
    val unitId: String?,
    val kind: String,
    @ColumnInfo(name = "shuffle_questions")
    val shuffleQuestions: Boolean,
    @ColumnInfo(name = "shuffle_options")
    val shuffleOptions: Boolean,
    @ColumnInfo(name = "max_attempts")
    val maxAttempts: Int?,
    val status: String,
    @ColumnInfo(name = "created_by")
    val createdBy: String,
    @ColumnInfo(name = "question_count")
    val questionCount: Int,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String,
    @ColumnInfo(name = "starts_at")
    val startsAt: String? = null,
    @ColumnInfo(name = "ends_at")
    val endsAt: String? = null,
    @ColumnInfo(name = "total_time_sec")
    val totalTimeSec: Int? = null,
    @ColumnInfo(name = "default_time_per_question_sec")
    val defaultTimePerQuestionSec: Int? = null,
    @ColumnInfo(name = "max_violations")
    val maxViolations: Int? = null,
    @ColumnInfo(name = "grace_minutes")
    val graceMinutes: Int = 5,
    @ColumnInfo(name = "leaderboard_visibility")
    val leaderboardVisibility: String = "names",
    @ColumnInfo(name = "has_attempts")
    val hasAttempts: Boolean = false,
) {
    fun toDomain(): QuizSummary = QuizSummary(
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
    )
}
