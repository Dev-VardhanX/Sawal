package com.devvardhan.sawal.domain.model

import kotlin.math.roundToInt

/**
 * Pure display payload for rendering a 1080x1350 PNG student share card.
 * Contains no question text, option text, or answer keys.
 */
data class ShareCardInput(
    val attemptId: String,
    val quizTitle: String,
    val subjectName: String,
    val score: Int,
    val total: Int,
    val quizKind: QuizKind,
    val status: AttemptStatus,
    val isReplay: Boolean,
    val countsForLeaderboard: Boolean,
    val leaderboardVisibility: LeaderboardVisibility,
    val rank: Long?,
    val rankedTotal: Int?,
    val answersUnlocked: Boolean,
    val studentName: String?,
    val showMyName: Boolean,
)

data class ShareCardModel(
    val attemptId: String,
    val appTitle: String,
    val quizTitle: String,
    val subjectName: String,
    val score: Int,
    val total: Int,
    val percentage: Int,
    val rankLabel: String?,
    val displayName: String?,
)

object ShareCardRules {

    fun canShare(
        quizKind: QuizKind,
        status: AttemptStatus,
        answersUnlocked: Boolean,
    ): Boolean {
        if (status == AttemptStatus.IN_PROGRESS) return false
        return quizKind == QuizKind.OPEN || answersUnlocked
    }

    fun buildModel(
        input: ShareCardInput,
        appTitle: String = "Sawal",
    ): ShareCardModel? {
        if (!canShare(input.quizKind, input.status, input.answersUnlocked)) {
            return null
        }

        val percentage = if (input.total > 0) {
            ((input.score * 100.0) / input.total).roundToInt()
        } else {
            0
        }

        val showRank = input.quizKind == QuizKind.LIVE &&
            input.countsForLeaderboard &&
            !input.isReplay &&
            input.status == AttemptStatus.SUBMITTED &&
            input.leaderboardVisibility != LeaderboardVisibility.HIDDEN &&
            input.rank != null &&
            input.rankedTotal != null &&
            input.rankedTotal > 0

        val rankLabel = if (showRank) {
            "#${input.rank} of ${input.rankedTotal}"
        } else {
            null
        }

        val displayName = if (input.showMyName) {
            input.studentName?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        return ShareCardModel(
            attemptId = input.attemptId,
            appTitle = appTitle,
            quizTitle = input.quizTitle.trim(),
            subjectName = input.subjectName.trim(),
            score = input.score,
            total = input.total,
            percentage = percentage,
            rankLabel = rankLabel,
            displayName = displayName,
        )
    }
}
