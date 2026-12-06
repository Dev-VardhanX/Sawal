package com.devvardhan.sawal.domain.model

data class QuizResultRow(
    val attemptId: String,
    val userId: String,
    val studentName: String,
    val collegeRoll: String?,
    val branch: String?,
    val year: Int?,
    val section: String?,
    val kind: QuizKind,
    val isReplay: Boolean,
    val status: AttemptStatus,
    val score: Int?,
    val total: Int,
    val percentage: Int?,
    val timeTakenSec: Int?,
    val violations: Int,
    val countsForLeaderboard: Boolean,
    val startedAt: String,
    val submittedAt: String?,
    val rank: Long?,
)

data class ScoreDistributionBucket(
    val label: String,
    val minPct: Int,
    val maxPct: Int,
    val count: Int,
)

data class QuizResultsSummary(
    val quizId: String,
    val quizTitle: String,
    val subjectName: String,
    val kind: QuizKind,
    val startsAt: String?,
    val endsAt: String?,
    val totalMarks: Int,
    val attemptedCount: Int,
    val submittedCount: Int,
    val inProgressCount: Int,
    val autoSubmittedCount: Int,
    val forfeitedCount: Int,
    val flaggedCount: Int,
    val averageScore: Double?,
    val averagePercentage: Double?,
    val highestScore: Int?,
    val lowestScore: Int?,
    val scoreBuckets: List<ScoreDistributionBucket>,
)

data class QuestionOptionStat(
    val optionId: String,
    val body: String?,
    val pickCount: Int,
)

data class QuestionStatItem(
    val questionId: String,
    val position: Int,
    val body: String?,
    val removed: Boolean,
    val totalSubmitted: Int,
    val answeredCount: Int,
    val correctCount: Int,
    val skippedCount: Int,
    val percentCorrect: Int,
    val options: List<QuestionOptionStat>,
)

data class QuizResultsAnalytics(
    val summary: QuizResultsSummary,
    val attempts: List<QuizResultRow>,
    val questionStats: List<QuestionStatItem>,
)
