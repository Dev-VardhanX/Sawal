package com.devvardhan.sawal.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.devvardhan.sawal.domain.model.AttemptHistoryItem
import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizKind

/**
 * Speed cache for attempt history summaries only.
 * Never stores question text, options, or correct answers.
 */
@Entity(
    tableName = "attempt_history",
    indices = [Index(value = ["quiz_id"])],
)
data class AttemptHistoryEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "quiz_id")
    val quizId: String,
    @ColumnInfo(name = "quiz_title")
    val quizTitle: String,
    @ColumnInfo(name = "subject_name")
    val subjectName: String,
    @ColumnInfo(name = "quiz_kind")
    val quizKind: String,
    val status: String,
    val score: Int?,
    val total: Int,
    @ColumnInfo(name = "started_at")
    val startedAt: String,
    @ColumnInfo(name = "submitted_at")
    val submittedAt: String?,
    @ColumnInfo(name = "is_replay")
    val isReplay: Boolean,
    @ColumnInfo(name = "can_review")
    val canReview: Boolean,
    @ColumnInfo(name = "counts_for_leaderboard")
    val countsForLeaderboard: Boolean = false,
    @ColumnInfo(name = "leaderboard_visibility")
    val leaderboardVisibility: String = "names",
    val rank: Long? = null,
    @ColumnInfo(name = "ranked_total")
    val rankedTotal: Int? = null,
) {
    fun toDomain(): AttemptHistoryItem = AttemptHistoryItem(
        id = id,
        quizId = quizId,
        quizTitle = quizTitle,
        subjectName = subjectName,
        quizKind = QuizKind.fromWire(quizKind),
        status = AttemptStatus.fromWire(status),
        score = score,
        total = total,
        startedAt = startedAt,
        submittedAt = submittedAt,
        isReplay = isReplay,
        canReview = canReview,
        countsForLeaderboard = countsForLeaderboard,
        leaderboardVisibility = LeaderboardVisibility.fromWire(leaderboardVisibility),
        rank = rank,
        rankedTotal = rankedTotal,
    )
}
