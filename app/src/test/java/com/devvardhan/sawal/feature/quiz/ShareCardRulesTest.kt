package com.devvardhan.sawal.feature.quiz

import com.devvardhan.sawal.domain.model.AttemptStatus
import com.devvardhan.sawal.domain.model.LeaderboardVisibility
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.ShareCardInput
import com.devvardhan.sawal.domain.model.ShareCardModel
import com.devvardhan.sawal.domain.model.ShareCardRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardRulesTest {

    private fun baseInput(
        kind: QuizKind = QuizKind.LIVE,
        status: AttemptStatus = AttemptStatus.SUBMITTED,
        isReplay: Boolean = false,
        countsForLeaderboard: Boolean = true,
        visibility: LeaderboardVisibility = LeaderboardVisibility.NAMES,
        rank: Long? = 3L,
        rankedTotal: Int? = 42,
        answersUnlocked: Boolean = true,
        showMyName: Boolean = true,
    ) = ShareCardInput(
        attemptId = "att-1",
        quizTitle = "OS Midterm Live",
        subjectName = "Operating Systems",
        score = 8,
        total = 10,
        quizKind = kind,
        status = status,
        isReplay = isReplay,
        countsForLeaderboard = countsForLeaderboard,
        leaderboardVisibility = visibility,
        rank = rank,
        rankedTotal = rankedTotal,
        answersUnlocked = answersUnlocked,
        studentName = "Aarav Sharma",
        showMyName = showMyName,
    )

    @Test
    fun `live share card is unavailable before unlock and for in-progress attempts`() {
        assertFalse(ShareCardRules.canShare(QuizKind.LIVE, AttemptStatus.SUBMITTED, answersUnlocked = false))
        assertNull(ShareCardRules.buildModel(baseInput(answersUnlocked = false)))

        assertFalse(ShareCardRules.canShare(QuizKind.OPEN, AttemptStatus.IN_PROGRESS, answersUnlocked = true))
        assertNull(ShareCardRules.buildModel(baseInput(kind = QuizKind.OPEN, status = AttemptStatus.IN_PROGRESS)))
    }

    @Test
    fun `rank is shown only when ranked live attempt and leaderboard is not hidden`() {
        val rankedNames = ShareCardRules.buildModel(baseInput(visibility = LeaderboardVisibility.NAMES))!!
        assertEquals("#3 of 42", rankedNames.rankLabel)
        assertEquals(80, rankedNames.percentage)
        assertEquals("Aarav Sharma", rankedNames.displayName)

        // Initials visibility still permits showing own rank on personal share card
        val rankedInitials = ShareCardRules.buildModel(baseInput(visibility = LeaderboardVisibility.INITIALS))!!
        assertEquals("#3 of 42", rankedInitials.rankLabel)

        // Hidden leaderboard must hide rank
        val hiddenBoard = ShareCardRules.buildModel(baseInput(visibility = LeaderboardVisibility.HIDDEN))!!
        assertNull(hiddenBoard.rankLabel)

        // Late/unranked live attempt must hide rank
        val unranked = ShareCardRules.buildModel(baseInput(countsForLeaderboard = false))!!
        assertNull(unranked.rankLabel)

        // Replay must hide rank
        val replay = ShareCardRules.buildModel(baseInput(isReplay = true))!!
        assertNull(replay.rankLabel)

        // Open quiz available immediately with no rank
        val openCard = ShareCardRules.buildModel(baseInput(kind = QuizKind.OPEN, answersUnlocked = false))!!
        assertNull(openCard.rankLabel)
    }

    @Test
    fun `showMyName toggle hides name and model contains no question or answer fields`() {
        val hiddenName = ShareCardRules.buildModel(baseInput(showMyName = false))!!
        assertNull(hiddenName.displayName)

        val fieldNames = ShareCardModel::class.java.declaredFields.map { it.name.lowercase() }
        assertTrue(fieldNames.none { "question" in it || "option" in it || "answer" in it || "explanation" in it })
    }
}
