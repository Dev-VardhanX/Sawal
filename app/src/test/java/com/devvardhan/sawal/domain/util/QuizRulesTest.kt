package com.devvardhan.sawal.domain.util

import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizRulesTest {

    @Test
    fun `validates title length 3 to 100 trimmed`() {
        assertEquals(
            listOf(QuizRules.InvalidTitleLength),
            QuizRules.validate("  ab  ", "", listOf("q1")),
        )
        assertEquals(
            listOf(QuizRules.InvalidTitleLength),
            QuizRules.validate("x".repeat(101), "", listOf("q1")),
        )
        assertTrue(
            QuizRules.validate("  Valid Title  ", "", listOf("q1")).isEmpty(),
        )
    }

    @Test
    fun `validates question count 1 to 100 and rejects duplicates`() {
        assertEquals(
            listOf(QuizRules.InvalidQuestionCount),
            QuizRules.validate("Good Title", "", emptyList()),
        )

        val tooMany = (1..101).map { "q-$it" }
        assertEquals(
            listOf(QuizRules.InvalidQuestionCount),
            QuizRules.validate("Good Title", "", tooMany),
        )

        assertEquals(
            listOf(QuizRules.DuplicateQuestions),
            QuizRules.validate("Good Title", "", listOf("q-1", "q-1")),
        )

        val exactMax = (1..100).map { "q-$it" }
        assertTrue(QuizRules.validate("Good Title", "", exactMax).isEmpty())
    }

    @Test
    fun `validates optional max attempts`() {
        assertNull(QuizRules.parseMaxAttempts("   "))
        assertEquals(3, QuizRules.parseMaxAttempts(" 3 "))

        assertEquals(
            listOf(QuizRules.InvalidMaxAttempts),
            QuizRules.validate("Good Title", "0", listOf("q1")),
        )
        assertEquals(
            listOf(QuizRules.InvalidMaxAttempts),
            QuizRules.validate("Good Title", "abc", listOf("q1")),
        )
    }

    @Test
    fun `checks ownership and status transitions`() {
        assertTrue(QuizRules.canManageQuiz(UserRole.ADMIN, "a1", "f1"))
        assertTrue(QuizRules.canManageQuiz(UserRole.FACULTY, "f1", "f1"))
        assertFalse(QuizRules.canManageQuiz(UserRole.FACULTY, "f2", "f1"))
        assertFalse(QuizRules.canManageQuiz(UserRole.STUDENT, "s1", "f1"))

        val draftEmpty = QuizSummary("1", "T", "s", null, QuizKind.OPEN, false, false, null, QuizStatus.DRAFT, "f1", 0, "")
        val draftReady = draftEmpty.copy(questionCount = 2)
        val published = draftReady.copy(status = QuizStatus.PUBLISHED)
        val archived = draftReady.copy(status = QuizStatus.ARCHIVED)

        assertFalse(QuizRules.canPublish(draftEmpty))
        assertTrue(QuizRules.canPublish(draftReady))
        assertTrue(QuizRules.canDelete(draftReady))
        assertFalse(QuizRules.canArchive(draftReady))

        assertFalse(QuizRules.canPublish(published))
        assertTrue(QuizRules.canArchive(published))
        assertFalse(QuizRules.canDelete(published))

        assertTrue(QuizRules.canPublish(archived))
        assertFalse(QuizRules.canDelete(archived))
    }
}
