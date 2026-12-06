package com.devvardhan.sawal.domain.util

import androidx.annotation.StringRes
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuizDisplayState
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.UserRole
import kotlin.math.ceil

/**
 * Pure domain validation, classification, timing helpers, and permission checks matching
 * `20261206000011_quiz_builder.sql` and `20261206000014_live_quizzes.sql`.
 */
object QuizRules {
    const val MIN_TITLE_LENGTH = 3
    const val MAX_TITLE_LENGTH = 100
    const val MIN_QUESTIONS = 1
    const val MAX_QUESTIONS = 100
    const val MIN_MAX_ATTEMPTS = 1

    const val MIN_TOTAL_TIME_SEC = 10
    const val MAX_TOTAL_TIME_SEC = 14_400
    const val MIN_DEFAULT_QUESTION_TIME_SEC = 5
    const val MAX_DEFAULT_QUESTION_TIME_SEC = 3_600
    const val MIN_VIOLATIONS = 1
    const val MAX_VIOLATIONS = 10
    const val DEFAULT_MAX_VIOLATIONS = 3
    const val MIN_GRACE_MINUTES = 0
    const val MAX_GRACE_MINUTES = 30
    const val DEFAULT_GRACE_MINUTES = 5
    const val UNLOCK_GRACE_MILLIS = 30_000L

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

    data object MissingLiveSchedule : ValidationError {
        override val messageRes: Int = R.string.error_live_schedule_required
    }

    data object EndBeforeStart : ValidationError {
        override val messageRes: Int = R.string.error_live_end_before_start
    }

    data object StartMustBeFuture : ValidationError {
        override val messageRes: Int = R.string.error_live_start_in_past
    }

    data object MissingTimingRule : ValidationError {
        override val messageRes: Int = R.string.error_live_timing_rule_required
    }

    data object InvalidTotalTime : ValidationError {
        override val messageRes: Int = R.string.error_live_total_time_range
    }

    data object TotalTimeExceedsWindow : ValidationError {
        override val messageRes: Int = R.string.error_live_total_exceeds_window
    }

    data object InvalidDefaultQuestionTime : ValidationError {
        override val messageRes: Int = R.string.error_live_default_q_time_range
    }

    data object InvalidMaxViolations : ValidationError {
        override val messageRes: Int = R.string.error_live_max_violations_range
    }

    data object InvalidGraceMinutes : ValidationError {
        override val messageRes: Int = R.string.error_live_grace_range
    }

    fun normalizeTitle(raw: String): String = raw.trim()

    fun parseMaxAttempts(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.toIntOrNull()
    }

    fun parseOptionalInt(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.toIntOrNull()
    }

    fun validate(
        title: String,
        maxAttemptsRaw: String,
        questionIds: List<String>,
    ): List<ValidationError> {
        val errors = validateCommonTitleAndQuestions(title, questionIds).toMutableList()
        val trimmedMax = maxAttemptsRaw.trim()
        if (trimmedMax.isNotEmpty()) {
            val parsed = trimmedMax.toIntOrNull()
            if (parsed == null || parsed < MIN_MAX_ATTEMPTS) {
                errors += InvalidMaxAttempts
            }
        }
        return errors
    }

    fun validateLive(
        title: String,
        questionIds: List<String>,
        selectedQuestions: List<Question>,
        startsAtMillis: Long?,
        endsAtMillis: Long?,
        totalTimeMinutesRaw: String,
        defaultQuestionTimeSecRaw: String,
        maxViolationsRaw: String,
        graceMinutesRaw: String,
        requireFutureStart: Boolean,
        nowMillis: Long,
    ): List<ValidationError> {
        val errors = validateCommonTitleAndQuestions(title, questionIds).toMutableList()

        if (startsAtMillis == null || endsAtMillis == null) {
            errors += MissingLiveSchedule
        } else {
            if (endsAtMillis <= startsAtMillis) {
                errors += EndBeforeStart
            }
            if (requireFutureStart && startsAtMillis <= nowMillis) {
                errors += StartMustBeFuture
            }
        }

        val totalTrimmed = totalTimeMinutesRaw.trim()
        val parsedTotalMin = if (totalTrimmed.isEmpty()) null else totalTrimmed.toIntOrNull()
        val parsedTotalSec = parsedTotalMin?.times(60)
        if (totalTrimmed.isNotEmpty()) {
            if (parsedTotalMin == null ||
                parsedTotalSec == null ||
                parsedTotalSec !in MIN_TOTAL_TIME_SEC..MAX_TOTAL_TIME_SEC
            ) {
                errors += InvalidTotalTime
            } else if (startsAtMillis != null && endsAtMillis != null && endsAtMillis > startsAtMillis) {
                val windowSec = (endsAtMillis - startsAtMillis) / 1_000L
                if (parsedTotalSec > windowSec) {
                    errors += TotalTimeExceedsWindow
                }
            }
        }

        val defaultQTrimmed = defaultQuestionTimeSecRaw.trim()
        val parsedDefaultQSec = if (defaultQTrimmed.isEmpty()) null else defaultQTrimmed.toIntOrNull()
        if (defaultQTrimmed.isNotEmpty()) {
            if (parsedDefaultQSec == null ||
                parsedDefaultQSec !in MIN_DEFAULT_QUESTION_TIME_SEC..MAX_DEFAULT_QUESTION_TIME_SEC
            ) {
                errors += InvalidDefaultQuestionTime
            }
        }

        val everyQuestionTimed = selectedQuestions.isNotEmpty() &&
            selectedQuestions.all { it.timeLimitSec != null }
        val hasValidTotal = parsedTotalSec != null && parsedTotalSec in MIN_TOTAL_TIME_SEC..MAX_TOTAL_TIME_SEC
        val hasValidDefaultQ = parsedDefaultQSec != null &&
            parsedDefaultQSec in MIN_DEFAULT_QUESTION_TIME_SEC..MAX_DEFAULT_QUESTION_TIME_SEC
        if (!hasValidTotal && !hasValidDefaultQ && !everyQuestionTimed) {
            errors += MissingTimingRule
        }

        val maxViolTrimmed = maxViolationsRaw.trim()
        val parsedMaxViol = maxViolTrimmed.toIntOrNull()
        if (parsedMaxViol == null || parsedMaxViol !in MIN_VIOLATIONS..MAX_VIOLATIONS) {
            errors += InvalidMaxViolations
        }

        val graceTrimmed = graceMinutesRaw.trim()
        val parsedGrace = graceTrimmed.toIntOrNull()
        if (parsedGrace == null || parsedGrace !in MIN_GRACE_MINUTES..MAX_GRACE_MINUTES) {
            errors += InvalidGraceMinutes
        }

        return errors.distinct()
    }

    private fun validateCommonTitleAndQuestions(
        title: String,
        questionIds: List<String>,
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        val cleanTitle = normalizeTitle(title)
        if (cleanTitle.length !in MIN_TITLE_LENGTH..MAX_TITLE_LENGTH) {
            errors += InvalidTitleLength
        }
        if (questionIds.size !in MIN_QUESTIONS..MAX_QUESTIONS) {
            errors += InvalidQuestionCount
        } else if (questionIds.distinct().size != questionIds.size) {
            errors += DuplicateQuestions
        }
        return errors
    }

    fun classify(quiz: QuizSummary, nowMillis: Long): QuizDisplayState =
        when (quiz.status) {
            QuizStatus.DRAFT -> QuizDisplayState.DRAFT
            QuizStatus.ARCHIVED -> QuizDisplayState.ARCHIVED
            QuizStatus.PUBLISHED -> when (quiz.kind) {
                QuizKind.OPEN -> QuizDisplayState.OPEN_PUBLISHED
                QuizKind.LIVE -> {
                    val startMs = ServerClock.parseIsoToEpochMillis(quiz.startsAt)
                    val endMs = ServerClock.parseIsoToEpochMillis(quiz.endsAt)
                    when {
                        startMs != null && nowMillis < startMs -> QuizDisplayState.UPCOMING
                        endMs != null && nowMillis > endMs -> QuizDisplayState.ENDED
                        else -> QuizDisplayState.LIVE_NOW
                    }
                }
            }
        }

    fun graceDeadlineMillis(quiz: QuizSummary): Long? {
        val startMs = ServerClock.parseIsoToEpochMillis(quiz.startsAt) ?: return null
        val endMs = ServerClock.parseIsoToEpochMillis(quiz.endsAt)
        val rawGraceEnd = startMs + quiz.graceMinutes * 60_000L
        return if (endMs != null) minOf(rawGraceEnd, endMs) else rawGraceEnd
    }

    fun isWithinRankingGrace(quiz: QuizSummary, nowMillis: Long): Boolean {
        val startMs = ServerClock.parseIsoToEpochMillis(quiz.startsAt) ?: return false
        val graceEndMs = graceDeadlineMillis(quiz) ?: return false
        return nowMillis in startMs..graceEndMs
    }

    fun remainingGraceMinutesCeil(quiz: QuizSummary, nowMillis: Long): Int {
        val graceEndMs = graceDeadlineMillis(quiz) ?: return 0
        val remainingMs = (graceEndMs - nowMillis).coerceAtLeast(0L)
        return ceil(remainingMs / 60_000.0).toInt()
    }

    fun unlockMillis(quiz: QuizSummary): Long? {
        if (quiz.kind == QuizKind.OPEN) return 0L
        val endMs = ServerClock.parseIsoToEpochMillis(quiz.endsAt) ?: return null
        return endMs + UNLOCK_GRACE_MILLIS
    }

    fun isAnswersUnlocked(quiz: QuizSummary, nowMillis: Long): Boolean {
        if (quiz.kind == QuizKind.OPEN) return true
        val unlockMs = unlockMillis(quiz) ?: return false
        return nowMillis > unlockMs
    }

    fun isLiveScheduleOrQuestionsLocked(
        quiz: QuizSummary?,
        hasAttempts: Boolean,
        nowMillis: Long,
    ): Boolean {
        if (quiz == null) return false
        if (quiz.kind != QuizKind.LIVE) return hasAttempts
        val startMs = ServerClock.parseIsoToEpochMillis(quiz.startsAt)
        return hasAttempts || (startMs != null && nowMillis >= startMs)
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
