package com.devvardhan.sawal.domain.model

enum class AttemptStatus(val wireValue: String) {
    IN_PROGRESS("in_progress"),
    SUBMITTED("submitted"),
    AUTO_SUBMITTED("auto_submitted"),
    FORFEITED("forfeited"),
    ;

    companion object {
        fun fromWire(value: String): AttemptStatus =
            entries.firstOrNull { it.wireValue == value.lowercase() } ?: IN_PROGRESS
    }
}

data class AttemptOption(
    val id: String,
    val body: String?,
    val imagePath: String?,
)

data class AttemptQuestion(
    val questionId: String,
    val position: Int,
    val body: String?,
    val imagePath: String?,
    val type: QuestionType,
    val selectedOptionIds: List<String>,
    val options: List<AttemptOption>,
    val timeLimitSec: Int? = null,
    val shownAt: String? = null,
)

data class AttemptHeader(
    val id: String,
    val quizId: String,
    val startedAt: String,
    val status: AttemptStatus,
    val isReplay: Boolean,
    val countsForLeaderboard: Boolean,
    val violations: Int,
    val total: Int,
    val serverNow: String? = null,
    val deadline: String? = null,
    val currentPosition: Int = 0,
    val maxViolations: Int? = null,
    val totalTimeSec: Int? = null,
    val endsAt: String? = null,
)

data class AttemptSession(
    val attempt: AttemptHeader,
    val questions: List<AttemptQuestion>,
)

data class ShowQuestionResult(
    val attemptId: String,
    val questionId: String,
    val position: Int,
    val serverNow: String,
    val shownAt: String,
    val timeLimitSec: Int?,
    val questionDeadline: String?,
    val attemptDeadline: String?,
)

data class LogViolationResult(
    val attemptId: String,
    val violations: Int,
    val autoSubmitted: Boolean,
    val status: AttemptStatus,
    val lastViolationAt: String? = null,
)

data class CheckAnswerResult(
    val questionId: String,
    val selectedOptionId: String,
    val isCorrect: Boolean,
    val correctOptionIds: List<String>,
    val explanation: String?,
)

data class SubmitAttemptResult(
    val attemptId: String,
    val quizId: String,
    val score: Int,
    val total: Int,
    val timeTakenSec: Int,
    val submittedAt: String,
    val status: AttemptStatus,
    val isReplay: Boolean,
    val countsForLeaderboard: Boolean = false,
)

data class LeaderboardEntry(
    val rank: Long,
    val userId: String?,
    val displayName: String?,
    val score: Int,
    val total: Int,
    val timeTakenSec: Int,
    val submittedAt: String,
)

data class ReviewQuestion(
    val questionId: String,
    val position: Int,
    val body: String?,
    val imagePath: String?,
    val removed: Boolean,
    val options: List<AttemptOption>,
    val selectedOptionIds: List<String>,
    val correctOptionIds: List<String>,
    val explanation: String?,
    val isCorrect: Boolean,
)

data class AttemptReviewHeader(
    val id: String,
    val quizId: String,
    val quizTitle: String,
    val subjectName: String,
    val status: AttemptStatus,
    val score: Int,
    val total: Int,
    val timeTakenSec: Int?,
    val startedAt: String,
    val submittedAt: String?,
    val isReplay: Boolean,
)

data class AttemptReview(
    val attempt: AttemptReviewHeader,
    val questions: List<ReviewQuestion>,
)

data class AttemptHistoryItem(
    val id: String,
    val quizId: String,
    val quizTitle: String,
    val subjectName: String,
    val quizKind: QuizKind,
    val status: AttemptStatus,
    val score: Int?,
    val total: Int,
    val startedAt: String,
    val submittedAt: String?,
    val isReplay: Boolean,
    val canReview: Boolean,
    val countsForLeaderboard: Boolean = false,
    val leaderboardVisibility: LeaderboardVisibility = LeaderboardVisibility.NAMES,
    val rank: Long? = null,
    val rankedTotal: Int? = null,
)
