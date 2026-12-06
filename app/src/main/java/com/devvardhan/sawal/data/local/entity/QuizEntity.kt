package com.devvardhan.sawal.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary

/**
 * Speed cache for quiz summaries per subject. Never caches question text or answer keys.
 */
@Entity(
    tableName = "quizzes",
    indices = [Index(value = ["subject_id"])],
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
    )
}
