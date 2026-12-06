package com.devvardhan.sawal.domain.util

import androidx.annotation.StringRes
import com.devvardhan.sawal.R
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.UserRole

/**
 * Pure domain validation, permission, and status-transition rules matching
 * `20261206000011_quiz_builder.sql`.
 */
object QuizRules {
    const val MIN_TITLE_LENGTH = 3
    const val MAX_TITLE_LENGTH = 100
    const val MIN_QUESTIONS = 1
    const val MAX_QUESTIONS = 100
    const val MIN_MAX_ATTEMPTS = 1

    sealed interface ValidationError {
        @get:StringRes
        val messageRes: Int
    }

    data object InvalidTitleLength : ValidationError {
        override val messageRes: Int = R.string.error_quiz_title_length
    }

    data object InvalidQuestionCount : ValidationError {
        override val messageRes: Int = R.string.error_quiz_question_count
    }

    data object DuplicateQuestions : ValidationError {
        override val messageRes: Int = R.string.error_quiz_duplicate_questions
    }

    data object InvalidMaxAttempts : ValidationError {
        override val messageRes: Int = R.string.error_quiz_max_attempts_invalid
    }

    fun normalizeTitle(raw: String): String = raw.trim()

    fun parseMaxAttempts(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.toIntOrNull()
    }

    fun validate(
        title: String,
        maxAttemptsRaw: String,
        questionIds: List<String>,
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        val cleanTitle = normalizeTitle(title)
        if (cleanTitle.length !in MIN_TITLE_LENGTH..MAX_TITLE_LENGTH) {
            errors += InvalidTitleLength
        }

        val trimmedMax = maxAttemptsRaw.trim()
        if (trimmedMax.isNotEmpty()) {
            val parsed = trimmedMax.toIntOrNull()
            if (parsed == null || parsed < MIN_MAX_ATTEMPTS) {
                errors += InvalidMaxAttempts
            }
        }

        if (questionIds.size !in MIN_QUESTIONS..MAX_QUESTIONS) {
            errors += InvalidQuestionCount
        } else if (questionIds.distinct().size != questionIds.size) {
            errors += DuplicateQuestions
        }

        return errors
    }

    fun canManageQuiz(
        viewerRole: UserRole,
        currentUserId: String,
        quizCreatedBy: String,
    ): Boolean = when (viewerRole) {
        UserRole.ADMIN -> true
        UserRole.FACULTY -> currentUserId == quizCreatedBy
        UserRole.STUDENT -> false
    }

    fun canPublish(quiz: QuizSummary): Boolean =
        quiz.status != QuizStatus.PUBLISHED && quiz.questionCount >= MIN_QUESTIONS

    fun canArchive(quiz: QuizSummary): Boolean =
        quiz.status == QuizStatus.PUBLISHED

    fun canDelete(quiz: QuizSummary): Boolean =
        quiz.status == QuizStatus.DRAFT
}
